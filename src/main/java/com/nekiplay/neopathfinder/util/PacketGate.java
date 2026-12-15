package com.nekiplay.neopathfinder.util;

/**
 * Keeps the per-packet hook silent while no path is being planned or executed, so
 * the mod costs nothing on the netty thread when it is not doing anything.
 * Lives outside the mixin package: classes there cannot be referenced directly.
 */
public final class PacketGate {

    public static volatile boolean enabled = false;

    /**
     * Gates WorldEvent.BlockUpdate. Level#updatePOIOnBlockStateChange runs for every
     * block state change in the level, chunk loads included: posting an event there
     * allocated an object plus a listener dispatch per changed block, which stalled
     * the render thread for hundreds of milliseconds and made the client burst ticks.
     */
    public static volatile boolean worldEvents = false;

    /**
     * Gates DeltaTracker catch-up capping. Only an active pathing session needs the
     * client to run at most one tick per frame; normal play keeps vanilla timing.
     */
    public static volatile boolean capCatchUp = false;

    private PacketGate() {
    }
}
