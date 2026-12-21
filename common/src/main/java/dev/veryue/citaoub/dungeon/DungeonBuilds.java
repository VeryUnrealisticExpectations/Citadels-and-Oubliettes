package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.IdentityHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

public class DungeonBuilds {
    public static final Codec<DungeonBuilds> CODEC = CompoundTag.CODEC.xmap(DungeonBuilds::load, DungeonBuilds::save);
    private Int2ObjectOpenHashMap<Block> placed;

    public boolean matches(int pos, Block block) {
        return placed != null && placed.get(pos) == block;
    }

    public void add(int pos, Block block) {
        if (pos < 0) return;
        if (placed == null) placed = new Int2ObjectOpenHashMap<>();
        placed.put(pos, block);
    }

    public void remove(int pos) {
        if (placed != null) {
            placed.remove(pos);
            if (placed.isEmpty()) placed = null;
        }
    }

    private static DungeonBuilds load(CompoundTag tag) {
        var builds = new DungeonBuilds();
        for (var key : tag.keySet()) {
            var id = Identifier.tryParse(key);
            if (id == null) continue;
            var block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            var positions = tag.getIntArray(key).orElse(null);
            if (block == null || positions == null) continue;
            for (int pos : positions) builds.add(pos, block);
        }
        return builds;
    }

    private CompoundTag save() {
        if (placed == null) return new CompoundTag();
        var groups = new IdentityHashMap<Block, IntArrayList>();
        for (var it = placed.int2ObjectEntrySet().fastIterator(); it.hasNext();) {
            var entry = it.next();
            groups.computeIfAbsent(entry.getValue(), block -> new IntArrayList()).add(entry.getIntKey());
        }
        var tag = new CompoundTag();
        groups.forEach((block, positions) -> tag.putIntArray(BuiltInRegistries.BLOCK.getKey(block).toString(), positions.toIntArray()));
        return tag;
    }
}
