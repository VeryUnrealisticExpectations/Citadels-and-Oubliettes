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
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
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

    private void stock(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output, String path, int maxRolls, Item... goods) {
        var stock = LootPool.lootPool().setRolls(UniformGenerator.between(2, maxRolls))
                .apply(SetItemCountFunction.setCount(UniformGenerator.between(1, 3)));
        for (var item : goods) stock.add(LootItem.lootTableItem(item));
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/" + path)),
                LootTable.lootTable().withPool(stock));
    }

    @Override
    public void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output) {
        stock(output, "market_produce", 4, Items.CARROT, Items.POTATO, Items.BEETROOT, Items.MELON_SLICE, Items.APPLE);
        stock(output, "market_fish", 4, Items.COD, Items.SALMON, Items.DRIED_KELP, Items.KELP);
        stock(output, "market_grain", 4, Items.WHEAT, Items.WHEAT_SEEDS, Items.BREAD, Items.COOKIE);
        stock(output, "market_paper", 4, Items.PAPER, Items.SUGAR_CANE, Items.FEATHER, Items.INK_SAC);
        stock(output, "market_cloth", 4, Items.STRING, Items.WHITE_WOOL, Items.PURPLE_CARPET, Items.RED_DYE);
        stock(output, "market_stone", 4, Items.COBBLESTONE, Items.STONE, Items.ANDESITE, Items.GRAVEL, Items.BRICK);

        stock(output, "kitchen_grain", 3, Items.BREAD, Items.WHEAT);
        stock(output, "kitchen_vegetables", 3, Items.CARROT, Items.POTATO, Items.BEETROOT);
        stock(output, "kitchen_sweets", 3, Items.PUMPKIN_PIE, Items.APPLE, Items.SWEET_BERRIES);
        stock(output, "kitchen_meat", 3, Items.COOKED_CHICKEN, Items.COOKED_MUTTON);
        stock(output, "kitchen_fish", 3, Items.COD, Items.SALMON);

        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/keep_bullion")),
                LootTable.lootTable()
                        .withPool(treasure(Items.GOLD_INGOT, 3, 6))
                        .withPool(treasure(Items.GOLD_NUGGET, 4, 12)));
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/keep_gems")),
                LootTable.lootTable()
                        .withPool(treasure(Items.AMETHYST_SHARD, 3, 8))
                        .withPool(treasure(Items.DIAMOND, 1, 2)
                                .when(LootItemRandomChanceCondition.randomChance(0.45F))));
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/keep_jewels")),
                LootTable.lootTable()
                        .withPool(treasure(Items.EMERALD, 2, 5))
                        .withPool(treasure(Items.LAPIS_LAZULI, 4, 10)));
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/keep_plate")),
                LootTable.lootTable()
                        .withPool(treasure(Items.GOLD_INGOT, 1, 3))
                        .withPool(treasure(Items.GOLDEN_APPLE, 1, 1)
                                .when(LootItemRandomChanceCondition.randomChance(0.25F))));

        var junk = LootPool.lootPool()
                .when(LootItemRandomChanceCondition.randomChance(0.25F))
                .setRolls(UniformGenerator.between(23, 24))
                .add(LootItem.lootTableItem(Items.BONE).setWeight(5))
                .add(LootItem.lootTableItem(Items.PAPER).setWeight(5))
                .add(LootItem.lootTableItem(Items.ROTTEN_FLESH).setWeight(3))
                .add(LootItem.lootTableItem(Items.STRING).setWeight(2))
                .add(LootItem.lootTableItem(Items.STICK).setWeight(2))
                .add(LootItem.lootTableItem(Items.FEATHER))
                .add(LootItem.lootTableItem(Items.BOWL))
                .add(LootItem.lootTableItem(Items.GLASS_BOTTLE))
                .apply(SetItemCountFunction.setCount(UniformGenerator.between(2, 4))
                        .when(LootItemRandomChanceCondition.randomChance(0.08F)));
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/crypt_barrel")),
                LootTable.lootTable().withPool(junk));

        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/crypt_camp")),
                LootTable.lootTable()
                        .withPool(treasure(Items.REDSTONE, 1, 4))
                        .withPool(treasure(Items.PAPER, 1, 3))
                        .withPool(treasure(Items.BONE, 1, 3)));

        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/crypt_enchanting")),
                LootTable.lootTable()
                        .withPool(treasure(Items.BOOK, 1, 5))
                        .withPool(treasure(Items.LAPIS_LAZULI, 1, 15)));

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

        var library = LootTable.lootTable()
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(12))
                        .add(LootItem.lootTableItem(Items.PAPER)))
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                        .add(LootItem.lootTableItem(Items.MAP).setWeight(3))
                        .add(LootItem.lootTableItem(Items.PAPER)))
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                        .add(EmptyLootItem.emptyItem().setWeight(2))
                        .add(LootItem.lootTableItem(Items.PAPER))
                        .add(LootItem.lootTableItem(Items.BOOK)));
        output.accept(ResourceKey.create(Registries.LOOT_TABLE, CastleTypes.id("chests/library")), library);
    }
}
