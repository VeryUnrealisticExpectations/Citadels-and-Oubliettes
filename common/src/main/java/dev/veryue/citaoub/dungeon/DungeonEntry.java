package dev.veryue.citaoub.dungeon;

import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A tomb entry attempt, dispatched on the server thread before opening the destination
 * or transferring the player. The entry type applies to the shared dungeon.
 */
public class DungeonEntry {
    private final ServerPlayer player;
    private final DungeonEntryType type;
    private final String tomb;
    private final ResourceKey<Level> dimension;
    private final Vec3 spawnPosition;

    public DungeonEntry(ServerPlayer player, DungeonEntryType type, String tomb,
                        ResourceKey<Level> dimension, Vec3 spawnPosition) {
        this.player = player;
        this.type = type;
        this.tomb = tomb;
        this.dimension = dimension;
        this.spawnPosition = spawnPosition;
    }

    public ServerPlayer player() {
        return player;
    }

    public DungeonEntryType type() {
        return type;
    }

    public String tomb() {
        return tomb;
    }

    public ResourceKey<Level> dimension() {
        return dimension;
    }

    public Vec3 spawnPosition() {
        return spawnPosition;
    }
}
