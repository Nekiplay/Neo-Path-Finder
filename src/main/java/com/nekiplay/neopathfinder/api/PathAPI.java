package com.nekiplay.neopathfinder.api;

import com.lambda.config.automation.AutomationConfig;
import com.lambda.config.blocks.DefaultPathingConfig;
import com.lambda.config.blocks.DefaultPathingRenderConfig;
import com.lambda.config.blocks.PathingConfig;
import com.lambda.config.blocks.RotationConfig;
import com.lambda.config.blocks.SmoothRotationConfig;
import com.lambda.interaction.managers.rotating.RotationMode;
import com.lambda.context.Automated;
import com.nekiplay.neopathfinder.pathing.actions.MotionConstraints;
import com.nekiplay.neopathfinder.pathing.api.PathingService;
import com.nekiplay.neopathfinder.pathing.core.ArrivalMode;
import com.nekiplay.neopathfinder.pathing.core.Stance;
import com.nekiplay.neopathfinder.pathing.search.PublishedPath;
import com.nekiplay.neopathfinder.pathing.session.PathingRequest;
import com.nekiplay.neopathfinder.pathing.session.PathingSession;
import com.nekiplay.neopathfinder.pathing.session.Telemetry;
import com.nekiplay.neopathfinder.pathing.world.snapshot.HazardRules;
import com.nekiplay.neopathfinder.util.Logger;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Public static API for the ported Lambda pathing engine ({@code pathing} package).
 * <p>
 * Typical usage:
 * <pre>{@code
 * PathAPI.addWaypoint(100, 70, -20);
 * PathAPI.addWaypoint(120, 70, -20);
 * PathAPI.start();
 * }</pre>
 * or a single call:
 * <pre>{@code
 * PathAPI.goTo(new BlockPos(100, 70, -20));
 * }</pre>
 * All mutating methods are static and thread-safe: calls from worker threads are
 * re-scheduled onto the client thread.
 * <p>
 * Completion callbacks ({@link #onFinish(Runnable)} / {@link #onFail(Runnable)}) are
 * polled from a client tick hook ({@link PathApiTicker}) and always run on the client
 * thread. A deliberate {@link #stop()} does not fire either callback.
 */
public final class PathAPI {

    private static final List<BlockPos> WAYPOINTS = new CopyOnWriteArrayList<>();
    private static final int MAX_PLANNER_THREADS = 64;
    private static final int MAX_SEARCH_DISTANCE = 64;

    private static volatile boolean sprintAllowed = true;
    private static volatile boolean saveFood = DefaultPathingConfig.INSTANCE.getSaveFood();
    private static volatile Runnable finishCallback;
    private static volatile int plannerThreads = DefaultPathingConfig.INSTANCE.getPlannerThreads();
    private static volatile int improverThreads = DefaultPathingConfig.INSTANCE.getImproverThreads();
    private static volatile Runnable failCallback;
    private static volatile boolean awaitingResult;
    private static volatile RotationConfig rotationProfile = RotationConfig.Human.INSTANCE;
    private static volatile boolean baritoneCache = DefaultPathingConfig.INSTANCE.getUseBaritoneCache();
    private static volatile int searchDistance = DefaultPathingConfig.INSTANCE.getSearchDistance();
    private static volatile boolean liveImprover = DefaultPathingConfig.INSTANCE.getLiveImprover();
    static {
        PathApiTicker.register();
    }

    private PathAPI() {
    }

    /* ------------------------------------------------------------------ */
    /* Movement                                                            */
    /* ------------------------------------------------------------------ */

    /**
     * Stops any running path, clears the waypoint queue and walks to the given block.
     */
    public static void goTo(BlockPos pos) {
        if (pos == null) {
            return;
        }
        onClient(() -> {
            stopInternal();
            WAYPOINTS.clear();
            WAYPOINTS.add(pos.immutable());
            startInternal();
        });
    }

    public static void goTo(int x, int y, int z) {
        goTo(new BlockPos(x, y, z));
    }

    /**
     * Queues a waypoint. Call {@link #start()} to walk through the queue in order.
     */
    public static void addWaypoint(BlockPos pos) {
        if (pos != null) {
            WAYPOINTS.add(pos.immutable());
        }
    }

    public static void addWaypoint(int x, int y, int z) {
        addWaypoint(new BlockPos(x, y, z));
    }

    /**
     * Starts walking through the queued waypoints. No-op when the queue is empty.
     */
    public static void start() {
        onClient(PathAPI::startInternal);
    }

    /**
     * Cancels the running path and any block find / entity follow. Keeps the queue.
     */
    public static void stop() {
        stop("Stopped");
    }

    /**
     * Cancels the running path. The reason is logged; the engine has no reason channel.
     */
    public static void stop(String reason) {
        onClient(() -> {
            stopInternal();
            if (reason != null && !reason.isEmpty()) {
                Logger.sendMessage("[Path] " + reason);
            }
        });
    }

    /**
     * Clears the waypoint queue. Does not stop a running path.
     */
    public static void clearWaypoints() {
        WAYPOINTS.clear();
    }

    /* ------------------------------------------------------------------ */
    /* State                                                               */
    /* ------------------------------------------------------------------ */

    /** True while the engine owns a session (planning, rehearsing or executing). */
    public static boolean isRunning() {
        return PathingService.INSTANCE.isRouting();
    }

    /** True only while the certified tape is being executed frame by frame. */
    public static boolean isPathing() {
        return PathingService.INSTANCE.getStatus() instanceof PathingSession.State.Executing;
    }

    public static boolean hasWaypoints() {
        return !WAYPOINTS.isEmpty();
    }

    /** Snapshot of the queued waypoints, in walking order. */
    public static List<BlockPos> getWaypoints() {
        return new ArrayList<>(WAYPOINTS);
    }

    /** Current engine state (Idle / Settling / Planning / Rehearsing / Aligning / Executing / Complete / Failed). */
    public static PathingSession.State getState() {
        return PathingService.INSTANCE.getStatus();
    }

    /**
     * The goal of the published path, or the last queued waypoint while planning,
     * or {@code null} when nothing is targeted.
     */
    public static BlockPos getCurrentTarget() {
        PublishedPath published = PathingService.INSTANCE.getTelemetry().getPublished();
        if (published != null) {
            return stanceToPos(published.getFinalGoal());
        }
        List<BlockPos> queue = getWaypoints();
        return queue.isEmpty() ? null : queue.get(queue.size() - 1);
    }

    /** The player's current feet block position, or {@code null} when not in a world. */
    public static BlockPos getCurrentPosition() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : BlockPos.containing(player.position());
    }

    /** Live walk telemetry of the new engine (published path, deviation, recoveries, trail, ...). */
    public static Telemetry getTelemetry() {
        return PathingService.INSTANCE.getTelemetry();
    }

    /** Status line of a running block find / entity follow, empty when none. */
    public static String getFindStatus() {
        return PathingService.INSTANCE.getFindStatus();
    }

    /* ------------------------------------------------------------------ */
    /* Configuration                                                       */
    /* ------------------------------------------------------------------ */

    /**
     * Allows or forbids sprinting. Takes effect on the next {@link #start()} /
     * {@link #goTo(BlockPos)}; a running session keeps its submitted config.
     */
    public static void setSprintAllowed(boolean allowed) {
        sprintAllowed = allowed;
    }

    public static boolean isSprintAllowed() {
        return sprintAllowed;
    }

    /**
     * When {@code true} the planner avoids sprinting and pays a jump penalty, trading
     * speed for hunger. Takes effect on the next path.
     */
    public static void setSaveFood(boolean save) {
        saveFood = save;
    }

    public static boolean isSaveFoodSaving() {
        return saveFood;
    }

    /**
     * Rollout threads used by the next path: one planner thread plus {@code threads - 1}
     * worker threads. Results are collected in batch order, so the plan does not depend on
     * the thread count, only the time it takes to find it.
     */
    public static void setPlannerThreads(int threads) {
        if (threads < 1 || threads > MAX_PLANNER_THREADS) {
            throw new IllegalArgumentException("planner threads must be 1.." + MAX_PLANNER_THREADS + ", got: " + threads);
        }
        plannerThreads = threads;
    }

    /**
     * Rollout threads used while a published plan is still being improved, either during
     * rehearsal before execution or live while the body walks. Independent of the planner
     * threads so the improver can grind on a plan without starving path search.
     */
    public static void setImproverThreads(int threads) {
        if (threads < 1 || threads > MAX_PLANNER_THREADS) {
            throw new IllegalArgumentException("improver threads must be 1.." + MAX_PLANNER_THREADS + ", got: " + threads);
        }
        improverThreads = threads;
    }

    public static int getImproverThreads() {
        return improverThreads;
    }

    public static int getPlannerThreads() {
        return plannerThreads;
    }

    /**
     * Reuses Baritone's on-disk chunk cache ({@code .bcr} regions) for the next path, so
     * distant terrain does not have to be streamed before planning starts. Missing files
     * are simply skipped.
     */
    public static void setBaritoneCacheAllowed(boolean allowed) {
        baritoneCache = allowed;
    }

    public static boolean isBaritoneCacheAllowed() {
        return baritoneCache;
    }

    /** How far the planner looks for known terrain in chunks, in chunks. */
    public static void setSearchDistance(int chunks) {
        if (chunks < 1 || chunks > MAX_SEARCH_DISTANCE) {
            throw new IllegalArgumentException("search distance must be 1.." + MAX_SEARCH_DISTANCE + ", got: " + chunks);
        }
        searchDistance = chunks;
    }

    public static int getSearchDistance() {
        return searchDistance;
    }

    /** Keeps refining a published plan while it is being executed. */
    public static void setLiveImprover(boolean enabled) {
        liveImprover = enabled;
    }

    public static boolean isLiveImprover() {
        return liveImprover;
    }

    /**
     * Replaces the rotation profile used by the next path. Units are degrees per tick
     * and degrees per tick squared, matching the planner's turn model, so the plan can
     * never contain a turn the executor cannot reproduce exactly.
     * <p>
     * Mode is {@code "Sync"} or {@code "Lock"} (case-insensitive).
     * {@code "Silent"} is rejected: it nulls the movement yaw the executor steers by.
     */
    public static void setRotationProfile(double turnSpeed, double turnAcceleration, double turnNoise, String mode) {
        rotationProfile = new SmoothRotationConfig(
                turnSpeed, turnAcceleration, turnNoise, parseRotationMode(mode), 0, 0);
    }

    /** Uses an existing profile, for example {@code RotationConfig.Instant.INSTANCE}. */
    public static void setRotationProfile(RotationConfig profile) {
        if (profile == null) {
            throw new IllegalArgumentException("rotation profile must not be null");
        }
        rotationProfile = profile;
    }

    public static RotationConfig getRotationProfile() {
        return rotationProfile;
    }

    public static double getTurnSpeed() {
        return rotationProfile.getTurnSpeed();
    }

    public static double getTurnAcceleration() {
        return rotationProfile.getTurnAcceleration();
    }

    public static double getTurnNoise() {
        return rotationProfile.getTurnNoise();
    }

    /** Current rotation mode name: {@code Sync} or {@code Lock}. */
    public static String getRotationMode() {
        return rotationProfile.getRotationMode().getDisplayName();
    }

    private static RotationMode parseRotationMode(String mode) {
        if (mode == null || mode.isEmpty()) {
            return RotationMode.Sync;
        }
        for (RotationMode candidate : RotationMode.values()) {
            if (candidate.name().equalsIgnoreCase(mode) || candidate.getDisplayName().equalsIgnoreCase(mode)) {
                if (candidate == RotationMode.Silent) {
                    break;
                }
                return candidate;
            }
        }
        throw new IllegalArgumentException("rotation mode must be Sync or Lock, got: " + mode);
    }

    /* ------------------------------------------------------------------ */
    /* Callbacks                                                           */
    /* ------------------------------------------------------------------ */

    /** Runs on the client thread when the walk completes. Replaces any previous callback. */
    public static void onFinish(Runnable callback) {
        finishCallback = callback;
    }

    /** Runs on the client thread when the walk fails. Replaces any previous callback. */
    public static void onFail(Runnable callback) {
        failCallback = callback;
    }

    /* ------------------------------------------------------------------ */
    /* Internals                                                           */
    /* ------------------------------------------------------------------ */

    private static void stopInternal() {
        awaitingResult = false;
        PathingService.INSTANCE.cancel();
    }

    private static void startInternal() {
        if (WAYPOINTS.isEmpty()) {
            return;
        }
        List<Stance> stances = new ArrayList<>(WAYPOINTS.size());
        for (BlockPos pos : WAYPOINTS) {
            stances.add(new Stance(pos.getX(), pos.getY(), pos.getZ()));
        }
        PathingRequest request = PathingService.INSTANCE.route(automation(), stances);
        awaitingResult = request != null;
    }

    private static Automated automation() {
        return new AutomationConfig(
                "PathAPI",
                new ApiPathingConfig(),
                DefaultPathingRenderConfig.INSTANCE,
                rotationProfile);

    }
    private static BlockPos stanceToPos(Stance stance) {
        return new BlockPos(stance.getX(), stance.getY(), stance.getZ());
    }

    /** Called from {@link PathApiTicker} on the client thread every tick. */
    static void pollCompletion() {
        if (!awaitingResult || PathingService.INSTANCE.isRouting()) {
            return;
        }
        awaitingResult = false;
        PathingSession.State state = PathingService.INSTANCE.getStatus();
        if (state instanceof PathingSession.State.Complete) {
            runCallback(finishCallback);
        } else if (state instanceof PathingSession.State.Failed failed) {
            Logger.sendWarning("[Path] Failed: " + failed.getReason());
            runCallback(failCallback);
        }
        // Idle after an external cancel: no callback.
    }

    private static void runCallback(Runnable callback) {
        if (callback == null) {
            return;
        }
        try {
            callback.run();
        } catch (Throwable t) {
            Logger.sendError("[Path] Callback threw: " + t);
        }
    }

    private static void onClient(Runnable action) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) {
            action.run();
        } else {
            mc.execute(action);
        }
    }

    /**
     * Delegates every setting to {@link DefaultPathingConfig} except sprinting,
     * which follows {@link PathAPI#setSprintAllowed(boolean)}.
     */
    private static final class ApiPathingConfig implements PathingConfig {

        private final PathingConfig base = DefaultPathingConfig.INSTANCE;

        @Override public boolean getAllowSprint() { return sprintAllowed; }
        @Override public boolean getSaveFood() { return saveFood; }
        @Override public boolean getAllowClimbing() { return base.getAllowClimbing(); }
        @Override public boolean getAllowSwimming() { return base.getAllowSwimming(); }
        @Override public boolean getAllowDiving() { return base.getAllowDiving(); }
        @Override public double getDiveSeconds() { return base.getDiveSeconds(); }
        @Override public boolean getUnlimitedAir() { return base.getUnlimitedAir(); }
        @Override public int getMaxJumpSpan() { return base.getMaxJumpSpan(); }
        @Override public boolean getAllowNeoJumps() { return base.getAllowNeoJumps(); }
        @Override public boolean getAllowSlimeBounces() { return base.getAllowSlimeBounces(); }
        @Override public int getMaxBounceDrop() { return base.getMaxBounceDrop(); }
        @Override public boolean getOpenDoors() { return base.getOpenDoors(); }
        @Override public boolean getCloseDoors() { return base.getCloseDoors(); }
        @Override public boolean getAvoidFire() { return base.getAvoidFire(); }
        @Override public boolean getAvoidCacti() { return base.getAvoidCacti(); }
        @Override public boolean getSneakOnMagma() { return base.getSneakOnMagma(); }
        @Override public boolean getAvoidLavaEdges() { return base.getAvoidLavaEdges(); }
        @Override public boolean getAvoidMobs() { return base.getAvoidMobs(); }
        @Override public boolean getIgnoreFallDamage() { return base.getIgnoreFallDamage(); }
        @Override public double getFallDamageLimit() { return base.getFallDamageLimit(); }
        @Override public double getGoalRadius() { return base.getGoalRadius(); }
        @Override public boolean getTouchArrival() { return base.getTouchArrival(); }
        @Override public double getTouchRestRadius() { return base.getTouchRestRadius(); }
        @Override public ArrivalMode getWaypointArrival() { return base.getWaypointArrival(); }
        @Override public double getFrontierTicksPerBlock() { return base.getFrontierTicksPerBlock(); }
        @Override public int getHorizonRunwayFrames() { return base.getHorizonRunwayFrames(); }
        @Override public int getHorizonCommitFrames() { return base.getHorizonCommitFrames(); }
        @Override public int getCoarseExpansionBudget() { return base.getCoarseExpansionBudget(); }
        @Override public int getWindowExpansionBudget() { return base.getWindowExpansionBudget(); }
        @Override public int getBootstrapDelayMillis() { return base.getBootstrapDelayMillis(); }
        @Override public int getPlannerThreads() { return plannerThreads; }
        @Override public int getImproverThreads() { return improverThreads; }
        @Override public boolean getUseBaritoneCache() { return baritoneCache; }
        @Override public int getSearchDistance() { return searchDistance; }
        @Override public boolean getDumpFailedPlans() { return base.getDumpFailedPlans(); }
        @Override public boolean getDumpAllPlans() { return base.getDumpAllPlans(); }
        @Override public boolean getLiveImprover() { return liveImprover; }
        @Override public int getMaxFrames() { return MotionConstraints.DEFAULT_MAX_FRAMES; }

        @Override
        public HazardRules getHazards() {
            return new HazardRules(getAvoidFire(), getAvoidCacti(), getSneakOnMagma(), getOpenDoors());
        }
    }
}