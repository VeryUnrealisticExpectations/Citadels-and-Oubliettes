package dev.veryue.citaoub.dungeon;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.veryue.citaoub.worldgen.CastleTypes;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.level.Level;

public record DungeonDebug(ResourceKey<Level> dimension, DungeonDebugMode mode,
                           List<DungeonShell> rooms) implements CustomPacketPayload {
    public static final Type<DungeonDebug> TYPE = new Type<>(CastleTypes.id("dungeon_debug"));
    public static final StreamCodec<ByteBuf, DungeonDebug> CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), DungeonDebug::dimension,
            ByteBufCodecs.idMapper(ByIdMap.continuous(DungeonDebugMode::ordinal, DungeonDebugMode.values(),
                    ByIdMap.OutOfBoundsStrategy.ZERO), DungeonDebugMode::ordinal), DungeonDebug::mode,
            DungeonShell.STREAM_CODEC.apply(ByteBufCodecs.list()), DungeonDebug::rooms,
            DungeonDebug::new);

    public boolean contains(BlockPos pos) {
        for (var room : rooms) if (room.contains(pos)) return true;
        return false;
    }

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
            packet = new DungeonDebug(key, mode, List.of());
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
