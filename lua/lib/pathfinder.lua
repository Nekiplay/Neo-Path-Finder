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

--- Rotation profile: degrees per tick, degrees per tick squared, noise, mode ("Sync" or "Lock").
--- Defaults to the Human preset (40, 80, 2.5). Pass Instant values (180, 360, 0) for the old snapping behaviour.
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

--- Path search: rollout threads (1..64), Baritone .bcr cache, search distance in chunks,
--- and whether a published plan keeps being improved while it executes.
function M.set_planner_threads(threads)
    API:setPlannerThreads(threads)
end

--- Rollout threads the plan improver may use (1..64). Independent of the search threads.
function M.set_improver_threads(threads)
    API:setImproverThreads(threads)
end

function M.set_baritone_cache(allowed)
    API:setBaritoneCacheAllowed(allowed)
end

function M.set_search_distance(chunks)
    API:setSearchDistance(chunks)
end

function M.set_live_improver(enabled)
    API:setLiveImprover(enabled)
end

function M.get_planning_settings()
    return {
        threads = API:getPlannerThreads(),
        improverThreads = API:getImproverThreads(),
        baritoneCache = API:isBaritoneCacheAllowed(),
        searchDistance = API:getSearchDistance(),
        liveImprover = API:isLiveImprover(),
    }
end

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