package dev.veryue.vuequests;

import net.minecraft.server.level.ServerPlayer;

public class QuestBenchmarkAccess {
    public static void syncProgress(ServerPlayer player) {
        VeryUEMod.INSTANCE.syncProgress(player);
    }
}
