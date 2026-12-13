# Observer Wave / 侦测器波谱

A client-side Fabric mod that draws a vertical history of observer output above each selected observer.
一个客户端 Fabric Mod：在所选侦测器上方用竖直波谱显示其输出历史。

- Minecraft **1.21.11**, Fabric Loader + Fabric API.
- Optional: Cloth Config (configuration screen), ModMenu (mod-list entry).
- License: **Unlicense**.

> This is an observation tool, not a server-authoritative recorder. It only sees block states that
> the client has received. Network latency, unloaded chunks and server-side filtering can change what
> is recorded. / 这是观察工具，不是服务端权威记录；网络延迟、区块未加载或服务端过滤都会影响结果。

---

## English

### What it does

Select observers with client commands. For every selected observer the mod samples its `POWERED`
state on the client and draws a stack of horizontal 1×1 slices above the block:

- lower slices are newer, higher slices are older;
- a slice exists only at a sampled time unit where the observer was powered;
- colour, opacity, slice thickness, time unit, unit height, base height and maximum height are configurable;
- selections and history are persisted per world/server.

### Requirements

| Component | Version |
|---|---|
| Minecraft | 1.21.11 |
| Java | 21 |
| Fabric Loader | 0.19.x or newer |
| Fabric API | required |
| Cloth Config | optional, for the GUI |
| ModMenu | optional, for the mod-list config button |

### Installation

1. Install Fabric Loader for 1.21.11.
2. Put `observerwave-mc1.21.11-<version>.jar` and Fabric API into `mods/`.
3. Optionally add Cloth Config and ModMenu.

### Commands

All commands are client-side; no server command is registered.

```text
/observerwave add [x y z]
/observerwave add <x1 y1 z1> <x2 y2 z2>
/observerwave remove [x y z]
/observerwave remove <x1 y1 z1> <x2 y2 z2>
/observerwave toggle [x y z]
/observerwave toggle <x1 y1 z1> <x2 y2 z2>
/observerwave clear
/observerwave list
/observerwave config
/observerwave reload
/observerwave status
```

- Coordinates accept absolute numbers and `~` relative offsets.
- With no coordinates, the block under the crosshair is used.
- A two-corner form adds/removes/toggles every observer in the inclusive box.
- Region scans are limited to 32768 blocks and loaded chunks.
- A hard safety limit of **64** tracked observers is built in. The `maxObservers` config item from
  the planning document is intentionally not implemented, but the internal limit prevents runaway
  memory/CPU use.

### Configuration

`config/observerwave-client.json` is the single source of truth. `/observerwave reload` re-reads it.
With Cloth Config installed, `/observerwave config` and the ModMenu button open the GUI.

```json
{
  "configVersion": 2,
  "enabled": true,
  "timeUnit": "queue",
  "historyTicks": 200,
  "heightPerUnit": 0.0625,
  "baseHeight": 0.0,
  "maxSpectrumHeight": 64.0,
  "color": "#33FF88",
  "alpha": 0.75,
  "sliceThickness": 0.0625,
  "seeThroughBlocks": false,
  "showSelectionMarker": true
}
```

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Master switch; when off, sampling stops and spectra are hidden. |
| `timeUnit` | `queue` | `ticks`, `phase`, `queue`, `updates` or `steps`. |
| `historyTicks` | `200` | History window in game ticks (20–2400). |
| `heightPerUnit` | `0.0625` | Vertical size of one unit in blocks; `1/16` is one pixel. |
| `baseHeight` | `0.0` | Gap between the observer top and the bottom of the lowest slice. |
| `maxSpectrumHeight` | `64.0` | Oldest slices above this height are not drawn. |
| `color` | `#33FF88` | Slice colour (`#RRGGBB`). |
| `alpha` | `0.75` | Slice opacity (0.05–1.0). |
| `sliceThickness` | `0.0625` | Slice thickness in blocks. The default equals one unit height, so consecutive powered units touch into a solid band. |
| `seeThroughBlocks` | `false` | Draw without depth testing (visible through walls). |
| `showSelectionMarker` | `true` | Draw a box around each selected observer. |

Values are clamped on load/save. Invalid colours and unknown enum values fall back to defaults.
The cross-field rule `maxSpectrumHeight >= baseHeight + 1` is enforced. A v1 config that still uses
the old `0.02` slice-thickness default is migrated to one unit height and saved as
`configVersion: 2`; a custom thickness is kept.

### Time units

