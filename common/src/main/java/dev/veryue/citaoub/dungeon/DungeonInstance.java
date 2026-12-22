package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

public record DungeonInstance(UUID id, long generatedAt) {
    private static final Codec<DungeonInstance> TIMED = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(DungeonInstance::id),
            Codec.LONG.fieldOf("generated_at").forGetter(DungeonInstance::generatedAt)
    ).apply(i, DungeonInstance::new));
    public static final Codec<DungeonInstance> CODEC = Codec.withAlternative(TIMED, UUIDUtil.STRING_CODEC,
            id -> new DungeonInstance(id, -1));

    public boolean due(long now, long interval) {
        return interval > 0 && generatedAt >= 0 && now >= generatedAt && now - generatedAt >= interval;
    }
}
