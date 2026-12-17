package dev.veryue.citaoub;

import dev.veryue.citaoub.dungeon.DungeonEntry;
import net.neoforged.bus.api.Event;

public class DungeonEnterEvent extends Event {
    private final DungeonEntry entry;

    public DungeonEnterEvent(DungeonEntry entry) {
        this.entry = entry;
    }

    public DungeonEntry entry() {
        return entry;
    }
}
