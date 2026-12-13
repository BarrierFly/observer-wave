# AGENTS.md

**中文** · **English**

本文件面向在此仓库中工作的自动化代理与开发者。

This file is for automated agents and developers working in this repository.

## 项目 / Project

- Mod id `observerwave`，包名 `peoplecanfly.observerwave`，名称 Observer Wave。
- 客户端 Fabric Mod；当前实现版本 **1.21.11**（Java 21，Mojmap）。
- 工程保留多版本结构：根 `settings.gradle` + `common.gradle` + `versions/<v>/gradle.properties`；
  共享源码 `src/main`，版本差异 `src/versions/<v>/java`。
- 许可 **Unlicense**。参考源码只用于查阅/设计参考，不复制 LGPL 代码。

- Client-side Fabric mod; the implemented version is **1.21.11** (Java 21, Mojmap).
- Multi-version layout is retained: root `settings.gradle` + `common.gradle` +
  `versions/<v>/gradle.properties`; shared sources in `src/main`, version-specific sources in
  `src/versions/<v>/java`.
- License: **Unlicense**. Reference repositories are consulted for design only; do not copy LGPL code.

## 构建与测试 / Build and test

在仓库根目录运行：

```bash
./gradlew :1.21.11:build          # build the version jar
./gradlew :1.21.11:test           # pure model unit tests
./gradlew :1.21.11:runClient      # development client
./gradlew buildAndGather          # collect jars into build/libs
```

Windows PowerShell 使用 `.\gradlew.bat`。

- 版本依赖在 `versions/<v>/gradle.properties`：`minecraft_version`、`fabric_api_version`、
  `cloth_config_version`、`modmenu_version`、`minecraft_dependency`、`java_version`。
- 构建产物：`versions/<v>/build/libs/observerwave-mc<version>-<modversion>.jar`。
- 当前只包含 `1.21.11` 子工程；添加新版本前必须同时提供 `src/versions/<v>/java` 下的兼容类。

- Version dependencies live in `versions/<v>/gradle.properties`.
- Artifact: `versions/<v>/build/libs/observerwave-mc<version>-<modversion>.jar`.
- Only `1.21.11` is included right now. Adding a version requires its compat classes under
  `src/versions/<v>/java`.

## 代码结构 / Layout

```text
src/main/java/peoplecanfly/observerwave/
├── ObserverWave.java              logger / constants
├── ObserverWaveClient.java        client entrypoint, tick/join/disconnect wiring
├── config/
│   ├── TimeUnit.java              ticks/phase/queue/updates/steps
│   ├── TimeUnitAdapter.java       lowercase JSON ids, case-insensitive reads
│   └── ObserverWaveConfig.java    JSON config, defaults, clamping
├── model/                         pure model, no Minecraft imports
│   ├── ObserverKey.java
│   ├── Pulse.java
│   ├── ObserverTrack.java
│   └── SpectrumModel.java
├── persist/WorldStorage.java      per-world selections + history
├── client/
│   ├── SpectrumService.java       MC glue: sampling, selection, persistence, geometry cache
│   ├── SpectrumGeometry.java      renderer-independent slices/markers
│   ├── Slice.java / Marker.java
│   ├── ObserverWaveCommand.java   /observerwave command tree
│   ├── ClientPosArgument.java     client coordinates with ~ support
│   ├── ConfigScreens.java         Cloth Config screen (optional dependency)
│   └── ObserverWaveModMenu.java   ModMenu entrypoint (optional dependency)
└── mixin/LevelBlockUpdateMixin.java  block-update hook
src/versions/1.21.11/java/peoplecanfly/observerwave/version/RenderCompat.java
src/test/java/                      pure model tests
```

- `model` must stay free of Minecraft classes so it can be tested without launching the game.
- Renderer-specific code belongs in `src/versions/<v>/java/.../version/`.
- `SpectrumGeometry` produces `Slice`/`Marker` records; it must not import renderer classes.

