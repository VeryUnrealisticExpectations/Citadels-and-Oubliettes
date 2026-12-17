package dev.veryue.citaoub;

import dev.veryue.citaoub.dungeon.DungeonEntry;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

public interface DungeonEnterCallback {
    Event<DungeonEnterCallback> EVENT = EventFactory.createArrayBacked(DungeonEnterCallback.class,
            listeners -> entry -> {
                for (var listener : listeners) {
                    listener.enterDungeon(entry);
                }
            });

    public void enterDungeon(DungeonEntry entry);
}
