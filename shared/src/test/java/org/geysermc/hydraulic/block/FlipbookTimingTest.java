package org.geysermc.hydraulic.block;

import org.junit.jupiter.api.Test;
import team.unnamed.creative.metadata.animation.AnimationFrame;
import team.unnamed.creative.metadata.animation.AnimationMeta;

import static org.junit.jupiter.api.Assertions.*;

class FlipbookTimingTest {
    @Test
    void preservesSequenceAndUsesDefaultForUnspecifiedDurations() {
        var schedule = FlipbookTiming.from(AnimationMeta.animation().frameTime(4)
                .frames(AnimationFrame.frame(3, 6), AnimationFrame.frame(1), AnimationFrame.frame(3, 2)).build());
        assertEquals(2, schedule.ticks());
        assertArrayEquals(new int[]{3, 3, 3, 1, 1, 3}, schedule.indices());
    }

    @Test
    void noFrameListMeansSequentialPlayback() {
        var plan = FlipbookTiming.from(AnimationMeta.animation().frameTime(7).build());
        assertEquals(7, plan.ticks());
        assertArrayEquals(new int[0], plan.indices());
    }

    @Test
    void oversizedCoprimeDurationsCannotAllocateBillionsOfEntries() {
        var plan = FlipbookTiming.from(AnimationMeta.animation().frameTime(3)
                .frames(AnimationFrame.frame(1, Integer.MAX_VALUE), AnimationFrame.frame(0, 2)).build());
        assertEquals(3, plan.ticks());
        assertArrayEquals(new int[]{1, 0}, plan.indices());
    }

    @Test
    void commonLongDurationsAreReducedBeforeLimiting() {
        var plan = FlipbookTiming.from(AnimationMeta.animation().frameTime(Integer.MAX_VALUE)
                .frames(4, 3, 4).build());
        assertEquals(Integer.MAX_VALUE, plan.ticks());
        assertArrayEquals(new int[]{4, 3, 4}, plan.indices());
    }
}