- Keep `model` free of Minecraft imports.
- Keep renderer-specific code in the version directory.
- `SpectrumGeometry` produces plain records and must not import renderer classes.

## 关键设计 / Key design

### 时间单位 / Time units

- `ticks`：每个客户端刻采样一次。
- `phase`：每个客户端刻采样一次（客户端侧近似，与 `ticks` 相同）。
- `queue`：每个客户端刻采样一次（客户端侧的队列边界近似）。默认值；目前与 `ticks` 相同。
- `updates`：该侦测器每收到一次方块更新采样一次。
- `steps`：该侦测器 `POWERED` 每次变化时采样一次（只采样新状态）。

- `ticks`: once per client tick.
- `phase`: once per client tick (client-side approximation; same as `ticks`).
- `queue`: once per client tick (client-side queue-boundary approximation). Default; currently the
  same as `ticks`.
- `updates`: once per block update for the observer.
- `steps`: once per `POWERED` change (the new state is sampled).

所有单位遵循“每个单位都采样，无论是否在输出；采样时有信号才画片”。刻索引单位
（`ticks`/`phase`/`queue`）的默认 `sliceThickness` 等于 `heightPerUnit`，连续信号会形成连续实心带。
非刻单位的 Y 轴是事件次数，不是真实时间。历史淘汰仍按真实客户端刻的 `historyTicks` 执行。

All units follow "sample every unit, whether or not the observer is powered; draw only if that
sample saw a signal". For tick-indexed units (`ticks`/`phase`/`queue`) the default
`sliceThickness` equals `heightPerUnit`, so a continuous signal becomes a continuous solid band.
For non-tick units the Y axis is an event count, not wall-clock time. Pruning still uses real
client-tick age via `historyTicks`.

### 数据流 / Data flow

```text
/observerwave add|remove|toggle|clear
        ↓
SpectrumService / SpectrumModel (dedupe by dimension + block pos)
        ↓  every client tick
read ClientLevel block state → ObserverTrack (pulse intervals in unit space)
        ↓  block updates
LevelBlockUpdateMixin → SpectrumService.onBlockStateChanged
        ↓  each frame (cached by model/config revision)
SpectrumGeometry.build → Slice/Marker
        ↓
version RenderCompat → vertex submission
```

### 持久化 / Persistence

- 世界标识：单人存档文件夹名或多人服务器地址。
- 文件：`config/observerwave/worlds/<sha256-prefix>.json`。
- 保存时机：每 200 客户端刻、选择变化、断开连接；进入世界时恢复。
- 离线时间不插入历史；切换时间单位后只恢复选择，不恢复历史。

- World identity: singleplayer world folder name or multiplayer server address.
- File: `config/observerwave/worlds/<sha256-prefix>.json`.
- Saved every 200 client ticks, on selection changes and on disconnect; restored on join.
- Offline time is not inserted; changing the time unit keeps selections but drops history.

### 方块更新钩子 / Block-update hook

服务端方块更新走 `ClientLevel.setServerVerifiedBlockState` → `Level.setBlock`，不会经过
`ClientLevel.setBlock`，所以 Mixin 注入 `Level.setBlock(BlockPos, BlockState, int, int)` 的
`RETURN`，并用 `level.isClientSide()` 过滤。没有这个钩子，`queue`/`updates`/`steps` 无法看到
同一刻的多次更新。

Server block updates go through `ClientLevel.setServerVerifiedBlockState` → `Level.setBlock`
rather than `ClientLevel.setBlock`, so the mixin injects into the `RETURN` of
`Level.setBlock(BlockPos, BlockState, int, int)` and filters with `level.isClientSide()`. Without
this hook, `queue`/`updates`/`steps` would miss multiple updates in one tick.

### 渲染 / Rendering

- 普通模式：`RenderTypes.debugQuads()`（半透明、无剔除、无深度写入、有深度测试、上传排序）。
- 穿墙模式：`RenderTypes.textBackgroundSeeThrough()`（无深度测试、无深度写入、有剔除，因此每面
  正反两遍写入；顶点需要 `setLight(0xF000F0)`）。
