package dev.veryue.vuequests.gametest.mixin;

import dev.veryue.vuequests.gametest.InventoryTestCounters;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.Connection;
import io.netty.channel.ChannelFutureListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public class ProgressPacketCounterMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"))
    private void countProgressPacket(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo callback) {
        InventoryTestCounters.packet(packet);
    }
}
