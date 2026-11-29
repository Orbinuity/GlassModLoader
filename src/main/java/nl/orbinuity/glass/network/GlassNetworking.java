package nl.orbinuity.glass.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import nl.orbinuity.glass.Glass;
import nl.orbinuity.glass.GlassEnvironment;
import org.jspecify.annotations.Nullable;

public final class GlassNetworking {
    private static final Map<Identifier, CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?>> C2S_CODECS = new ConcurrentHashMap<>();
    private static final Map<Identifier, CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?>> S2C_CODECS = new ConcurrentHashMap<>();
    private static final Map<Identifier, BiConsumer<CustomPacketPayload, ServerContext>> C2S_HANDLERS = new ConcurrentHashMap<>();
    private static final Map<Identifier, Consumer<CustomPacketPayload>> S2C_HANDLERS = new ConcurrentHashMap<>();

    private GlassNetworking() {}

    public record ServerContext(MinecraftServer server, ServerPlayer player) {}

    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> void registerC2S(
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            BiConsumer<T, ServerContext> handler
    ) {
        C2S_CODECS.put(type.id(), new CustomPacketPayload.TypeAndCodec<>(type, adaptCodec(codec)));
        C2S_HANDLERS.put(type.id(), (payload, ctx) -> handler.accept((T) payload, ctx));
    }

    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> void registerS2C(
            CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
            Consumer<T> handler
    ) {
        S2C_CODECS.put(type.id(), new CustomPacketPayload.TypeAndCodec<>(type, adaptCodec(codec)));
        S2C_HANDLERS.put(type.id(), payload -> handler.accept((T) payload));
    }

    private static <T extends CustomPacketPayload> StreamCodec<RegistryFriendlyByteBuf, T> adaptCodec(
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec
    ) {
        return new StreamCodec<>() {
            @Override
            public T decode(RegistryFriendlyByteBuf buf) {
                return codec.decode(buf);
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, T value) {
                codec.encode(buf, value);
            }
        };
    }

    public static void sendToServer(CustomPacketPayload payload) {
        if (GlassEnvironment.isClient()) {
            ClientSender.send(payload);
        }
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        player.connection.send(new ClientboundCustomPayloadPacket(payload));
    }

    public static void sendToAll(MinecraftServer server, CustomPacketPayload payload) {
        ClientboundCustomPayloadPacket packet = new ClientboundCustomPayloadPacket(payload);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(packet);
        }
    }

    public static void sendToDimension(ServerLevel level, CustomPacketPayload payload) {
        ClientboundCustomPayloadPacket packet = new ClientboundCustomPayloadPacket(payload);
        for (ServerPlayer player : level.players()) {
            player.connection.send(packet);
        }
    }

    public static boolean handleClientPayload(CustomPacketPayload payload) {
        Consumer<CustomPacketPayload> handler = S2C_HANDLERS.get(payload.type().id());
        if (handler == null) {
            return false;
        }
        try {
            handler.accept(payload);
        } catch (Throwable t) {
            Glass.LOGGER.error("Error handling S2C payload {}", payload.type().id(), t);
        }
        return true;
    }

    public static boolean handleServerPayload(CustomPacketPayload payload, ServerPlayer player) {
        BiConsumer<CustomPacketPayload, ServerContext> handler = C2S_HANDLERS.get(payload.type().id());
        if (handler == null) {
            return false;
        }
        try {
            handler.accept(payload, new ServerContext(player.level().getServer(), player));
        } catch (Throwable t) {
            Glass.LOGGER.error("Error handling C2S payload {}", payload.type().id(), t);
        }
        return true;
    }

    public static List<CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?>> getC2SCodecs() {
        return new ArrayList<>(C2S_CODECS.values());
    }

    public static List<CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, ?>> getS2CCodecs() {
        return new ArrayList<>(S2C_CODECS.values());
    }

    public static CustomPacketPayload.@Nullable TypeAndCodec<RegistryFriendlyByteBuf, ?> getC2SCodec(Identifier id) {
        return C2S_CODECS.get(id);
    }

    public static CustomPacketPayload.@Nullable TypeAndCodec<RegistryFriendlyByteBuf, ?> getS2CCodec(Identifier id) {
        return S2C_CODECS.get(id);
    }

    public static void clearHandlers() {
        C2S_HANDLERS.clear();
        S2C_HANDLERS.clear();
    }

    private static final class ClientSender {
        private static void send(CustomPacketPayload payload) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc != null && mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(payload));
            }
        }
    }
}