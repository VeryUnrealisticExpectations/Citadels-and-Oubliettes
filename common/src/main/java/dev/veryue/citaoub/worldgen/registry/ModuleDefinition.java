package dev.veryue.citaoub.worldgen.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.veryue.citaoub.worldgen.CastleTypes;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public sealed interface ModuleDefinition permits CastleModule, DungeonModule {
    ResourceKey<Registry<ModuleDefinition>> REGISTRY = ResourceKey.createRegistryKey(CastleTypes.id("structure_modules"));
    Codec<ModuleDefinition> CODEC = Codec.STRING.partialDispatch("type",
            module -> DataResult.success(module.type()), type -> switch (type) {
                case "castle" -> DataResult.success(CastleModule.CODEC);
                case "dungeon" -> DataResult.success(DungeonModule.CODEC);
                default -> DataResult.error(() -> "Unknown structure module type " + type);
            });

    String type();

    Identifier template();
}
