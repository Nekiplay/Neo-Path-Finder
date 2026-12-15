package com.nekiplay.neopathfinder;

import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

/**
 * Static utility class for NeoPathfinder (pathfinder-only build).
 * Entry point is NeoPathfinderClient.
 */
public final class NeoPathfinder {

    public static final String MOD_ID = "neopathfinder";
    public static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private NeoPathfinder() {
    }

    public static Minecraft mc() {
        return Minecraft.getInstance();
    }
}