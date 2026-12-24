package dev.veryue.citaoub.dungeon.encounter;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

public record RoomEncounter(Identifier module, Identifier encounter, EncounterParty party, List<BlockPos> sites) {
    public void spawn(ServerLevel level) {
        party.spawn(level, sites, module, encounter);
    }
}
