--[[
    pathfinder.lua - NeoPathfinder bridge for NeoScripts.

    Targets the ported lambda engine (com.nekiplay.neopathfinder.pathing)
    through the static Java facade com.nekiplay.neopathfinder.api.PathAPI.
    MC 26.2 official mappings.

    No Java glue code: everything goes through LuaJava reflection
    (`luajava.bindClass` / `luajava.newInstance` / `luajava.createProxy`),
    which NeoScripts already provides (its `luajava` table is a
    Minecraft-aware LuajavaLib, so named/intermediary classes resolve).

    Install: copy this file to
        <instance>/config/neoscripts/scripts/lib/pathfinder.lua
    Use:      local pf = require("pathfinder")

    The raw API is always reachable: `pf.api` is the bound
    com.nekiplay.neopathfinder.api.PathAPI class, `pf.java.bind(name)`
    binds any other class.
    Every PathingConfig and RotationConfig knob has a wrapper here
    (set_save_food, set_open_doors, set_rotation_mode, set_turn_speed, ...).

]]

local M = {}

local ok, err = pcall(function()
    M.bind = function(name)
        return luajava.bindClass(name)
    end

    local unpack_fn = table.unpack or unpack

    M.new = function(name, ...)
        local args = { ... }
        return luajava.newInstance(name, unpack_fn(args))
    end

    M.api = M.bind("com.nekiplay.neopathfinder.api.PathAPI")
    -- Not fatal: positions can also come from the NeoScripts `player` module.
    pcall(function()
        M.minecraft = M.bind("net.minecraft.client.Minecraft"):getInstance()
    end)
end)

if not ok then
    error("pathfinder.lua: cannot bind the NeoPathfinder API (" .. tostring(err) .. ")\n" ..
        "Is the NeoPathfinder mod installed and the class name unchanged?")
end

local API = M.api

local function player()
    if M.minecraft == nil then
        return nil
    end
    return M.minecraft.player
end

local playerModule = nil

local function modPlayer()
    if playerModule == nil then
        local loaded, mod = pcall(require, "player")
        playerModule = loaded and mod or false
    end
    return playerModule or nil
end

local function blockpos(x, y, z)
    return M.new("net.minecraft.core.BlockPos", math.floor(x), math.floor(y), math.floor(z))
end

M.blockpos = blockpos

local function to_table(pos)
    if pos == nil then
        return nil
    end
    return { x = pos:getX(), y = pos:getY(), z = pos:getZ() }
end

M.to_table = to_table

-- logging ---------------------------------------------------------------

local function say(text)
    local p = player()
    if p ~= nil then
        -- MC 26.2 official: Player.displayClientMessage(Component, boolean)
        local sent = pcall(function()
            local component = M.bind("net.minecraft.network.chat.Component"):literal(tostring(text))
            p:displayClientMessage(component, false)
        end)
        if sent then
            return
        end
    end
    local mod = modPlayer()
    if mod ~= nil then
        local sent = pcall(mod.addMessage, tostring(text))
        if sent then
            return
        end
    end
    print(text)
end

M.log = say

-- movement --------------------------------------------------------------

--- Stops the current path, clears the queue and walks to x, y, z (block coordinates).
function M.go(x, y, z)
    API:goTo(blockpos(x, y, z))
end

--- Appends a waypoint to the queue (the path continues from the previous point).
function M.add_waypoint(x, y, z)
    API:addWaypoint(blockpos(x, y, z))
end

--- Starts following the queued waypoints.
function M.start()
    API:start()
end

--- Stops following and clears the queue.
function M.stop(reason)
    if reason ~= nil then
        API:stop(tostring(reason))
    else
        API:stop()
    end
end

--- Clears the waypoint queue without stopping the current segment.
function M.clear()
    API:clearWaypoints()
end

-- state ----------------------------------------------------------------

function M.is_running()
    return API:isRunning()
end

--- True only while the certified trajectory is executed frame by frame.
function M.is_pathing()
    return API:isPathing()
end

function M.has_waypoints()
    return API:hasWaypoints()
end

--- Engine state name: Idle / Settling / Planning / Rehearsing / Aligning /
--- Executing / Complete / Failed.
function M.state()
    local state = API:getState()
    if state == nil then
        return "Idle"
    end
    return state:getClass():getSimpleName()
end

--- Failure reason when the engine state is Failed, otherwise nil.
function M.failure_reason()
    local state = API:getState()
    if state == nil then
        return nil
    end
    local okReason, reason = pcall(function()
        return state:getReason()
    end)
    if okReason and reason ~= nil then
        return tostring(reason)
    end
    return nil
