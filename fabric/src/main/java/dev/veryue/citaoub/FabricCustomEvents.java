package dev.veryue.citaoub;

import dev.veryue.citaoub.dungeon.CommonEvents;
import dev.veryue.citaoub.dungeon.DungeonEntry;

public class FabricCustomEvents implements CommonEvents {
    @Override
    public void enterDungeon(DungeonEntry entry) {
        DungeonEnterCallback.EVENT.invoker().enterDungeon(entry);
    }
}
