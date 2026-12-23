package dev.veryue.citaoub.dungeon.encounter;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Mob;
import org.slf4j.Logger;

public record EncounterParty(List<EncounterMob> mobs) {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final MapCodec<EncounterParty> CODEC = EncounterMob.CODEC.listOf()
            .fieldOf("mobs").xmap(EncounterParty::new, EncounterParty::mobs);

    public void spawn(ServerLevel level, List<BlockPos> markers, Identifier module, Identifier encounter) {
        if (mobs.isEmpty()) return;
        var remaining = new ArrayList<>(markers);
        Util.shuffle(remaining, level.getRandom());
        interleaveFloors(remaining);
        var placed = new ArrayList<Mob>();
        for (var member : mobs) {
            for (int i = 0; i < member.count(); i++) {
                if (remaining.isEmpty() || !place(level, member, remaining, placed)) {
                    LOGGER.warn("No suitable position for {} in module {} encounter {}", member.type(), module, encounter);
                }
            }
        }
        for (var mob : placed) {
            if (!level.addFreshEntity(mob)) {
                LOGGER.warn("Failed to add {} in module {} encounter {}", mob.getType(), module, encounter);
            }
        }
    }

    private static void interleaveFloors(List<BlockPos> markers) {
        var floors = new LinkedHashMap<Integer, List<BlockPos>>();
        for (var pos : markers) floors.computeIfAbsent(pos.getY(), y -> new ArrayList<>()).add(pos);
        if (floors.size() <= 1 || floors.size() == markers.size()) return;
        markers.clear();
        while (!floors.isEmpty()) {
            for (var floor : floors.values()) markers.add(floor.removeLast());
            floors.values().removeIf(List::isEmpty);
        }
        // Placement consumes the last site first.
        Collections.reverse(markers);
    }

    private boolean place(ServerLevel level, EncounterMob member, List<BlockPos> remaining, List<Mob> placed) {
        var mob = member.create(level, remaining.getLast());
        for (int n = remaining.size() - 1; n >= 0; n--) {
            var pos = remaining.get(n);
            var floor = pos.below();
            if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) continue;
            mob.snapTo(pos, mob.getYRot(), 0);
            var bounds = mob.getBoundingBox();
            if (!level.noCollision(mob, bounds, true) || !level.getEntities(mob, bounds).isEmpty()) continue;
            if (placed.stream().anyMatch(other -> other.getBoundingBox().intersects(bounds))) continue;
            remaining.remove(n);
            placed.add(mob);
            return true;
        }
        return false;
    }
}