The five names match MicroTimingReplay's step units, but this mod does **not** depend on MTR. MTR's
non-tick units are server event boundaries that a client cannot observe, so they are approximated
with client-observable events. **Every unit is sampled, whether or not the observer is powered; a
slice exists only if that sample saw a signal.** This is the "sample once per unit" rule from the
planning document.

| Unit | Sampling boundary | Notes |
|---|---|---|
| `ticks` | every client game tick | Finest fixed unit. A normal 2-tick observer pulse shows two slices. |
| `phase` | every client game tick | Client-side approximation of a tick phase; currently identical to `ticks`. |
| `queue` | every client game tick | Client-side approximation of a queue boundary. Default. Currently identical to `ticks`. |
| `updates` | each block update received for the selected observer | A powered sample creates a slice; multiple updates in one tick create multiple units. |
| `steps` | each change of the observer's `POWERED` state | Only the new state is sampled; a rising edge creates a slice, a falling edge does not. |

Consequences:

- For `ticks`/`phase`/`queue`, a long powered interval produces consecutive units. With the default
  `sliceThickness = heightPerUnit`, the slices touch and form a continuous solid band.
- A 2gt observer pulse under the default `queue` unit therefore occupies two units (two ticks), not
  one sampled update.
- For `updates`/`steps`, a long powered interval produces slices only at the sampled boundaries, not
  a continuous bar. The Y axis is a unit/event count, not wall-clock time.
- Pulses are dropped once their newest sample is older than `historyTicks`; for tick-indexed units
  (`ticks`/`phase`/`queue`) slices older than `historyTicks` units are clipped as well. Old slices
  therefore disappear even when no new events arrive.

### Time axis

For a sampled unit `u` and the track's newest unit `now`:

```text
age = now - u
y   = observerTop + baseHeight + sliceThickness / 2 + age * heightPerUnit
```

A slice is drawn when `age >= 0`, `age * heightPerUnit <= maxSpectrumHeight - baseHeight`, and the
result is inside the world height. For `ticks`/`phase`/`queue`, slices older than `historyTicks`
units are also clipped; `updates`/`steps` rely on real-tick pruning because several units can share
one tick. Slices are 1×1 in X/Z, centred on the observer block.

### Persistence

Selections and history are stored per world/server under:

```text
config/observerwave/worlds/<hash>.json
```

The world identity is the singleplayer world folder name or the multiplayer server address. Files
are written every 200 client ticks, on selection changes and on disconnect, and restored on join.
Offline time is not inserted into the history: the wave resumes from where it stopped. If the time
unit changed since the file was written, selections are restored but history is dropped because the
unit indices are no longer comparable. History written by an older history format is discarded on
load; the selection list is kept.

### Rendering and limitations

- Client-side only. No custom packets, no server authority, no world modification.
- Selection is command-based (single block or inclusive region); the planned wand/crosshair
  selection modes are not implemented.
- Only loaded chunks are sampled and rendered.
- The observer's `POWERED` property is read from the client block state.
- A block-update hook (Mixin on `Level.setBlock`) catches server updates that bypass
  `ClientLevel.setBlock`.
- `seeThroughBlocks` disables depth testing. With very low opacity, the see-through render pipeline
  may discard nearly transparent slices; the effective minimum alpha in that mode is about 0.1.
- Slices are translucent and do not write depth. Normal mode uses a depth-tested, sorted debug-quad
  render type; see-through mode uses a no-depth-test text-background render type.
- No HUD, time labels, smooth scrolling, per-observer colours or export. These were marked as
  later/optional in the planning document.
- No `maxObservers` or `renderDistance` config items (they were struck from the plan); the internal
  observer cap and loaded-chunk limit are the safety bounds.

### Build

```bash
./gradlew :1.21.11:build          # jar in versions/1.21.11/build/libs
./gradlew :1.21.11:test           # pure model tests
./gradlew :1.21.11:runClient      # development client
./gradlew buildAndGather          # collect version jars in build/libs
```

On Windows use `gradlew.bat`.

### Credits

- **MicroTimingReplay (MTR)** — MIT. Time-unit names and step semantics were used as a reference.
- **RCV** — LGPL-3.0. Multi-version build layout and Cloth Config/ModMenu integration were used as
  design references only; no RCV code was copied.
- **ryansrenderingkit** — MIT. Rendering layering ideas.
- **Fabric API / Fabric Loader**, **Cloth Config**, **ModMenu** — dependencies.
- Minecraft source was consulted through the `guardian` repository; no Minecraft source is
  redistributed here.

---

## 中文

### 功能

