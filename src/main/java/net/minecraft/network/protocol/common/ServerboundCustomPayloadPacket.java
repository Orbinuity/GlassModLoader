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

public record ServerboundCustomPayloadPacket(CustomPacketPayload payload) implements Packet<ServerCommonPacketListener> {
    private static final int MAX_PAYLOAD_SIZE = 32767;
    public static final StreamCodec<FriendlyByteBuf, ServerboundCustomPayloadPacket> STREAM_CODEC;

    public PacketType<ServerboundCustomPayloadPacket> type() {
        return CommonPacketTypes.SERVERBOUND_CUSTOM_PAYLOAD;
    }

    public void handle(final ServerCommonPacketListener listener) {
        listener.handleCustomPayload(this);
    }

    @SuppressWarnings("unchecked")
    private static <T extends CustomPacketPayload> StreamCodec<FriendlyByteBuf, CustomPacketPayload> wrapGameplayCodec(
            final CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, T> typeAndCodec
    ) {
        StreamCodec<RegistryFriendlyByteBuf, T> codec = typeAndCodec.codec();
        return new StreamCodec<>() {
            @Override
            public CustomPacketPayload decode(final FriendlyByteBuf buf) {
                if (buf instanceof RegistryFriendlyByteBuf registryBuf) {
                    return codec.decode(registryBuf);
                }
                throw new IllegalStateException("Cannot decode gameplay C2S payload '" + typeAndCodec.type().id() + "' outside gameplay protocol");
            }

            @Override
            public void encode(final FriendlyByteBuf buf, final CustomPacketPayload value) {
                if (buf instanceof RegistryFriendlyByteBuf registryBuf) {
                    codec.encode(registryBuf, (T) value);
                    return;
                }
                throw new IllegalStateException("Cannot encode gameplay C2S payload '" + typeAndCodec.type().id() + "' outside gameplay protocol");
            }
        };
    }

    static {
        STREAM_CODEC = CustomPacketPayload.<FriendlyByteBuf>codec(
                (id) -> {
                    CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?> custom = GlassNetworking.getC2SCodec(id);
                    if (custom != null) {
                        return wrapGameplayCodec(custom);
                    }
                    return DiscardedPayload.codec(id, MAX_PAYLOAD_SIZE);
                },
                List.of(new CustomPacketPayload.TypeAndCodec<>(BrandPayload.TYPE, BrandPayload.STREAM_CODEC))
        ).map(ServerboundCustomPayloadPacket::new, ServerboundCustomPayloadPacket::payload);
    }
}