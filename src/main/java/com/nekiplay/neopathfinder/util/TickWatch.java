package com.nekiplay.neopathfinder.util;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Reports the slowest client tick of every window, with heap and thread state. */
public final class TickWatch {

    private static final Logger LOG = LoggerFactory.getLogger("NeoPathfinder");

    private static long startedAt = 0L;
    private static long lastEnd = 0L;
    private static long worstGap = 0L;
    private static long worstTick = 0L;
    private static int ticks = 0;
    private static int burst = 0;
    private static int worstBurst = 0;
    private static long worstSubmit = 0L;
    private static long windowStart = 0L;
    private static long lastTotal = 0L;
    private static long lastMoves = 0L;
    private static long lastRotations = 0L;
    private static long lastTickEnds = 0L;
    private static long lastGcMillis = gcMillis();
    private static long lastGcCount = gcCount();

    private TickWatch() {
    }

    public static void begin() {
        startedAt = System.nanoTime();
        if (lastEnd != 0L) {
            long gap = startedAt - lastEnd;
            if (gap > worstGap) worstGap = gap;
            // Minecraft ticks extra times after a stall; every catch-up tick still
            // sends a movement packet, and a burst looks like a timer cheat to Grim.
            if (gap < 5_000_000L) {
                if (++burst > worstBurst) worstBurst = burst;
            } else {
                burst = 1;
            }
        }
    }

    /** Records how long our own world-render hook took, in nanos. */
    public static void submit(long nanos) {
        if (nanos > worstSubmit) worstSubmit = nanos;
    }

    public static void end() {
        long now = System.nanoTime();
        long duration = now - startedAt;
        if (duration > worstTick) worstTick = duration;
        lastEnd = now;
        if (++ticks < 100) return;
        if (windowStart == 0L) {
            windowStart = now;
            lastTotal = Egress.total();
            lastMoves = Egress.moves();
            lastRotations = Egress.rotations();
            lastTickEnds = Egress.tickEnds();
            worstTick = 0L;
            worstGap = 0L;
            worstBurst = 0;
            worstSubmit = 0L;
            ticks = 0;
            return;
        }
        double seconds = (now - windowStart) / 1_000_000_000.0;
        long total = Egress.total();
        long moves = Egress.moves();
        long rotations = Egress.rotations();
        if (seconds > 0.0) {
            LOG.info(
                "egress: {}/s packets, {}/s moves, {}/s rotations, {}/s ticks, {} planner threads",
                Math.round((total - lastTotal) / seconds),
                Math.round((moves - lastMoves) / seconds),
                Math.round((rotations - lastRotations) / seconds),
                Math.round(ticks / seconds),
                plannerThreads());
            LOG.info(
                "egress detail: {}/s tick ends, busiest senders {}",
                Math.round((Egress.tickEnds() - lastTickEnds) / seconds),
                Egress.drainTypes());
        }
        lastTickEnds = Egress.tickEnds();
        lastTotal = total;
        lastMoves = moves;
        lastRotations = rotations;
        windowStart = now;
        Runtime runtime = Runtime.getRuntime();
        long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
        long maxMb = runtime.maxMemory() / (1024L * 1024L);
        LOG.info(
            "tick health: worst tick {} ms, worst gap {} ms, worst burst {} ticks, worst submit {} ms over {} ticks, planner threads {}, heap {} of {} MB, gc {} ms in {} pauses",
            worstTick / 1_000_000L, worstGap / 1_000_000L, worstBurst, worstSubmit / 1_000_000L, ticks,
            plannerThreads(), usedMb, maxMb, gcMillis() - lastGcMillis, gcCount() - lastGcCount);
        lastGcMillis = gcMillis();
        lastGcCount = gcCount();
        worstTick = 0L;
        worstGap = 0L;
        worstBurst = 0;
        worstSubmit = 0L;
        ticks = 0;
    }

    private static long gcMillis() {
        long total = 0L;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            long time = bean.getCollectionTime();
            if (time > 0) total += time;
        }
        return total;
    }

    private static long gcCount() {
        long total = 0L;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            long count = bean.getCollectionCount();
            if (count > 0) total += count;
        }
        return total;
    }

    private static int plannerThreads() {
        int count = 0;
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().startsWith("NeoPathfinder-")) count++;
        }
        return count;
    }
}
