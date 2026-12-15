package com.nekiplay.neopathfinder.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.lambda.config.blocks.DefaultPathingConfig;
import com.lambda.config.blocks.RotationConfig;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.nekiplay.neopathfinder.api.PathAPI;
import com.nekiplay.neopathfinder.pathing.api.PathingService;
import com.nekiplay.neopathfinder.pathing.search.PublishedPath;
import com.nekiplay.neopathfinder.pathing.session.PathingSession;
import com.nekiplay.neopathfinder.pathing.session.Telemetry;
import com.nekiplay.neopathfinder.util.Logger;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * {@code /path x y z} — walk to the given coordinates (relative {@code ~} / {@code ~n} supported).
 * Waypoint mode: {@code /path add x y z} … then {@code /path start} walks through them in order.
 * Also exposes {@code /path goto}, {@code /path stop|cancel}, {@code /path clear},
 * {@code /path list}, {@code /path stats}, {@code /path find <block>}, and the turn profile knobs
 * {@code /path config} / {@code /path preset smooth|fast|instant}.
 */
public final class PathCommand {

    private PathCommand() {
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        LiteralArgumentBuilder<FabricClientCommandSource> root = literal("path")
                .executes(context -> {
                    BlockPos current = PathAPI.getCurrentTarget();
                    Logger.sendMessage("[Path] " + describeState(PathAPI.getState())
                            + ", queued=" + PathAPI.getWaypoints().size()
                            + (current == null ? "" : ", target=" + format(current)));
                    String findStatus = PathAPI.getFindStatus();
                    if (findStatus != null && !findStatus.isEmpty()) {
                        Logger.sendMessage("[Path] find: " + findStatus);
                    }
                    return 1;
                })
                .then(coordinates("goto", PathCommand::executeGoTo))
                .then(coordinates("add", PathCommand::executeAdd))
                .then(literal("start").executes(context -> {
                    int queued = PathAPI.getWaypoints().size();
                    if (queued == 0) {
                        Logger.sendWarning("[Path] Queue is empty. Add points with /path add x y z.");
                        return 0;
                    }
                    PathAPI.start();
                    Logger.sendMessage("[Path] Walking through " + queued + " queued point(s).");
                    return 1;
                }))
                .then(literal("stop").executes(context -> {
                    PathAPI.stop("Stopped by command");
                    return 1;
                }))
                .then(literal("cancel").executes(context -> {
                    PathAPI.stop("Cancelled by command");
                    return 1;
                }))
                .then(literal("clear").executes(context -> {
                    PathAPI.clearWaypoints();
                    Logger.sendMessage("[Path] Waypoint queue cleared.");
                    return 1;
                }))
                .then(literal("list").executes(context -> {
                    List<BlockPos> waypoints = PathAPI.getWaypoints();
                    if (waypoints.isEmpty()) {
                        Logger.sendMessage("[Path] Queue is empty.");
                        return 1;
                    }
                    StringBuilder line = new StringBuilder("[Path] " + waypoints.size() + " waypoint(s):");
                    for (int i = 0; i < waypoints.size(); i++) {
                        line.append(' ').append(i + 1).append(')').append(format(waypoints.get(i)));
                    }
                    Logger.sendMessage(line.toString());
                    return 1;
                }))
                .then(literal("stats").executes(context -> {
                    printStats();
                    return 1;
                }))
                .then(literal("config")
                        .executes(context -> {
                            printConfig();
                            return 1;
                        })
                        .then(literal("reset").executes(context -> resetConfig()))
                        .then(literal("sprint")
                                .executes(context -> setSprint(!PathAPI.isSprintAllowed()))
                                .then(argument("state", StringArgumentType.word())
                                        .executes(context -> setSprint(StringArgumentType.getString(context, "state")))))
                        .then(literal("food")
                                .executes(context -> setSaveFood(!PathAPI.isSaveFoodSaving()))
                                .then(argument("state", StringArgumentType.word())
                                        .executes(context -> setSaveFood(StringArgumentType.getString(context, "state")))))
                        .then(literal("threads")
                                .executes(context -> {
                                    printConfig();
                                    return 1;
                                })
                                .then(argument("count", IntegerArgumentType.integer(1, 64))
                                        .executes(context -> setPlannerThreads(IntegerArgumentType.getInteger(context, "count")))))
                        .then(literal("improverthreads")
                                .executes(context -> {
                                    printConfig();
                                    return 1;
                                })
                                .then(argument("count", IntegerArgumentType.integer(1, 64))
                                        .executes(context -> setImproverThreads(IntegerArgumentType.getInteger(context, "count")))))
                        .then(literal("cache")
                                .executes(context -> setBaritoneCache(!PathAPI.isBaritoneCacheAllowed()))
                                .then(argument("state", StringArgumentType.word())
                                        .executes(context -> setBaritoneCache(StringArgumentType.getString(context, "state")))))
                        .then(literal("distance")
                                .then(argument("chunks", IntegerArgumentType.integer(1, 64))
                                        .executes(context -> setSearchDistance(IntegerArgumentType.getInteger(context, "chunks")))))
                        .then(literal("improver")
                                .executes(context -> setLiveImprover(!PathAPI.isLiveImprover()))
                                .then(argument("state", StringArgumentType.word())
                                        .executes(context -> setLiveImprover(StringArgumentType.getString(context, "state")))))

                        .then(argument("turnSpeed", DoubleArgumentType.doubleArg(0.0))
                                .then(argument("turnAcceleration", DoubleArgumentType.doubleArg(0.0))
                                        .then(argument("turnNoise", DoubleArgumentType.doubleArg(0.0))
                                                .executes(context -> applyRotationProfile(context, "Sync"))
                                                .then(argument("mode", StringArgumentType.word())
                                                        .executes(context -> applyRotationProfile(context,
                                                                StringArgumentType.getString(context, "mode"))))))))
                .then(literal("preset")
                        .executes(context -> {
                            printConfig();
                            Logger.sendMessage("[Path] Presets: smooth|human (40/80/2.5), fast|steady (70/140/1.0), instant (180/360/0, old behaviour).");
                            return 1;
                        })
                        .then(literal("smooth").executes(context -> applyRotationProfile(RotationConfig.Human.INSTANCE)))
                        .then(literal("human").executes(context -> applyRotationProfile(RotationConfig.Human.INSTANCE)))
                        .then(literal("fast").executes(context -> applyRotationProfile(RotationConfig.Steady.INSTANCE)))
                        .then(literal("steady").executes(context -> applyRotationProfile(RotationConfig.Steady.INSTANCE)))
                        .then(literal("instant").executes(context -> applyRotationProfile(RotationConfig.Instant.INSTANCE))))

                .then(literal("find").then(argument("block", StringArgumentType.greedyString())
                        .executes(PathCommand::executeFind)))
                // Bare "/path x y z" — same as goto.
                .then(coordinates(null, PathCommand::executeGoTo));

        dispatcher.register(root);
    }

