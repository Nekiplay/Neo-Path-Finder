--[[
    neopath_walk.lua - test script for the NeoPathfinder Lua bridge.

    Walks to -300 -61 -83 and reports progress in chat.
    Load with:  /lua load neopath_walk
    Requires:   scripts/lib/pathfinder.lua
]]

local pf = require("pathfinder")

local TARGET = { x = -300, y = -61, z = -83 }

local function log(text)
    pf.log("[neopath] " .. text)
end

local ticks = 0
local unregister = nil

local function finish()
    if unregister ~= nil then
        unregister()
        unregister = nil
    end
end

local function plan_summary()
    local telemetry = pf.telemetry()
    if telemetry == nil or telemetry.published == nil then
        return "-"
    end
    local p = telemetry.published
    return string.format("%s frames, %d ms, %d adopted",
        tostring(p.frames or "?"), p.plan_ms or 0, telemetry.adopted or 0)
end

pf.on_finish(function()
    log("reached the goal (" .. plan_summary() .. ")")
    finish()
end)

pf.on_fail(function()
    local reason = pf.failure_reason() or "unknown"
    log("path failed: " .. tostring(reason))
    finish()
end)

log(string.format("walking to %d %d %d", TARGET.x, TARGET.y, TARGET.z))
pf.go(TARGET.x, TARGET.y, TARGET.z)

unregister = pf.on_tick(function()
    ticks = ticks + 1
    if ticks % 20 == 0 and pf.is_running() then
        local telemetry = pf.telemetry()
        local deviation = telemetry ~= nil and telemetry.max_deviation or 0.0
        log(string.format(
            "%.1f blocks left, state %s, plan: %s, max deviation %.3f",
            pf.distance_to(TARGET.x, TARGET.y, TARGET.z),
            pf.state(),
            plan_summary(),
            deviation))
    end
end)

-- Stop polling if the script is unloaded while walking.
pf.on_unload(finish)

return { target = TARGET }