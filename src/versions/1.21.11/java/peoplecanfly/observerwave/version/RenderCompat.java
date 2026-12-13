package peoplecanfly.observerwave.version;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import peoplecanfly.observerwave.ObserverWaveClient;
import peoplecanfly.observerwave.client.Marker;
import peoplecanfly.observerwave.client.Slice;
import peoplecanfly.observerwave.client.SpectrumGeometry;
import peoplecanfly.observerwave.client.SpectrumService;
import peoplecanfly.observerwave.config.ObserverWaveConfig;

/** 1.21.11 world rendering: translucent boxes plus optional see-through and line markers. */
public final class RenderCompat {

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float MARKER_WIDTH = 2.0F;

    private RenderCompat() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(RenderCompat::render);
    }

    private static void render(WorldRenderContext context) {
        SpectrumService service = ObserverWaveClient.service();
        if (service == null) {
            return;
        }
        ObserverWaveConfig config = ObserverWaveConfig.get();
        if (!config.enabled) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        MultiBufferSource consumers = context.consumers();
        PoseStack poseStack = context.matrices();
        if (consumers == null || poseStack == null) {
            return;
        }
        SpectrumGeometry.Geometry geometry = service.geometry();
        if (geometry.slices().isEmpty() && geometry.markers().isEmpty()) {
            return;
        }
        PoseStack.Pose pose = poseStack.last();
        Vec3 camera = minecraft.gameRenderer.getMainCamera().position();

        if (config.seeThroughBlocks) {
            VertexConsumer consumer = consumers.getBuffer(RenderTypes.textBackgroundSeeThrough());
            List<Slice> sorted = new ArrayList<>(geometry.slices());
            sorted.sort(Comparator.comparingDouble(
                    (Slice slice) -> slice.distanceSq(camera.x, camera.y, camera.z)).reversed());
            for (Slice slice : sorted) {
                emitBox(consumer, pose, slice, true, camera);
            }
        } else {
            VertexConsumer consumer = consumers.getBuffer(RenderTypes.debugQuads());
            for (Slice slice : geometry.slices()) {
                emitBox(consumer, pose, slice, false, camera);
            }
        }

        if (config.showSelectionMarker && !geometry.markers().isEmpty()) {
            VertexConsumer consumer = consumers.getBuffer(RenderTypes.linesTranslucent());
            for (Marker marker : geometry.markers()) {
                emitMarker(consumer, pose, marker, camera);
            }
        }
    }

    private static void emitBox(VertexConsumer consumer, PoseStack.Pose pose, Slice slice, boolean seeThrough,
                                Vec3 camera) {
        float half = 0.5F;
        float thickness = slice.thickness() * 0.5F;
        double x0 = slice.x() - camera.x - half;
        double x1 = slice.x() - camera.x + half;
        double y0 = slice.y() - camera.y - thickness;
        double y1 = slice.y() - camera.y + thickness;
        double z0 = slice.z() - camera.z - half;
        double z1 = slice.z() - camera.z + half;
        int argb = slice.argb();

        // Bottom and top.
        quad(consumer, pose, argb, seeThrough,
                x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quad(consumer, pose, argb, seeThrough,
                x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        // Sides. Culling is disabled for the normal render type, but the see-through
        // text-background type culls, so its quads are emitted in both windings.
        quad(consumer, pose, argb, seeThrough,
                x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(consumer, pose, argb, seeThrough,
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(consumer, pose, argb, seeThrough,
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(consumer, pose, argb, seeThrough,
                x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, int argb, boolean seeThrough,
                             double x0, double y0, double z0, double x1, double y1, double z1,
                             double x2, double y2, double z2, double x3, double y3, double z3) {
        vertex(consumer, pose, argb, seeThrough, x0, y0, z0);
        vertex(consumer, pose, argb, seeThrough, x1, y1, z1);
        vertex(consumer, pose, argb, seeThrough, x2, y2, z2);
        vertex(consumer, pose, argb, seeThrough, x3, y3, z3);
        if (seeThrough) {
            vertex(consumer, pose, argb, true, x3, y3, z3);
            vertex(consumer, pose, argb, true, x2, y2, z2);
            vertex(consumer, pose, argb, true, x1, y1, z1);
            vertex(consumer, pose, argb, true, x0, y0, z0);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, int argb, boolean seeThrough,
                               double x, double y, double z) {
        VertexConsumer vertex = consumer.addVertex(pose, (float) x, (float) y, (float) z).setColor(argb);
        if (seeThrough) {
            // The text-background pipeline's vertex format has a lightmap element even
            // though its shader ignores the value; full bright keeps it neutral.
            vertex.setLight(FULL_BRIGHT);
        }
    }

    private static void emitMarker(VertexConsumer consumer, PoseStack.Pose pose, Marker marker, Vec3 camera) {
        int argb = marker.argb();
        double x0 = marker.minX() - camera.x;
        double y0 = marker.minY() - camera.y;
        double z0 = marker.minZ() - camera.z;
        double x1 = marker.maxX() - camera.x;
        double y1 = marker.maxY() - camera.y;
        double z1 = marker.maxZ() - camera.z;
        line(consumer, pose, argb, x0, y0, z0, x1, y0, z0);
        line(consumer, pose, argb, x1, y0, z0, x1, y0, z1);
        line(consumer, pose, argb, x1, y0, z1, x0, y0, z1);
        line(consumer, pose, argb, x0, y0, z1, x0, y0, z0);
        line(consumer, pose, argb, x0, y1, z0, x1, y1, z0);
        line(consumer, pose, argb, x1, y1, z0, x1, y1, z1);
        line(consumer, pose, argb, x1, y1, z1, x0, y1, z1);
        line(consumer, pose, argb, x0, y1, z1, x0, y1, z0);
        line(consumer, pose, argb, x0, y0, z0, x0, y1, z0);
        line(consumer, pose, argb, x1, y0, z0, x1, y1, z0);
        line(consumer, pose, argb, x1, y0, z1, x1, y1, z1);
        line(consumer, pose, argb, x0, y0, z1, x0, y1, z1);
    }

    private static void line(VertexConsumer consumer, PoseStack.Pose pose, int argb,
                             double x0, double y0, double z0, double x1, double y1, double z1) {
        consumer.addVertex(pose, (float) x0, (float) y0, (float) z0)
                .setColor(argb).setNormal(0.0F, 1.0F, 0.0F).setLineWidth(MARKER_WIDTH);
        consumer.addVertex(pose, (float) x1, (float) y1, (float) z1)
                .setColor(argb).setNormal(0.0F, 1.0F, 0.0F).setLineWidth(MARKER_WIDTH);
    }
}