    /* ------------------------------------------------------------------ */
    /* Coordinate arguments                                                */
    /* ------------------------------------------------------------------ */

    private interface CoordinateAction {
        int run(CommandContext<FabricClientCommandSource> context, BlockPos pos);
    }

    private static final SimpleCommandExceptionType BAD_COORDINATE =
            new SimpleCommandExceptionType(() -> "Expected a coordinate");

    /** Reads one whitespace-delimited token; unlike word() it accepts {@code ~} relatives. */
    private static final ArgumentType<String> COORD = new ArgumentType<>() {
        @Override
        public String parse(StringReader reader) throws CommandSyntaxException {
            int start = reader.getCursor();
            while (reader.canRead() && reader.peek() != ' ') {
                reader.skip();
            }
            String token = reader.getString().substring(start, reader.getCursor());
            if (!isCoordinate(token)) {
                throw BAD_COORDINATE.createWithContext(reader);
            }
            return token;
        }
    };

    private static boolean isCoordinate(String token) {
        if (token.isEmpty()) {
            return false;
        }
        if (token.equals("~")) {
            return true;
        }
        try {
            String number = token.startsWith("~") ? token.substring(1) : token;
            return Double.isFinite(Double.parseDouble(number));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Builds {@code <name> x y z} (or bare {@code x y z} when name is null).
     * Coordinates are words so {@code ~} and {@code ~n} relatives work client-side.
     */
    private static ArgumentBuilder<FabricClientCommandSource, ?> coordinates(String name, CoordinateAction action) {
        ArgumentBuilder<FabricClientCommandSource, ?> z = argument("z", COORD)
                .executes(context -> {
                    BlockPos pos = parsePos(context);
                    return pos == null ? 0 : action.run(context, pos);
                });
        ArgumentBuilder<FabricClientCommandSource, ?> y = argument("y", COORD).then(z);
        ArgumentBuilder<FabricClientCommandSource, ?> x = argument("x", COORD).then(y);
        return name == null ? x : literal(name).then(x);
    }

    private static BlockPos parsePos(CommandContext<FabricClientCommandSource> context) {
        Vec3 origin = context.getSource().getPlayer().position();
        try {
            int x = parseCoord(StringArgumentType.getString(context, "x"), origin.x);
            int y = parseCoord(StringArgumentType.getString(context, "y"), origin.y);
            int z = parseCoord(StringArgumentType.getString(context, "z"), origin.z);
            return new BlockPos(x, y, z);
        } catch (NumberFormatException e) {
            Logger.sendError("[Path] Bad coordinates. Use integers or relatives like ~ ~1 ~-3.");
            return null;
        }
    }

    /** {@code ~} = origin, {@code ~n} = origin + n, otherwise an absolute value. */
    private static int parseCoord(String token, double origin) {
        if (token.equals("~")) {
            return Mth.floor(origin);
        }
        if (token.startsWith("~")) {
            return Mth.floor(origin + Double.parseDouble(token.substring(1)));
        }
        return Mth.floor(Double.parseDouble(token));
    }

    /* ------------------------------------------------------------------ */
    /* Actions                                                             */
    /* ------------------------------------------------------------------ */

    private static int executeGoTo(CommandContext<FabricClientCommandSource> context, BlockPos pos) {
        PathAPI.goTo(pos);
        Logger.sendMessage("[Path] Going to " + format(pos) + ".");
        return 1;
    }

    private static int executeAdd(CommandContext<FabricClientCommandSource> context, BlockPos pos) {
        PathAPI.addWaypoint(pos);
        Logger.sendMessage("[Path] Queued " + format(pos) + " (" + PathAPI.getWaypoints().size() + " total). Use /path start.");
        return 1;
    }

    private static int executeFind(CommandContext<FabricClientCommandSource> context) {
        String name = StringArgumentType.getString(context, "block").trim();
        Identifier id = Identifier.tryParse(name);
        if (id == null) {
            Logger.sendError("[Path] Invalid block id: " + name);
            return 0;
        }
        Optional<Block> found = BuiltInRegistries.BLOCK.getOptional(id);
        if (found.isEmpty()) {
            Logger.sendError("[Path] Unknown block: " + id);
            return 0;
        }
        Block block = found.get();
        PathingService.INSTANCE.find(id.toString(), biw -> biw.getState().is(block), false);
        Logger.sendMessage("[Path] Searching for " + id + ". /path stop cancels; /path shows progress.");
        return 1;
    }

    /* ------------------------------------------------------------------ */
    /* Formatting                                                          */
    /* ------------------------------------------------------------------ */

    private static void printConfig() {
        RotationConfig profile = PathAPI.getRotationProfile();
        Logger.sendMessage(String.format(Locale.ROOT,
                "[Path] turn: speed=%.1f°/tick accel=%.1f°/tick² noise=%.1f° mode=%s",
                profile.getTurnSpeed(), profile.getTurnAcceleration(), profile.getTurnNoise(),
                profile.getRotationMode().getDisplayName()));
        Logger.sendMessage("[Path] sprint=" + (PathAPI.isSprintAllowed() ? "on" : "off")
                + ", saveFood=" + (PathAPI.isSaveFoodSaving() ? "on" : "off"));
        Logger.sendMessage("[Path] threads=" + PathAPI.getPlannerThreads()
                + ", improverThreads=" + PathAPI.getImproverThreads()
                + ", cache=" + (PathAPI.isBaritoneCacheAllowed() ? "on" : "off")
                + ", distance=" + PathAPI.getSearchDistance()
                + ", improver=" + (PathAPI.isLiveImprover() ? "on" : "off"));
    }

    private static int resetConfig() {
        PathAPI.setRotationProfile(RotationConfig.Human.INSTANCE);
        PathAPI.setSprintAllowed(true);
        PathAPI.setSaveFood(true);
        PathAPI.setPlannerThreads(DefaultPathingConfig.INSTANCE.getPlannerThreads());
        PathAPI.setImproverThreads(DefaultPathingConfig.INSTANCE.getImproverThreads());
        PathAPI.setBaritoneCacheAllowed(DefaultPathingConfig.INSTANCE.getUseBaritoneCache());
        PathAPI.setSearchDistance(DefaultPathingConfig.INSTANCE.getSearchDistance());
        PathAPI.setLiveImprover(DefaultPathingConfig.INSTANCE.getLiveImprover());
        Logger.sendMessage("[Path] Config reset to defaults; applies to the next path.");
        return 1;
    }

    private static int setSprint(boolean allowed) {
        PathAPI.setSprintAllowed(allowed);
        printConfig();
        Logger.sendMessage("[Path] Sprint " + (allowed ? "enabled" : "disabled") + "; applies to the next path.");
        return 1;
    }

    private static int setSprint(String token) {
        Boolean state = parseState(token);
        return state == null ? 0 : setSprint(state);
    }

    private static int setSaveFood(boolean save) {
        PathAPI.setSaveFood(save);
        printConfig();
        Logger.sendMessage("[Path] Save food " + (save ? "enabled (no sprinting, jump penalty)" : "disabled")
                + "; applies to the next path.");
        return 1;
    }

    private static int setSaveFood(String token) {
        Boolean state = parseState(token);
        return state == null ? 0 : setSaveFood(state);
    }

    private static int setPlannerThreads(int threads) {
        PathAPI.setPlannerThreads(threads);
        printConfig();
        Logger.sendMessage("[Path] Planner threads " + threads + "; applies to the next path.");
        return 1;
    }

    private static int setImproverThreads(int threads) {
        PathAPI.setImproverThreads(threads);
        printConfig();
        Logger.sendMessage("[Path] Improver threads " + threads + "; applies to the next path.");
        return 1;
    }

    private static int setBaritoneCache(boolean allowed) {
        PathAPI.setBaritoneCacheAllowed(allowed);
        printConfig();
        Logger.sendMessage("[Path] Baritone cache " + (allowed ? "enabled" : "disabled")
                + "; applies to the next path.");
        return 1;
    }

    private static int setBaritoneCache(String token) {
        Boolean state = parseState(token);
        return state == null ? 0 : setBaritoneCache(state);
    }

    private static int setSearchDistance(int chunks) {
        PathAPI.setSearchDistance(chunks);
        printConfig();
        Logger.sendMessage("[Path] Search distance " + chunks + " chunks; applies to the next path.");
        return 1;
    }

    private static int setLiveImprover(boolean enabled) {
        PathAPI.setLiveImprover(enabled);
        printConfig();
        Logger.sendMessage("[Path] Live improver " + (enabled ? "enabled" : "disabled")
                + "; applies to the next path.");
        return 1;
    }

    private static int setLiveImprover(String token) {
        Boolean state = parseState(token);
        return state == null ? 0 : setLiveImprover(state);
    }

    private static Boolean parseState(String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "on", "true", "yes", "1" -> Boolean.TRUE;
            case "off", "false", "no", "0" -> Boolean.FALSE;
            default -> {
                Logger.sendError("[Path] Expected on or off, got: " + token);
                yield null;
            }
        };
    }

    private static int applyRotationProfile(CommandContext<FabricClientCommandSource> context, String mode) {
        try {
            PathAPI.setRotationProfile(
                    DoubleArgumentType.getDouble(context, "turnSpeed"),
                    DoubleArgumentType.getDouble(context, "turnAcceleration"),
                    DoubleArgumentType.getDouble(context, "turnNoise"),
                    mode);
        } catch (IllegalArgumentException e) {
            Logger.sendError("[Path] " + e.getMessage());
            return 0;
        }
        printConfig();
        Logger.sendMessage("[Path] Applies to the next path; /path config reset restores the smooth default.");
        return 1;
    }

    private static int applyRotationProfile(RotationConfig profile) {
        PathAPI.setRotationProfile(profile);
        printConfig();
        Logger.sendMessage("[Path] Applies to the next path.");
        return 1;
    }

    private static void printStats() {
        Telemetry telemetry = PathAPI.getTelemetry();
        Logger.sendMessage("[Path] " + describeState(PathAPI.getState())
                + String.format(Locale.ROOT,
                " | leg=%d queued=%d dev=%.3f adopted=%d recoveries=%d rejected=%d",
                telemetry.getLeg(), telemetry.getQueuedWaypoints(), telemetry.getMaxDeviation(),
                telemetry.getAdopted(), telemetry.getRecoveries(), telemetry.getRejectedImprovements()));
        Logger.sendMessage(String.format(Locale.ROOT,
                "[Path] holds=%d repairs=%d pushes=%d restarts=%d trail=%d cadence=%s",
                telemetry.getHolds(), telemetry.getRepairs(), telemetry.getPushes(),
                telemetry.getSessionRestarts(), telemetry.getTrail().size(), telemetry.getCadence()));
        PublishedPath published = telemetry.getPublished();
        if (published != null) {
            Logger.sendMessage(String.format(Locale.ROOT,
                    "[Path] plan: frames=%d partial=%s goal=%s attempts=%d planMillis=%d lowerBound=%.1f excess=%.2f",
                    published.getPlan().getTape().getFrameCount(), published.getPartial(),
                    format(new BlockPos(published.getFinalGoal().getX(), published.getFinalGoal().getY(), published.getFinalGoal().getZ())),
                    published.getAttempts(), published.getPlanMillis(),
                    published.getRoute().getLowerBoundTicks(), published.getExcessRatio()));
        }
    }

    private static String describeState(PathingSession.State state) {
        if (state instanceof PathingSession.State.Idle) {
            return "idle";
        }
        if (state instanceof PathingSession.State.Settling settling) {
            return "settling " + settling.getGoal();
        }
        if (state instanceof PathingSession.State.Planning planning) {
            return "planning " + planning.getGoal();
        }
        if (state instanceof PathingSession.State.Rehearsing rehearsing) {
            return "rehearsing " + rehearsing.getGoal()
                    + " (improvements=" + rehearsing.getImprovements()
                    + (rehearsing.getFinished() ? ", finished" : "") + ")";
        }
        if (state instanceof PathingSession.State.Aligning aligning) {
            return String.format(Locale.ROOT, "aligning leg=%d yawError=%.1f", aligning.getLeg(), aligning.getYawError());
        }
        if (state instanceof PathingSession.State.Executing executing) {
            return "executing frame " + executing.getFrame() + "/" + executing.getFrames() + " leg=" + executing.getLeg();
        }
        if (state instanceof PathingSession.State.Complete complete) {
            return "complete (" + complete.getFrames() + " frames, " + complete.getLegs() + " legs)";
        }
        if (state instanceof PathingSession.State.Failed failed) {
            return "failed: " + failed.getReason();
        }
        return state.toString();
    }

    private static String format(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}