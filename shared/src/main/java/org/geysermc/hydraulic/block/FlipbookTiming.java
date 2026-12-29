package org.geysermc.hydraulic.block;

import org.geysermc.pack.bedrock.resource.BedrockResourcePack;
import team.unnamed.creative.metadata.animation.AnimationFrame;
import team.unnamed.creative.metadata.animation.AnimationMeta;

import java.util.Arrays;

/** Adapted from GeyserMC/Hydraulic 9a3c74a. Bedrock has one tick interval per flipbook. */
record FlipbookTiming(int ticks, int[] indices) {
    // A pair of relatively prime Java frame times must not cause an unbounded allocation.
    static final int MAX_FRAMES = 65536;

    static void write(BedrockResourcePack pack, String id, String path, AnimationMeta meta) {
        var plan = from(meta);
        pack.addFlipbookTexture(id, path, plan.ticks);
        if (plan.indices.length > 0) {
            var texture = pack.flipbookTextures().get(id);
            texture.ticksPerFrame(plan.ticks);
            texture.frames(plan.indices);
        }
    }

    static FlipbookTiming from(AnimationMeta meta) {
        int base = Math.max(1, meta.frameTime());
        var frames = meta.frames();
        if (frames.isEmpty() || frames.size() > MAX_FRAMES) return implicit(base);
        int tick = 0;
        long duration = 0;
        for (var frame : frames) {
            int time = time(frame, base);
            if (time <= 0 || frame.index() < 0) return implicit(base);
            duration += time;
            tick = gcd(tick, time);
        }
        long size = duration / tick;
        if (size > MAX_FRAMES) {
            // Preserve explicit order and repeats, using the default tick interval.
            return new FlipbookTiming(base, frames.stream().mapToInt(AnimationFrame::index).toArray());
        }
        int[] result = new int[(int) size];
        int offset = 0;
        for (var frame : frames) {
            int next = offset + time(frame, base) / tick;
            Arrays.fill(result, offset, next, frame.index());
            offset = next;
        }
        return new FlipbookTiming(tick, result);
    }

    private static FlipbookTiming implicit(int base) {
        return new FlipbookTiming(base, new int[0]);
    }

    private static int time(AnimationFrame frame, int base) {
        return frame.frameTime() == AnimationFrame.DELEGATE_FRAME_TIME ? base : frame.frameTime();
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int next = a % b;
            a = b;
            b = next;
        }
        return a;
    }
}
