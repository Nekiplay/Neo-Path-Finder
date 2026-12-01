package com.nekiplay.neopathfinder;

import com.lambda.event.EventFlow;
import com.lambda.event.events.ConnectionEvent;
import com.lambda.event.events.TickEvent;
import com.lambda.event.events.WorldEvent;
import com.nekiplay.neopathfinder.command.PathCommand;
import com.nekiplay.neopathfinder.event.MotionUpdateEvent;
import com.nekiplay.neopathfinder.handler.RotationHandler;
import com.nekiplay.neopathfinder.util.Logger;
import com.nekiplay.neopathfinder.util.RenderUtil;
import com.nekiplay.neopathfinder.util.TickWatch;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;

/**
 * Pathfinder-only client entry point.
 */
public class NeoPathfinderClient implements ClientModInitializer {

    public static final String MOD_ID = NeoPathfinder.MOD_ID;
    public static NeoPathfinderClient instance;

    public static Minecraft mc() {
        return Minecraft.getInstance();
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        Logger.sendLog("Initializing NeoPathfinder (pathfinder-only)...");

        // Rotation handler receives server-side rotation packets.
        MotionUpdateEvent.register(RotationHandler.getInstance()::onMotionUpdate);

        // Tick pathfinding + path executor.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null) {
                return;
            }
            RotationHandler.getInstance().onTick();
        });

        // Tick health probe: the anticheat counts ticks per second, so a stall is what
        // makes it see a burst afterwards. Logs the worst tick of every 100.
        ClientTickEvents.START_CLIENT_TICK.register(client -> TickWatch.begin());
        ClientTickEvents.END_CLIENT_TICK.register(client -> TickWatch.end());

        // Ported engine event bus: tick / chunk / disconnect hooks.
        ClientTickEvents.START_CLIENT_TICK.register(client -> EventFlow.INSTANCE.post(TickEvent.Pre.INSTANCE));
        ClientTickEvents.END_CLIENT_TICK.register(client -> EventFlow.INSTANCE.post(TickEvent.Post.INSTANCE));
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> EventFlow.INSTANCE.post(new WorldEvent.ChunkEvent.Load(chunk)));
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> EventFlow.INSTANCE.post(new WorldEvent.ChunkEvent.Unload(chunk)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> EventFlow.INSTANCE.post(new ConnectionEvent.Disconnect(null)));
        // World render: path visualization + smooth rotation playback.
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return;
            }
            long submitStart = System.nanoTime();
            RenderUtil.beginWorldRender(context);
            RotationHandler.getInstance().onWorldRender(context);
            com.nekiplay.neopathfinder.pathing.render.PathingRenderer.renderInWorld(context);
            RenderUtil.endWorldRender();
            TickWatch.submit(System.nanoTime() - submitStart);
        });

        // Commands.
        ClientCommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess) -> PathCommand.register(dispatcher));

        Logger.sendLog("NeoPathfinder initialized!");
    }
}