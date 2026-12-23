package dev.veryue.citaoub.dungeon.encounter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public record EncounterMob(EntityType<?> type, int count, Map<EquipmentSlot, Item> equipment,
                           Map<Holder<Attribute>, Double> attributes) {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final Codec<EquipmentSlot> SLOT = EquipmentSlot.CODEC.validate(slot -> SLOTS.contains(slot)
            ? DataResult.success(slot) : DataResult.error(() -> "Unsupported encounter equipment slot " + slot));
    private static final Codec<Item> ITEM = Item.CODEC.xmap(Holder::value, Item::builtInRegistryHolder);
    private static final Codec<EntityType<?>> TYPE = BuiltInRegistries.ENTITY_TYPE.byNameCodec().validate(type ->
            DefaultAttributes.hasSupplier(type) && type != EntityType.PLAYER
                    && type != EntityType.ARMOR_STAND && type != EntityType.MANNEQUIN
                    ? DataResult.success(type) : DataResult.error(() -> "Expected a mob, got " + type));
    public static final Codec<EncounterMob> CODEC = RecordCodecBuilder.create(i -> i.group(
            TYPE.fieldOf("type").forGetter(EncounterMob::type),
            ExtraCodecs.POSITIVE_INT.fieldOf("count").forGetter(EncounterMob::count),
            Codec.unboundedMap(SLOT, ITEM).optionalFieldOf("equipment", Map.of())
                    .forGetter(EncounterMob::equipment),
            Codec.unboundedMap(Attribute.CODEC, Codec.DOUBLE).optionalFieldOf("attributes", Map.of())
                    .forGetter(EncounterMob::attributes)
    ).apply(i, EncounterMob::new));

    public Mob create(ServerLevel level, BlockPos pos) {
        if (!(type.create(level, EntitySpawnReason.STRUCTURE) instanceof Mob mob)) {
            throw new IllegalArgumentException("Cannot create encounter mob " + type);
        }
        mob.snapTo(pos, level.getRandom().nextFloat() * 360, 0);
        var group = mob instanceof Zombie ? new Zombie.ZombieGroupData(false, false) : null;
        var reason = mob instanceof Drowned ? EntitySpawnReason.EVENT : EntitySpawnReason.STRUCTURE;
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), reason, group);
        attributes.forEach((attribute, value) -> {
            var instance = mob.getAttribute(attribute);
            if (instance == null) throw new IllegalArgumentException(type + " has no attribute " + attribute);
            instance.setBaseValue(value);
        });
        mob.ejectPassengers();
        mob.setPersistenceRequired();
        for (var slot : SLOTS) {
            var item = equipment.get(slot);
            var stack = item == null ? ItemStack.EMPTY : new ItemStack(item);
            if (item != null && (!mob.canUseSlot(slot)
                    || (slot.getType() == EquipmentSlot.Type.HAND && !mob.canHoldItem(stack)))) {
                throw new IllegalArgumentException(type + " cannot hold " + item + " in " + slot);
            }
            mob.setItemSlot(slot, stack);
        }
        return mob;
    }
}
