package dev.veryue.citaoub;

import dev.veryue.citaoub.dungeon.CommonEvents;
import dev.veryue.citaoub.dungeon.DungeonEntry;
import net.neoforged.neoforge.common.NeoForge;

public class NeoForgeCustomEvents implements CommonEvents {
    @Override
    public void enterDungeon(DungeonEntry entry) {
        NeoForge.EVENT_BUS.post(new DungeonEnterEvent(entry));
    }
}
