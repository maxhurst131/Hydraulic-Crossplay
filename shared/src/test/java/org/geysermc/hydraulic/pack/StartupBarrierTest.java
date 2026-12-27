package org.geysermc.hydraulic.pack;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class StartupBarrierTest {
    @Test
    void oneCpuWaitsForEveryJobAndKeepsFailuresForThePackEvent() {
        var good = new CompletableFuture<Boolean>();
        var bad = new CompletableFuture<Boolean>();
        var barrier = PackListener.startupBarrier(List.of(good, bad), 1, 60_000);
        assertFalse(barrier.isDone());
        bad.complete(false);
        assertFalse(barrier.isDone());
        good.complete(true);
        assertTrue(barrier.isDone());
        assertNull(barrier.join());
        assertTrue(good.join());
        assertFalse(bad.join());
    }

    @Test
    void warmMultiCpuAndNonPositiveBudgetsDoNotWait() {
        var job = new CompletableFuture<Boolean>();
        assertTrue(PackListener.startupBarrier(List.of(), 1, 60_000).isDone());
        for (int cpus : new int[]{2, 4}) {
            assertTrue(PackListener.startupBarrier(List.of(job), cpus, 60_000).isDone());
        }
        for (long budget : new long[]{0, -1}) {
            assertTrue(PackListener.startupBarrier(List.of(job), 1, budget).isDone());
        }
        assertFalse(job.isDone());
    }

    @Test
    void deadlineOnlyReleasesPreparationAndNeverCompletesOrCancelsAJob() throws Exception {
        var late = new CompletableFuture<Boolean>();
        var barrier = PackListener.startupBarrier(List.of(late), 1, 1);
        assertNull(barrier.get(5, TimeUnit.SECONDS));
        assertFalse(late.isDone());
        assertTrue(late.complete(false));
        assertFalse(late.join());
    }

    @Test
    void exceptionalJobIsStillExceptional() {
        var job = new CompletableFuture<Boolean>();
        var error = new IllegalStateException("conversion failed");
        var barrier = PackListener.startupBarrier(List.of(job), 1, 60_000);
        job.completeExceptionally(error);
        assertSame(error, assertThrows(CompletionException.class, barrier::join).getCause());
        assertSame(error, assertThrows(CompletionException.class, job::join).getCause());
    }
}
