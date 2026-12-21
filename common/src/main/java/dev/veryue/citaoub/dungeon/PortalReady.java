package dev.veryue.citaoub.dungeon;

import dev.veryue.citaoub.worldgen.CastleTypes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record PortalReady(int token) implements CustomPacketPayload {
    public static final Type<PortalReady> TYPE = new Type<>(CastleTypes.id("portal_ready"));
    public static final StreamCodec<ByteBuf, PortalReady> CODEC = ByteBufCodecs.VAR_INT.map(PortalReady::new, PortalReady::token);

    @Override
    public Type<PortalReady> type() {
        return TYPE;
    }

    public void handle(ServerPlayer player) {
        DungeonManager.get(player.level().getServer()).portalReady(player, token);
    }
}
