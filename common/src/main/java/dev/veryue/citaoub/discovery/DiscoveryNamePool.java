package dev.veryue.citaoub.discovery;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;

public record DiscoveryNamePool(List<String> prefix, List<String> suffix) {
    public static final ResourceKey<Registry<DiscoveryNamePool>> REGISTRY =
            ResourceKey.createRegistryKey(CastleTypes.id("discovery_names"));
    private static final Codec<List<String>> TOKENS = Codec.STRING.comapFlatMap(DiscoveryNamePool::token,
            value -> value).listOf(1, Integer.MAX_VALUE);
    public static final Codec<DiscoveryNamePool> CODEC = RecordCodecBuilder.create(i -> i.group(
            TOKENS.fieldOf("prefix").forGetter(DiscoveryNamePool::prefix),
            TOKENS.fieldOf("suffix").forGetter(DiscoveryNamePool::suffix)
    ).apply(i, DiscoveryNamePool::new));

    private static DataResult<String> token(String value) {
        String text = value.strip();
        if (text.length() > 128 || text.codePoints().noneMatch(c -> !Character.isSpaceChar(c)
                && Character.getType(c) != Character.FORMAT) || value.codePoints().anyMatch(c ->
                Character.isISOControl(c) || c == '§' || c == 0x2028 || c == 0x2029
                        || c >= 0x202a && c <= 0x202e || c >= 0x2066 && c <= 0x2069)) {
            return DataResult.error(() -> "Expected 1-128 plain characters on one line");
        }
        return DataResult.success(text);
    }

    public static String generate(Structure.GenerationContext context, Structure structure) {
        var access = context.registryAccess();
        var id = access.lookupOrThrow(Registries.STRUCTURE).getKey(structure);
        if (id == null) return "Unknown";
        return generate(access, id, context.seed(), context.chunkPos());
    }

    public static String generate(RegistryAccess access, Identifier id, long seed, ChunkPos start) {
        var pool = access.lookupOrThrow(REGISTRY).getValue(id);
        return pool == null ? fallback(id) : pool.select(id, seed, start);
    }

    public String select(Identifier id, long seed, ChunkPos start) {
        var random = new SplittableRandom(seed ^ 0x446973636f766572L ^ (id.hashCode() * 0xd6e8feb86659fd93L)
                ^ (start.x() * 0x9e3779b97f4a7c15L) ^ (start.z() * 0x94d049bb133111ebL));
        return prefix.get(random.nextInt(prefix.size())) + " " + suffix.get(random.nextInt(suffix.size()));
    }

    public static String fallback(Identifier id) {
        var name = new StringBuilder();
        for (char c : id.getPath().toCharArray()) {
            if (c == '_' || c == '-' || c == '/' || c == '.') {
                if (!name.isEmpty() && name.charAt(name.length() - 1) != ' ') name.append(' ');
            } else {
                name.append(name.isEmpty() || name.charAt(name.length() - 1) == ' ' ? Character.toUpperCase(c) : c);
            }
            if (name.length() >= 128) break;
        }
        return name.isEmpty() ? "Unknown" : name.toString().stripTrailing();
    }
}
