package dev.veryue.vuequests.gametest;

import io.netty.buffer.Unpooled;
import dev.veryue.vuequests.network.QuestProgressSyncPayload;
import dev.veryue.vuequests.network.QuestSyncPayload;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import java.util.UUID;

public class InventoryTestCounters {
    private static volatile boolean enabled;
    private static Thread owner;
    public static long slots;
    public static long matches;
    public static long nbtChecks;
    public static long customDataExtractions;
    public static long packets;
    public static long packetBytes;
    public static long fullSyncPackets;
    public static long fullSyncBytes;
    public static RegistryAccess registries;
    public static UUID selectedObjective;
    public static Inventory selectedInventory;

    public static void start() {
        owner = Thread.currentThread();
        enabled = true;
        InventoryProfiler.activate();
    }

    public static void stop() {
        enabled = false;
        owner = null;
        InventoryProfiler.releaseIfIdle();
    }

    public static boolean active() {
        return enabled && owner == Thread.currentThread();
    }

    public static void reset() {
        slots = 0;
        matches = 0;
        nbtChecks = 0;
        customDataExtractions = 0;
        packets = 0;
        packetBytes = 0;
        fullSyncPackets = 0;
        fullSyncBytes = 0;
    }

    public static void packet(Packet<?> packet) {
        if (active() && packet instanceof ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof QuestSyncPayload full) {
            fullSyncPackets++;
            if (registries != null) {
                RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
                try {
                    QuestSyncPayload.STREAM_CODEC.encode(buffer, full);
                    fullSyncBytes += buffer.readableBytes();
                } finally {
                    buffer.release();
                }
            }
        }
        if (active() && packet instanceof ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof QuestProgressSyncPayload progress) {
            packets++;
            if (registries != null) {
                RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
                try {
                    QuestProgressSyncPayload.STREAM_CODEC.encode(buffer, progress);
                    packetBytes += buffer.readableBytes();
                } finally {
                    buffer.release();
                }
            }
        }
    }
}
