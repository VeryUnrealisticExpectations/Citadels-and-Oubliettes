package dev.veryue.citaoub.dungeon;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.veryue.citaoub.worldgen.CastleTypes;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public record DungeonDebug(ResourceKey<Level> dimension, DungeonDebugMode mode,
                           Optional<BoundingBox> bounds, long[] cells) implements CustomPacketPayload {
    public static final Type<DungeonDebug> TYPE = new Type<>(CastleTypes.id("dungeon_debug"));
    public static final StreamCodec<ByteBuf, DungeonDebug> CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), DungeonDebug::dimension,
            ByteBufCodecs.idMapper(ByIdMap.continuous(DungeonDebugMode::ordinal, DungeonDebugMode.values(),
                    ByIdMap.OutOfBoundsStrategy.ZERO), DungeonDebugMode::ordinal), DungeonDebug::mode,
            ByteBufCodecs.optional(BoundingBox.STREAM_CODEC), DungeonDebug::bounds,
            ByteBufCodecs.LONG_ARRAY, DungeonDebug::cells,
            DungeonDebug::new);

    @Override
    public Type<DungeonDebug> type() {
        return TYPE;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        var debug = Commands.literal("debug").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        for (var mode : DungeonDebugMode.values()) {
            debug.then(Commands.literal(mode.command()).executes(context -> send(context.getSource(), mode)));
        }
        return debug;
    }

    private static int send(CommandSourceStack source, DungeonDebugMode mode) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var key = player.level().dimension();
        DungeonDebug packet;
        if (mode == DungeonDebugMode.OFF) {
            packet = new DungeonDebug(key, mode, Optional.empty(), new long[0]);
        } else if (player.level() instanceof DungeonLevel dungeon && dungeon.ready()) {
            packet = dungeon.debugSnapshot(mode);
        } else {
            source.sendFailure(Component.literal("Enter a dungeon to display its boundary."));
            return 0;
        }
        player.connection.send(new ClientboundCustomPayloadPacket(packet));
        source.sendSuccess(() -> Component.literal("Dungeon overlay " + mode.command()), false);
        return 1;
    }
}