end

--- Status line of a running block find / entity follow, "" when none.
function M.find_status()
    return API:getFindStatus()
end

--- {x, y, z} of the player's feet, or nil when not in a world.
function M.pos()
    local p = player()
    if p ~= nil then
        return { x = p:getX(), y = p:getY(), z = p:getZ() }
    end
    local mod = modPlayer()
    if mod ~= nil then
        local pos = mod.getPos()
        return { x = pos.x, y = pos.y, z = pos.z }
    end
    return nil
end

--- BlockPos of the block the player stands in.
function M.block_pos()
    local p = M.pos()
    if p == nil then
        return nil
    end
    return blockpos(p.x, p.y, p.z)
end

--- The goal of the published path (or last queued waypoint while planning), or nil.
function M.target()
    return to_table(API:getCurrentTarget())
end

--- The player's current feet block, or nil when not in a world.
function M.start_point()
    return to_table(API:getCurrentPosition())
end

--- Queued destinations as an array of {x, y, z}.
function M.waypoints()
    local list = API:getWaypoints()
    local size = list:size()
    local out = {}
    for i = 0, size - 1 do
        out[i + 1] = to_table(list:get(i))
    end
    return out
end

--- Live walk telemetry of the new engine. Never nil (empty table fields when
--- nothing ran yet). `published` is a summary of the certified path, or nil.
function M.telemetry()
    local t = API:getTelemetry()
    if t == nil then
        return nil
    end

    local out = {
        max_deviation = t:getMaxDeviation(),
        adopted = t:getAdopted(),
        recoveries = t:getRecoveries(),
        rejected_improvements = t:getRejectedImprovements(),
        holds = t:getHolds(),
        repairs = t:getRepairs(),
        pushes = t:getPushes(),
        leg = t:getLeg(),
        queued_waypoints = t:getQueuedWaypoints(),
        session_restarts = t:getSessionRestarts(),
        cadence = t:getCadence(),
    }

    -- Executed positions trail, oldest first, as {x, y, z}.
    local okTrail, trail = pcall(function()
        local src = t:getTrail()
        local n = src:size()
        local acc = {}
        for i = 0, n - 1 do
            local v = src:get(i)
            acc[i + 1] = { x = v:x(), y = v:y(), z = v:z() }
        end
        return acc
    end)
    out.trail = okTrail and trail or {}

    -- Certified path summary (route + trajectory plan), when one is published.
    local okPub, pub = pcall(function()
        local p = t:getPublished()
        if p == nil then
            return nil
        end
        local goal = p:getFinalGoal()
        local summary = {
            attempts = p:getAttempts(),
            plan_ms = p:getPlanMillis(),
            partial = p:getPartial(),
            goal = { x = goal:getX(), y = goal:getY(), z = goal:getZ() },
            control_segments = p:getControlSegments(),
            excess_ratio = p:getExcessRatio(),
        }
        pcall(function()
            summary.frames = p:getPlan():getTape():getFrameCount()
        end)
        return summary
    end)
    out.published = okPub and pub or nil

    return out
end

--- Horizontal distance from the player to x, z.
function M.distance_to(x, y, z)
    local p = M.pos()
    if p == nil then
        return math.huge
    end
    return math.sqrt((p.x - x) ^ 2 + (p.z - z) ^ 2)
end

-- behaviour ------------------------------------------------------------

--- Allow/forbid sprinting; takes effect on the next start()/go().
function M.set_sprint(allowed)
    API:setSprintAllowed(allowed and true or false)
end

function M.is_sprint_allowed()
    return API:isSprintAllowed()
end

-- pathing config -------------------------------------------------------
-- Every setter snapshots at start()/go(); a running path keeps its config.

function M.set_save_food(enabled) API:setSaveFood(enabled and true or false) end
function M.is_save_food() return API:isSaveFood() end

function M.set_allow_climbing(enabled) API:setAllowClimbing(enabled and true or false) end
function M.is_allow_climbing() return API:isAllowClimbing() end

function M.set_allow_swimming(enabled) API:setAllowSwimming(enabled and true or false) end
function M.is_allow_swimming() return API:isAllowSwimming() end

function M.set_allow_diving(enabled) API:setAllowDiving(enabled and true or false) end
function M.is_allow_diving() return API:isAllowDiving() end

function M.set_dive_seconds(seconds) API:setDiveSeconds(seconds + 0.0) end
function M.get_dive_seconds() return API:getDiveSeconds() end

