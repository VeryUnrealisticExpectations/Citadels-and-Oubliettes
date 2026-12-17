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
            Codec.unboundedMap(Codec.STRING, UUIDUtil.STRING_CODEC).fieldOf("locations").forGetter(d -> d.tombs),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, DungeonReturn.CODEC).fieldOf("returns").forGetter(d -> d.returns)
    ).apply(i, DungeonData::new));
    public static final SavedDataType<DungeonData> TYPE = new SavedDataType<>(
            CastleTypes.id("dungeons"), DungeonData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<String, UUID> tombs;
    private final Map<UUID, DungeonReturn> returns;

    public DungeonData() {
        this(Map.of(), Map.of());
    }

    private DungeonData(Map<String, UUID> tombs, Map<UUID, DungeonReturn> returns) {
        this.tombs = new HashMap<>(tombs);
        this.returns = new HashMap<>(returns);
    }

    public @Nullable UUID dungeon(String tomb) {
        return tombs.get(tomb);
    }

    public void register(String tomb, UUID dungeon) {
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
