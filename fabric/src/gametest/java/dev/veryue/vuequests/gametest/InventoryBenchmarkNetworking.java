package dev.veryue.vuequests.gametest;

import dev.veryue.vuequests.network.QuestProgressSyncPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.networking.RegistrationPayload;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public class InventoryBenchmarkNetworking {
    static void advertiseProgress(ServerPlayer player) {
        player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new RegistrationPayload(
                RegistrationPayload.REGISTER, List.of(QuestProgressSyncPayload.TYPE.id()))));
        QuestTestAssertions.check(ServerPlayNetworking.canSend(player, QuestProgressSyncPayload.TYPE));
    }

    static void drain(EmbeddedChannel channel) {
        Object packet;
        while ((packet = channel.readOutbound()) != null) {
            ReferenceCountUtil.release(packet);
        }
    }
}
