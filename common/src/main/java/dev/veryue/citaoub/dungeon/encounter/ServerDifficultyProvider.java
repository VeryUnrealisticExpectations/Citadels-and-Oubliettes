package dev.veryue.citaoub.dungeon.encounter;

import com.mojang.serialization.MapCodec;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

public class ServerDifficultyProvider implements DungeonDifficultyProvider {
    public static final ServerDifficultyProvider INSTANCE = new ServerDifficultyProvider();
    public static final Identifier ID = CastleTypes.id("server");
    public static final MapCodec<ServerDifficultyProvider> CODEC = MapCodec.unit(INSTANCE);
    public static final Identifier EASY = Identifier.withDefaultNamespace("easy");
    public static final Identifier NORMAL = Identifier.withDefaultNamespace("normal");
    public static final Identifier HARD = Identifier.withDefaultNamespace("hard");

    private ServerDifficultyProvider() {}

    @Override
    public MapCodec<ServerDifficultyProvider> codec() {
        return CODEC;
    }

    @Override
    public Optional<Identifier> resolve(ServerLevel level) {
        return switch (level.getDifficulty()) {
            case PEACEFUL -> Optional.empty();
            case EASY -> Optional.of(EASY);
            case NORMAL -> Optional.of(NORMAL);
            case HARD -> Optional.of(HARD);
        };
    }
}
