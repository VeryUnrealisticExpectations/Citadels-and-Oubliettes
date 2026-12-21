package dev.veryue.citaoub;

import dev.veryue.citaoub.worldgen.CastleTypes;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.loot.LootTableProvider.SubProviderEntry;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.neoforged.neoforge.data.event.GatherDataEvent;

public class CastleChestLoot implements LootTableSubProvider {
    public static void gatherData(GatherDataEvent.Server event) {
        var chests = new SubProviderEntry(lookup -> new CastleChestLoot(), LootContextParamSets.CHEST);
        event.createProvider((output, lookup) -> new LootTableProvider(output, Set.of(), List.of(chests), lookup));
    }

    private LootPool.Builder treasure(Item item, int min, int max) {
        return LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                .add(LootItem.lootTableItem(item)
                        .apply(SetItemCountFunction.setCount(UniformGenerator.between(min, max))));
    }

    @Override
    public void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output) {
        var treasury = LootTable.lootTable()
                .withPool(treasure(Items.IRON_INGOT, 6, 12))
                .withPool(treasure(Items.DIAMOND, 1, 3))
                .withPool(treasure(Items.EMERALD, 3, 8))
                .withPool(treasure(Items.IRON_CHESTPLATE, 1, 1));
        for (var piece : List.of(Items.IRON_HELMET, Items.IRON_LEGGINGS, Items.IRON_BOOTS)) {
            treasury.withPool(LootPool.lootPool().setRolls(UniformGenerator.between(0, 1))
                    .add(LootItem.lootTableItem(piece)));
        }
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/crypt_treasury")), treasury);

        var crypt = LootTable.lootTable()
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                        .add(LootItem.lootTableItem(Items.BONE)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(8, 16)))))
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                        .add(LootItem.lootTableItem(Items.IRON_INGOT)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 2)))));
        for (var piece : List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS)) {
            crypt.withPool(LootPool.lootPool().setRolls(UniformGenerator.between(0, 1))
                    .add(LootItem.lootTableItem(piece)));
        }
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/cliff_crypt")), crypt);

        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/bakery")),
                LootTable.lootTable().withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1))
                        .add(LootItem.lootTableItem(Items.BREAD)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(2, 4))))));

        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/blacksmith")),
                LootTable.lootTable().withPool(LootPool.lootPool()
                        .setRolls(UniformGenerator.between(2, 4))
                        .add(LootItem.lootTableItem(Items.COAL).setWeight(5)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(2, 5))))
                        .add(LootItem.lootTableItem(Items.IRON_INGOT).setWeight(4)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 3))))
                        .add(LootItem.lootTableItem(Items.IRON_PICKAXE))
                        .add(LootItem.lootTableItem(Items.IRON_AXE))));
    }
}
