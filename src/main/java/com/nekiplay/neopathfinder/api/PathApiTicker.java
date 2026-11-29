package com.nekiplay.neopathfinder.api;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/**
 * Client-tick poller that fires {@link PathAPI#onFinish(Runnable)} /
 * {@link PathAPI#onFail(Runnable)} when a submitted walk reaches a terminal state.
 * Self-registered from {@link PathAPI}'s static initializer; no client bootstrap edit needed.
 */
final class PathApiTicker implements ClientTickEvents.EndTick {

    private static boolean registered;

    private PathApiTicker() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(new PathApiTicker());
    }

    @Override
    public void onEndTick(Minecraft client) {
        PathAPI.pollCompletion();
    }
}