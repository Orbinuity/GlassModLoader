package net.minecraft.network.protocol.common;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import nl.orbinuity.glass.network.GlassNetworking;

public record ClientboundCustomPayloadPacket(CustomPacketPayload payload) implements Packet<ClientCommonPacketListener> {
    private static final int MAX_PAYLOAD_SIZE = 1048576;
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundCustomPayloadPacket> GAMEPLAY_STREAM_CODEC;
    public static final StreamCodec<FriendlyByteBuf, ClientboundCustomPayloadPacket> CONFIG_STREAM_CODEC;

    public PacketType<ClientboundCustomPayloadPacket> type() {
        return CommonPacketTypes.CLIENTBOUND_CUSTOM_PAYLOAD;
    }

    public void handle(final ClientCommonPacketListener listener) {
        listener.handleCustomPayload(this);
    }

    static {
        GAMEPLAY_STREAM_CODEC = CustomPacketPayload.<RegistryFriendlyByteBuf>codec(
                (id) -> {
                    CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?> custom = GlassNetworking.getS2CCodec(id);
                    if (custom != null) {
                        return custom.codec();
                    }
                    return DiscardedPayload.codec(id, MAX_PAYLOAD_SIZE);
                },
                List.of(new CustomPacketPayload.TypeAndCodec<>(BrandPayload.TYPE, BrandPayload.STREAM_CODEC))
        ).map(ClientboundCustomPayloadPacket::new, ClientboundCustomPayloadPacket::payload);
        CONFIG_STREAM_CODEC = CustomPacketPayload.<FriendlyByteBuf>codec(
                (id) -> DiscardedPayload.codec(id, MAX_PAYLOAD_SIZE),
                List.of(new CustomPacketPayload.TypeAndCodec<>(BrandPayload.TYPE, BrandPayload.STREAM_CODEC))
        ).map(ClientboundCustomPayloadPacket::new, ClientboundCustomPayloadPacket::payload);
    }
}