function M.set_unlimited_air(enabled) API:setUnlimitedAir(enabled and true or false) end
function M.is_unlimited_air() return API:isUnlimitedAir() end

function M.set_max_jump_span(blocks) API:setMaxJumpSpan(math.floor(blocks)) end
function M.get_max_jump_span() return API:getMaxJumpSpan() end

function M.set_allow_neo_jumps(enabled) API:setAllowNeoJumps(enabled and true or false) end
function M.is_allow_neo_jumps() return API:isAllowNeoJumps() end

function M.set_allow_slime_bounces(enabled) API:setAllowSlimeBounces(enabled and true or false) end
function M.is_allow_slime_bounces() return API:isAllowSlimeBounces() end

function M.set_max_bounce_drop(blocks) API:setMaxBounceDrop(math.floor(blocks)) end
function M.get_max_bounce_drop() return API:getMaxBounceDrop() end

function M.set_open_doors(enabled) API:setOpenDoors(enabled and true or false) end
function M.is_open_doors() return API:isOpenDoors() end

function M.set_close_doors(enabled) API:setCloseDoors(enabled and true or false) end
function M.is_close_doors() return API:isCloseDoors() end

function M.set_avoid_fire(enabled) API:setAvoidFire(enabled and true or false) end
function M.is_avoid_fire() return API:isAvoidFire() end

function M.set_avoid_cacti(enabled) API:setAvoidCacti(enabled and true or false) end
function M.is_avoid_cacti() return API:isAvoidCacti() end

function M.set_sneak_on_magma(enabled) API:setSneakOnMagma(enabled and true or false) end
function M.is_sneak_on_magma() return API:isSneakOnMagma() end

function M.set_avoid_lava_edges(enabled) API:setAvoidLavaEdges(enabled and true or false) end
function M.is_avoid_lava_edges() return API:isAvoidLavaEdges() end

function M.set_avoid_mobs(enabled) API:setAvoidMobs(enabled and true or false) end
function M.is_avoid_mobs() return API:isAvoidMobs() end

function M.set_ignore_fall_damage(enabled) API:setIgnoreFallDamage(enabled and true or false) end
function M.is_ignore_fall_damage() return API:isIgnoreFallDamage() end

function M.set_fall_damage_limit(limit) API:setFallDamageLimit(limit + 0.0) end
function M.get_fall_damage_limit() return API:getFallDamageLimit() end

function M.set_goal_radius(radius) API:setGoalRadius(radius + 0.0) end
function M.get_goal_radius() return API:getGoalRadius() end

function M.set_touch_arrival(enabled) API:setTouchArrival(enabled and true or false) end
function M.is_touch_arrival() return API:isTouchArrival() end

function M.set_touch_rest_radius(radius) API:setTouchRestRadius(radius + 0.0) end
function M.get_touch_rest_radius() return API:getTouchRestRadius() end

--- "STAND_STILL" or "WALK_THROUGH" (case/space insensitive).
function M.set_waypoint_arrival(mode)
    if mode == nil then return end
    API:setWaypointArrival(tostring(mode))
end
function M.get_waypoint_arrival()
    local mode = API:getWaypointArrival()
    if mode == nil then return nil end
    return mode:name()
end

function M.set_frontier_ticks_per_block(ticks) API:setFrontierTicksPerBlock(ticks + 0.0) end
function M.get_frontier_ticks_per_block() return API:getFrontierTicksPerBlock() end

function M.set_horizon_runway_frames(frames) API:setHorizonRunwayFrames(math.floor(frames)) end
function M.get_horizon_runway_frames() return API:getHorizonRunwayFrames() end

function M.set_horizon_commit_frames(frames) API:setHorizonCommitFrames(math.floor(frames)) end
function M.get_horizon_commit_frames() return API:getHorizonCommitFrames() end

function M.set_coarse_expansion_budget(nodes) API:setCoarseExpansionBudget(math.floor(nodes)) end
function M.get_coarse_expansion_budget() return API:getCoarseExpansionBudget() end

function M.set_window_expansion_budget(nodes) API:setWindowExpansionBudget(math.floor(nodes)) end
function M.get_window_expansion_budget() return API:getWindowExpansionBudget() end

function M.set_bootstrap_delay_millis(millis) API:setBootstrapDelayMillis(math.floor(millis)) end
function M.get_bootstrap_delay_millis() return API:getBootstrapDelayMillis() end

function M.set_planner_threads(threads) API:setPlannerThreads(math.floor(threads)) end
function M.get_planner_threads() return API:getPlannerThreads() end

