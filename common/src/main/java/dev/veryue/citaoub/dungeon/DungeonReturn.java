package dev.veryue.citaoub.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public record DungeonReturn(UUID dungeon, Vec3 position, Vec2 rotation) {
    public static final Codec<DungeonReturn> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.STRING_CODEC.fieldOf("dungeon").forGetter(DungeonReturn::dungeon),
            Vec3.CODEC.fieldOf("position").forGetter(DungeonReturn::position),
            Vec2.CODEC.fieldOf("rotation").forGetter(DungeonReturn::rotation)
    ).apply(i, DungeonReturn::new));

    public DungeonReturn(UUID dungeon, ServerPlayer player) {
        this(dungeon, player.position(), new Vec2(player.getYRot(), player.getXRot()));
    }
}
