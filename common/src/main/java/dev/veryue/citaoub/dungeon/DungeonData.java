package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

public class DungeonData extends SavedData {
    private static final Codec<DungeonData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, DungeonInstance.CODEC).fieldOf("locations").forGetter(d -> d.tombs),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, DungeonReturn.CODEC).fieldOf("returns").forGetter(d -> d.returns)
    ).apply(i, DungeonData::new));
    public static final SavedDataType<DungeonData> TYPE = new SavedDataType<>(
            CastleTypes.id("dungeons"), DungeonData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<String, DungeonInstance> tombs;
    private final Map<UUID, DungeonReturn> returns;

    public DungeonData() {
        this(Map.of(), Map.of());
    }

    private DungeonData(Map<String, DungeonInstance> tombs, Map<UUID, DungeonReturn> returns) {
        this.tombs = new HashMap<>(tombs);
        this.returns = new HashMap<>(returns);
    }

    public void migrate(long now) {
        for (var entry : tombs.entrySet()) {
            var instance = entry.getValue();
            if (instance.generatedAt() >= 0) continue;
            entry.setValue(new DungeonInstance(instance.id(), now));
            setDirty();
        }
    }

    public @Nullable UUID dungeon(String tomb) {
        var instance = tombs.get(tomb);
        return instance == null ? null : instance.id();
    }

    public @Nullable DungeonInstance instance(String tomb) {
        return tombs.get(tomb);
    }

    public void register(String tomb, UUID id) {
        register(tomb, new DungeonInstance(id, -1));
    }

    public void register(String tomb, DungeonInstance dungeon) {
        tombs.put(tomb, dungeon);
        setDirty();
    }

    public @Nullable DungeonReturn entrance(UUID player) {
        return returns.get(player);
    }

    public void remember(UUID player, DungeonReturn entrance) {
        returns.put(player, entrance);
        setDirty();
    }

    public void forget(UUID player) {
        if (returns.remove(player) != null) setDirty();
    }
}
