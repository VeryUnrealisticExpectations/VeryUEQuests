package dev.veryue.vuequests.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import static dev.veryue.vuequests.VeryUEConstants.MOD_ID;

public record QuestAvailabilityPayload(boolean available) implements CustomPacketPayload {
    public static final Type<QuestAvailabilityPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MOD_ID, "quest_availability"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestAvailabilityPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, QuestAvailabilityPayload::available, QuestAvailabilityPayload::new);

    @Override
    public Type<QuestAvailabilityPayload> type() {
        return TYPE;
    }
}