用客户端命令选择侦测器。Mod 在客户端逐刻/逐事件采样所选侦测器的 `POWERED` 状态，并在方块上方绘制一叠水平 1×1 的片：

- 越低的片越新，越高的片越旧；
- 只有在被采样的时间单位里看到“有信号”，才在该高度画一片；
- 颜色、透明度、片厚度、时间单位、单位高度、悬挂高度、最大高度均可配置；
- 选择列表与历史按世界/服务器分别持久化。

### 环境

| 组件 | 版本 |
|---|---|
| Minecraft | 1.21.11 |
| Java | 21 |
| Fabric Loader | 0.19.x 或更新 |
| Fabric API | 必需 |
| Cloth Config | 可选，用于配置界面 |
| ModMenu | 可选，用于模组列表入口 |

### 安装

1. 为 1.21.11 安装 Fabric Loader。
2. 把 `observerwave-mc1.21.11-<version>.jar` 和 Fabric API 放入 `mods/`。
3. 可选：加入 Cloth Config 与 ModMenu。

### 命令

全部为客户端命令，不注册服务端命令。

```text
/observerwave add [x y z]
/observerwave add <x1 y1 z1> <x2 y2 z2>
/observerwave remove [x y z]
/observerwave remove <x1 y1 z1> <x2 y2 z2>
/observerwave toggle [x y z]
/observerwave toggle <x1 y1 z1> <x2 y2 z2>
/observerwave clear
/observerwave list
/observerwave config
/observerwave reload
/observerwave status
```

- 坐标支持绝对数值与 `~` 相对偏移。
- 省略坐标时使用准星指向的方块。
- 两角形式会对包围盒内所有侦测器执行添加/移除/切换。
- 区域扫描最多 32768 个方块，且只处理已加载区块。
- 内置 **64** 个侦测器的硬上限。规划文档中被划掉的 `maxObservers` 配置项没有实现，但内部上限用于防止内存/CPU 失控。

### 配置

`config/observerwave-client.json` 是唯一事实来源；`/observerwave reload` 重新读取。
安装 Cloth Config 后，`/observerwave config` 与 ModMenu 按钮可打开配置界面。

```json
{
  "configVersion": 2,
  "enabled": true,
  "timeUnit": "queue",
  "historyTicks": 200,
  "heightPerUnit": 0.0625,
  "baseHeight": 0.0,
  "maxSpectrumHeight": 64.0,
  "color": "#33FF88",
  "alpha": 0.75,
  "sliceThickness": 0.0625,
  "seeThroughBlocks": false,
  "showSelectionMarker": true
}
```

| 键 | 默认值 | 含义 |
|---|---|---|
| `enabled` | `true` | 总开关；关闭后停止采样并隐藏波谱。 |
| `timeUnit` | `queue` | `ticks`、`phase`、`queue`、`updates` 或 `steps`。 |
| `historyTicks` | `200` | 历史窗口（游戏刻，20–2400）。 |
| `heightPerUnit` | `0.0625` | 一个时间单位对应的方块高度；`1/16` 等于 1 像素。 |
| `baseHeight` | `0.0` | 侦测器顶面到最低片底面的距离。 |
| `maxSpectrumHeight` | `64.0` | 高于该位置的旧片不再绘制。 |
| `color` | `#33FF88` | 片颜色（`#RRGGBB`）。 |
| `alpha` | `0.75` | 片透明度（0.05–1.0）。 |
| `sliceThickness` | `0.0625` | 片厚度（方块）。默认等于一个单位高度，连续有信号的单位会互相接触，形成实心带。 |
| `seeThroughBlocks` | `false` | 关闭深度测试，可穿墙看到波谱。 |
| `showSelectionMarker` | `true` | 在所选侦测器外围绘制线框盒。 |

加载/保存时会对数值做范围钳制；非法颜色与未知枚举回退到默认值。跨字段规则
`maxSpectrumHeight >= baseHeight + 1` 会被强制执行。仍使用旧 `0.02` 片厚度默认值的 v1 配置
会自动迁移为一个单位高度，并保存为 `configVersion: 2`；自定义厚度保持不变。

### 时间单位

五个名称与 MicroTimingReplay 的步进单位一致，但本 Mod **不依赖 MTR**。MTR 的非刻单位是服务端事件边界，客户端无法观察，因此用客户端可见事件近似。**每个时间单位都会采样，无论侦测器是否在输出；只有采样时看到有信号才画片。** 这就是规划中“每个时间单位只取样一次，取到了就有，取不到就没有”的规则。

