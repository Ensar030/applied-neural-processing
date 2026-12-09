package com.ensar.aenpu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Blinking outline around blocks for a few seconds (Synapse Bus / Neural Cortex "highlight" buttons). */
public final class Highlights {
    private static final long DURATION_MS = 10_000;
    private static final List<BlockPos> POSITIONS = new ArrayList<>();
    private static long until;

    private Highlights() {
    }

    public static void show(Collection<BlockPos> positions) {
        POSITIONS.clear();
        POSITIONS.addAll(positions);
        until = System.currentTimeMillis() + DURATION_MS;
    }

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || POSITIONS.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now > until) {
            POSITIONS.clear();
            return;
        }
        if ((now / 400) % 2 == 1) {
            return; // blink
        }
        var cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        for (BlockPos p : POSITIONS) {
            LevelRenderer.renderLineBox(pose, lines, new AABB(p).inflate(0.01), 0.79f, 0.68f, 1f, 1f);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}
