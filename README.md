# NeoPathfinder (pathfinder-only)

Fabric client mod for Minecraft Java Edition **26.2** that contains only the pathfinder:
A* over feet block positions, tick-accurate move generation, smooth key/rotation playback,
and in-world path rendering.

## What is in this build

- `com.nekiplay.neopathfinder.pathfinder` — `PathManager` (request queue + search dispatch) and
  `PathExecutor` (per-tick follower: key presses, rotation easing, jump timing, stuck/timeout detection).
- `com.nekiplay.neopathfinder.pathfinder.calculate` — `AStarPathFinder`, `Path`/`PathNode`, `PathfindingTelemetry`.
- `com.nekiplay.neopathfinder.pathfinder.movement` — moves (traverse, ascend, descend, diagonal, fall) and `CalculationContext`.
- `com.nekiplay.neopathfinder.api.PathAPI` — public static API for other mods/scripts.
- `com.nekiplay.neopathfinder.command.PathCommand` — `/path` client command.
- Path rendering in-world (green nodes + connecting line).

Everything else from the original NeoPathfinder (mining/commission/fishing macros, route miner,
config GUI, HUD, failsafes, macro recorder, route graph, tablist/scoreboard mirroring) was removed.

## Commands

```
/path <x> <y> <z>      walk to coordinates (replaces current path)
/path add <x> <y> <z>  append a waypoint
/path start            walk through the queued waypoints in order
/path goto <x> <y> <z> same as bare /path
/path list             list queued waypoints
/path clear            clear the waypoint queue
/path stop             stop following
/path stats            last search telemetry (ms, expanded nodes, path length)
/path config           show the active turn profile
/path config <speed> <accel> <noise> [Sync|Lock]   set it (degrees per tick)
/path config sprint [on|off]                   allow or forbid sprinting (bare: toggle)
/path config food [on|off]                     save food: no sprinting, jump penalty (bare: toggle)
/path config threads <n>                      rollout threads, 1..64 (bare: show)
/path config cache [on|off]                    reuse Baritone's .bcr chunk cache (bare: toggle, default on)
/path config distance <chunks>                 terrain lookup radius in chunks, 1..64 (capped by view distance)
/path config improver [on|off]                 keep refining a plan while it executes (bare: toggle)
/path config improverthreads <n>               rollout threads for the improver, 1..64 (default 8)
/path config reset     back to the smooth default, sprint on, food saving on, threads 4, improver 8, cache on
/path preset smooth    Human  — 40°/tick, 80°/tick², 2.5° noise (default)
/path preset fast      Steady — 70°/tick, 140°/tick², 1.0° noise
/path preset instant   Instant — 180°/tick, 360°/tick², no noise (old snapping behaviour, re-enables Neo jumps)
```

## API (all static)

```java
import com.nekiplay.neopathfinder.api.PathAPI;

// single destination
PathAPI.goTo(new BlockPos(100, 70, -20));

// or several waypoints in one run
PathAPI.addWaypoint(100, 70, -20);
PathAPI.addWaypoint(120, 70, -20);
PathAPI.start();

PathAPI.isRunning();          // queue/executor active
PathAPI.isPathing();          // executor currently following a segment
PathAPI.getWaypoints();       // List<BlockPos>, traversal order
PathAPI.getCurrentTarget();   // BlockPos or null
PathAPI.getCurrentPosition(); // segment start, or null
PathAPI.getTelemetry();       // Telemetry (search/smoothing duration, nodes)
PathAPI.setSprintAllowed(false);
PathAPI.setSaveFood(false);    // any pathing knob has a setter + getter
PathAPI.setOpenDoors(true);
PathAPI.setCloseDoors(true);
PathAPI.setRotationMode("Lock"); // Sync | Lock, applies on next start
PathAPI.setRotationProfile(40.0, 80.0, 2.5, "Sync"); // turn°/tick, accel°/tick², noise°, mode
PathAPI.onFinish(() -> { });  // fired once when the queue completes
PathAPI.onFail(() -> { });    // fired once when a search/segment fails
PathAPI.stop("reason");
```

Methods are safe to call off the client thread: they re-dispatch onto it.

## Lua scripting (NeoScripts)

`lua/lib/pathfinder.lua` is a NeoScripts library that reaches the same API through
LuaJava reflection (`luajava.bindClass`), so no Java bindings are needed — NeoScripts
maps the Minecraft class names itself.

Install (instance `config` folder):

```
config/neoscripts/scripts/lib/pathfinder.lua
config/neoscripts/scripts/neopath_walk.lua   -- test script, walks to -300 -61 -83
```

Usage:

```lua
local pf = require("pathfinder")

pf.on_finish(function() pf.log("done") end)
pf.on_fail(function() pf.log("no path") end)
pf.go(-300, -61, -83)          -- go / add_waypoint / start / stop / clear

pf.is_running()                -- queue active
pf.is_pathing()                -- a segment is being followed
pf.pos()                       -- {x, y, z} of the player
pf.target()                    -- BlockPos table of the current node
pf.waypoints()                 -- queued destinations
pf.telemetry()                 -- last search: path_length, total_ms, expanded_nodes, ...
pf.set_sprint(false)
pf.set_save_food(false)        -- every pathing knob has set_/is_/get_
pf.set_open_doors(true)
pf.set_close_doors(true)
pf.set_rotation_mode("Lock")   -- camera follows the path, physics stay silent
pf.set_rotation_profile(40, 80, 2.5, "Sync")  -- turn°/tick, accel°, noise°, Sync|Lock
pf.get_rotation_profile()                   -- {turnSpeed, turnAcceleration, turnNoise, mode}
pf.set_planner_threads(4)                   -- 1..64 rollout threads for path search
pf.set_improver_threads(8)                  -- 1..64 rollout threads for the plan improver
pf.set_baritone_cache(true)                 -- reuse Baritone .bcr chunk cache (default on)
pf.set_search_distance(8)                   -- chunks searched for cached terrain
pf.set_live_improver(true)                  -- keep improving the plan during execution
pf.get_planning_settings()                  -- {threads, improverThreads, baritoneCache, searchDistance, liveImprover}
pf.on_tick(function() end)     -- returns an unregister function
pf.bind("net.minecraft.core.BlockPos")  -- any other class, via luajava
```

Load the test script in game with `/lua load neopath_walk`.

Every Java call in this LuaJ build takes an explicit `self`, so use `:` — including static
methods (`API:goTo(...)`, `Minecraft:getInstance()`); `obj.method()` raises
`method cannot be called without instance`. NeoScripts' own modules (`player`, `world`)
keep the dot form.

## Build

```
gradlew build
```

- JDK 25 toolchain, Fabric Loom 1.17.11, Kotlin 2.4.0, Minecraft 26.2.
- `gradle/gradle-daemon-jvm.properties` pins the Gradle daemon JVM to 21. On machines
  without a JDK 21 the file must be removed or its `toolchainVersion` changed before building.

## Known limitations

- Physics/move costs in `src/main/kotlin/com/nekiplay/neopathfinder/pathfinder/costs/ActionCost.kt`
  still contain literal constants (`0.08`, `0.98`, `0.91`, ...). Per `AGENTS.md` these are
  `TODO(extract)` items — they should be read from the 26.2 runtime instead of hardcoded.
- The oracle tests required by `AGENTS.md` §6 are not part of this build yet.

## Credits

Original Mighty Miner mod by **Tama**, **Osama**, **Nima0908**, **Mr. Shadow**, **Nathan**, **JellyLab**.
Pathfinder logic follows Baritone's approach. Updates by **GrishMahat**, **NorySight**, **ItNory**.