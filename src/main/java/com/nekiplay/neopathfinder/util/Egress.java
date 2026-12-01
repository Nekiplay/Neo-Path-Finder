package com.nekiplay.neopathfinder.util;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Counts outbound packets so the tick watchdog can report what the server actually
 * receives per second. Vanilla sends one move packet per tick, so a move rate above
 * the tick rate is the only way the client can look like a timer to an anticheat.
 */
public final class Egress {

    private static final AtomicLong total = new AtomicLong();
    private static final AtomicLong moves = new AtomicLong();
    private static final AtomicLong rotations = new AtomicLong();
    private static final AtomicLong tickEnds = new AtomicLong();
    private static final Map<String, AtomicLong> types = new ConcurrentHashMap<>();

    private Egress() {
    }

    public static void count(Packet<?> packet) {
        total.incrementAndGet();
        types.computeIfAbsent(packet.getClass().getSimpleName(), key -> new AtomicLong()).incrementAndGet();
        if (packet instanceof ServerboundClientTickEndPacket) tickEnds.incrementAndGet();
        if (packet instanceof ServerboundMovePlayerPacket move) {
            moves.incrementAndGet();
            if (move.hasRotation()) rotations.incrementAndGet();
        }
    }

    public static long total() {
        return total.get();
    }

    public static long moves() {
        return moves.get();
    }

    public static long rotations() {
        return rotations.get();
    }

    public static long tickEnds() {
        return tickEnds.get();
    }

    /** Returns the busiest packet types since the previous sample and resets the histogram. */
    public static List<String> drainTypes() {
        List<Map.Entry<String, AtomicLong>> entries = new ArrayList<>(types.entrySet());
        types.clear();
        entries.sort(Comparator.comparingLong(entry -> -entry.getValue().get()));
        List<String> result = new ArrayList<>();
        for (int index = 0; index < Math.min(6, entries.size()); index++) {
            Map.Entry<String, AtomicLong> entry = entries.get(index);
            result.add(entry.getKey() + "=" + entry.getValue().get());
        }
        return result;
    }
}