--- Rollout threads the plan improver may use (1..64), independent of search.
function M.set_improver_threads(threads) API:setImproverThreads(math.floor(threads)) end
function M.get_improver_threads() return API:getImproverThreads() end

function M.set_use_baritone_cache(enabled) API:setUseBaritoneCache(enabled and true or false) end
function M.is_use_baritone_cache() return API:isUseBaritoneCache() end
function M.set_baritone_cache(enabled) API:setUseBaritoneCache(enabled and true or false) end

function M.set_search_distance(chunks) API:setSearchDistance(math.floor(chunks)) end
function M.get_search_distance() return API:getSearchDistance() end

function M.set_dump_failed_plans(enabled) API:setDumpFailedPlans(enabled and true or false) end
function M.is_dump_failed_plans() return API:isDumpFailedPlans() end

function M.set_dump_all_plans(enabled) API:setDumpAllPlans(enabled and true or false) end
function M.is_dump_all_plans() return API:isDumpAllPlans() end

function M.set_live_improver(enabled) API:setLiveImprover(enabled and true or false) end
function M.is_live_improver() return API:isLiveImprover() end

function M.set_max_frames(frames) API:setMaxFrames(math.floor(frames)) end
function M.get_max_frames() return API:getMaxFrames() end

function M.get_planning_settings()
    return {
        threads = API:getPlannerThreads(),
        improverThreads = API:getImproverThreads(),
        baritoneCache = API:isUseBaritoneCache(),
        searchDistance = API:getSearchDistance(),
        liveImprover = API:isLiveImprover(),
    }
end

-- rotation --------------------------------------------------------------

--- "Sync" or "Lock". Lock turns the real camera with the path; the silent
--- body pass is kept so movement physics stay vanilla-accurate.
function M.set_rotation_mode(mode)
    if mode == nil then return end
    API:setRotationMode(tostring(mode))
end
function M.rotation_mode() return API:getRotationModeName() end

--- Rotation profile: degrees per tick, degrees per tick squared, noise, mode.
--- Defaults to Human (40, 80, 2.5). Pass Instant values (180, 360, 0) to snap.
function M.set_rotation_profile(turn_speed, turn_acceleration, turn_noise, mode)
    API:setRotationProfile(turn_speed, turn_acceleration, turn_noise, mode)
end

function M.get_rotation_profile()
    return {
        turnSpeed = API:getTurnSpeed(),
        turnAcceleration = API:getTurnAcceleration(),
        turnNoise = API:getTurnNoise(),
        mode = API:getRotationMode(),
    }
end

function M.set_turn_speed(degrees_per_second) API:setTurnSpeed(degrees_per_second + 0.0) end
function M.get_turn_speed() return API:getTurnSpeed() end

function M.set_turn_acceleration(degrees_per_second_squared)
    API:setTurnAcceleration(degrees_per_second_squared + 0.0)
end
function M.get_turn_acceleration() return API:getTurnAcceleration() end

function M.set_turn_noise(degrees) API:setTurnNoise(degrees + 0.0) end
function M.get_turn_noise() return API:getTurnNoise() end

function M.set_rotation_keep_ticks(ticks) API:setRotationKeepTicks(math.floor(ticks)) end
function M.get_rotation_keep_ticks() return API:getRotationKeepTicks() end

function M.set_rotation_decay_ticks(ticks) API:setRotationDecayTicks(math.floor(ticks)) end
function M.get_rotation_decay_ticks() return API:getRotationDecayTicks() end

-- callbacks ------------------------------------------------------------

local function runnable(fn)
    return luajava.createProxy("java.lang.Runnable", { run = fn })
end

--- Called once when the whole queued path is completed.
function M.on_finish(fn)
    API:onFinish(runnable(fn))
end

--- Called once when the path fails (no path, stuck, timeout).
function M.on_fail(fn)
    API:onFail(runnable(fn))
end

--- Runs fn on every client tick; returns an unregister function.
function M.on_tick(fn)
    local register = registerClientTick
    local unregister = unregisterClientTick
    if register == nil then
        error("pathfinder.lua: registerClientTick is not available")
    end
    register(fn)
    return function()
        if unregister ~= nil then
            unregister(fn)
        end
    end
end

--- Runs fn when the script is unloaded; returns an unregister function.
function M.on_unload(fn)
    local register = registerUnloadCallback
    local unregister = unregisterUnloadCallback
    if register == nil then
        return function() end
    end
    register(fn)
    return function()
        if unregister ~= nil then
            unregister(fn)
        end
    end
end

return M