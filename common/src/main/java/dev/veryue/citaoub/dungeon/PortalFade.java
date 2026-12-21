package dev.veryue.citaoub.dungeon;

import dev.veryue.citaoub.worldgen.CastleTypes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record PortalFade(int token, boolean darken) implements CustomPacketPayload {
    public static final int TICKS = 8;
    public static final Type<PortalFade> TYPE = new Type<>(CastleTypes.id("portal_fade"));
    public static final StreamCodec<ByteBuf, PortalFade> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PortalFade::token,
            ByteBufCodecs.BOOL, PortalFade::darken,
            PortalFade::new);

    @Override
    public Type<PortalFade> type() {
        return TYPE;
    }

    public static void send(ServerPlayer player, int token, boolean darken) {
        player.connection.send(new ClientboundCustomPayloadPacket(new PortalFade(token, darken)));
    }
}
