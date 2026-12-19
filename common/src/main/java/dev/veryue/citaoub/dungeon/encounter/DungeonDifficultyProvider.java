package dev.veryue.citaoub.dungeon.encounter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;

public interface DungeonDifficultyProvider {
    ResourceKey<Registry<MapCodec<? extends DungeonDifficultyProvider>>> REGISTRY =
            ResourceKey.createRegistryKey(CastleTypes.id("difficulty_provider"));
    Codec<DungeonDifficultyProvider> CODEC = Codec.lazyInitialized(() ->
            registry().byNameCodec().dispatch("type", DungeonDifficultyProvider::codec, codec -> codec));

    private static Registry<MapCodec<? extends DungeonDifficultyProvider>> registry() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).lookupOrThrow(REGISTRY);
    }

    MapCodec<? extends DungeonDifficultyProvider> codec();

    Optional<Identifier> resolve(ServerLevel level); // todo; probably a good candidate for a context
}