| 单位 | 采样边界 | 说明 |
|---|---|---|
| `ticks` | 每个客户端游戏刻 | 最细的固定单位。原版 2 刻脉冲显示两片。 |
| `phase` | 每个客户端游戏刻 | 客户端侧的“阶段”近似；目前与 `ticks` 相同。 |
| `queue` | 每个客户端游戏刻 | 客户端侧的队列边界近似。默认值；目前与 `ticks` 相同。 |
| `updates` | 所选侦测器每收到一次方块更新 | 采样时有信号就画一片；同一刻多次更新会产生多个单位。 |
| `steps` | 侦测器 `POWERED` 每次变化 | 只采样变化后的新状态；上升沿画片，下降沿不画。 |

结果：

- `ticks`/`phase`/`queue` 下，长时间有信号会产生连续的单位；默认 `sliceThickness = heightPerUnit`，片会互相接触，形成连续实心带。
- 因此默认 `queue` 下，原版 2gt 输出占两个单位（两个刻），而不是一个更新采样。
- `updates`/`steps` 下，长时间有信号只会在采样边界产生片，不会形成连续片列；Y 轴表示单位/事件次数，而不是真实时间。
- 脉冲的最新采样超过 `historyTicks` 后会被淘汰；对刻索引单位（`ticks`/`phase`/`queue`），超过
  `historyTicks` 个单位的旧片也会被裁掉。因此即使没有新事件，旧片也会消失。

### 时间轴

对采样单位 `u` 与轨道最新单位 `now`：

```text
age = now - u
y   = 侦测器顶面 + baseHeight + sliceThickness / 2 + age * heightPerUnit
```

当 `age >= 0`、`age * heightPerUnit <= maxSpectrumHeight - baseHeight`，且位置在世界高度内时绘制。
对 `ticks`/`phase`/`queue`，超过 `historyTicks` 个单位的旧片也会被裁掉；`updates`/`steps` 因为
同一刻可能有多个单位，按真实刻年龄淘汰。片在 X/Z 方向为 1×1，中心对齐侦测器方块中心。

### 持久化

选择列表与历史按世界/服务器保存在：

```text
config/observerwave/worlds/<hash>.json
```

世界标识使用单人存档文件夹名或多人服务器地址。每 200 客户端刻、选择变化时、断开连接时写入；进入世界时恢复。离线时间不会插入历史：波谱从上次停止处继续。如果保存后切换过时间单位，则只恢复选择列表，丢弃历史，因为单位序号已不可比较。旧历史格式的文件在加载时会丢弃历史，但保留选择列表。

### 渲染与限制

- 纯客户端。不发送自定义网络包，不做服务端权威记录，不修改世界。
- 选择方式为命令（单方块或包围盒区域）；规划中的魔杖/准星选择方式没有实现。
- 只采样/渲染已加载区块。
- 从客户端方块状态读取侦测器的 `POWERED` 属性。
- 通过 `Level.setBlock` 的 Mixin 捕获绕过 `ClientLevel.setBlock` 的服务端方块更新。
- `seeThroughBlocks` 关闭深度测试。透明度很低时，穿墙渲染管线会丢弃接近全透明的片；该模式有效最小 alpha 约为 0.1。
- 片为半透明且不写深度。普通模式使用带深度测试、会上传排序的 debug quad 渲染类型；穿墙模式使用无深度测试的 text background 渲染类型。
- 不实现 HUD、时间刻度、平滑滚动、每侦测器单独配色、导出。这些在规划中属于后续/可选。
- 不实现 `maxObservers` 与 `renderDistance` 配置项（规划中已划掉）；内部侦测器上限与已加载区块范围是安全边界。

### 构建

```bash
./gradlew :1.21.11:build          # 产物在 versions/1.21.11/build/libs
./gradlew :1.21.11:test           # 纯模型单测
./gradlew :1.21.11:runClient      # 开发客户端
./gradlew buildAndGather          # 汇总各版本 jar 到 build/libs
```

Windows 使用 `gradlew.bat`。

### 致谢

- **MicroTimingReplay (MTR)** — MIT。参考了时间单位名称与步进语义。
- **RCV** — LGPL-3.0。仅参考多版本工程结构与 Cloth Config/ModMenu 集成方式，未复制其代码。
- **ryansrenderingkit** — MIT。参考渲染分层思路。
- **Fabric API / Fabric Loader**、**Cloth Config**、**ModMenu** — 依赖。
- Minecraft 源码通过 `guardian` 仓库查阅；本仓库不再分发 Minecraft 源码。