- 选中标记：`RenderTypes.linesTranslucent()`，`setLineWidth(2.0F)`。
- 几何按 `model.revision()` 与 `config.revision()` 缓存；渲染帧内不重新采样方块。

- Normal mode: `RenderTypes.debugQuads()` (translucent, no cull, no depth write, depth test,
  sorted on upload).
- See-through mode: `RenderTypes.textBackgroundSeeThrough()` (no depth test, no depth write,
  culling enabled, so each face is emitted in both windings; vertices need
  `setLight(0xF000F0)`).
- Selection marker: `RenderTypes.linesTranslucent()` with `setLineWidth(2.0F)`.
- Geometry is cached by `model.revision()` and `config.revision()`; no block-state reads happen in
  the render pass.

## 约定 / Conventions

- 用户可见文本全部走 `assets/observerwave/lang/{en_us,zh_cn}.json`，不在代码里硬编码。
- 配置非法值钳制、未知枚举回退、颜色解析失败回退到 `#33FF88`。
- 配置版本为 2。v1 中仍为旧默认值 `sliceThickness = 0.02` 的配置会迁移为 `heightPerUnit`，
  自定义厚度保持不变；修改配置默认值时必须考虑迁移。
- 不实现规划中划掉的 `maxObservers` / `renderDistance` 配置项；内部安全上限是
  `SpectrumService.MAX_OBSERVERS = 64`。
- 不实现 `selectionMode` / `wandItem` / `selectionRange`；选择方式是命令 + 区域。
- 不实现 `showTimeLabels` / `smoothScroll` / `showHud` / `debugLogging` / 每侦测器配色 / 导出。
- 新增配置项时同步更新：`ObserverWaveConfig`、Cloth 界面、lang 两份、README 两份内容、测试。
- 新增版本时：
  1. `settings.gradle` 版本列表加入新版本；
  2. 新建 `versions/<v>/gradle.properties`；
  3. 在 `src/versions/<v>/java/peoplecanfly/observerwave/version/` 提供 `RenderCompat`；
  4. 运行 `./gradlew :<v>:build`。

- All user-visible text goes through the two lang files.
- Clamp invalid config values; fall back on unknown enums and invalid colours.
- Config version is 2. A v1 config that still uses the old `sliceThickness = 0.02` default is
  migrated to `heightPerUnit`; a custom thickness is kept. Account for this when changing defaults.
- Do not add the struck `maxObservers` / `renderDistance` config keys; the internal safety cap is
  `SpectrumService.MAX_OBSERVERS = 64`.
- Do not add `selectionMode` / `wandItem` / `selectionRange`; selection is command + region based.
- Do not add `showTimeLabels` / `smoothScroll` / `showHud` / `debugLogging` / per-observer colours /
  export.
- When adding a config key, update `ObserverWaveConfig`, the Cloth screen, both lang files, the
  README and tests.
- When adding a version, add it to `settings.gradle`, create `versions/<v>/gradle.properties`,
  provide `src/versions/<v>/java/.../version/RenderCompat.java`, and run `:<v>:build`.

## 参考与许可 / References and licensing

- MTR (MIT)：时间单位名称与步进语义参考。
- RCV (LGPL-3.0)：多版本工程结构、Cloth/ModMenu 集成思路参考；**不要复制其代码**。
- ryansrenderingkit (MIT)：渲染分层思路参考。
- guardian：只查阅 Minecraft 源码，不再分发。
- 如实际复制 MIT 代码，必须保留版权/许可声明并更新 README 与 `THIRD_PARTY_NOTICES.md`。

- MTR (MIT): time-unit names and step semantics reference.
- RCV (LGPL-3.0): multi-version layout and Cloth/ModMenu integration ideas; **do not copy its code**.
- ryansrenderingkit (MIT): render layering ideas.
- guardian: Minecraft source consultation only; do not redistribute.
- If MIT code is actually copied, keep the copyright/licence notice and update the README and
  `THIRD_PARTY_NOTICES.md`.
