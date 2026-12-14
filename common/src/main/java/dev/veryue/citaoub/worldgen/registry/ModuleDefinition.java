package dev.veryue.citaoub.worldgen.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.plan.PartSettings;
import dev.veryue.citaoub.plan.Role;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

import dev.veryue.citaoub.worldgen.CastleTypes;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

public record ModuleDefinition(Identifier template, Role category, String courtyard, int order, Optional<Integer> probability,
                               Optional<Integer> maxCount, Optional<Integer> clearance, boolean afterMarket,
                               boolean countsTowardMinimum, Optional<Float> villagerChance,
                               Optional<HolderSet<Structure>> structures,
                               Optional<Holder<StructureProcessorList>> processors,
                               Optional<Holder<StructureTemplatePool>> fallback, PartSettings part) {
    public static final ResourceKey<Registry<ModuleDefinition>> REGISTRY = ResourceKey.createRegistryKey(CastleTypes.id("castle_module"));

    private static final Codec<Role> ROLE = Codec.STRING.comapFlatMap(name ->
            Arrays.stream(Role.values()).filter(role -> role.key().equals(name)).findFirst()
                    .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown module category " + name)),
            Role::key);

    public static final Codec<ModuleDefinition> CODEC = RecordCodecBuilder.<ModuleDefinition>create(i -> i.group(
            Identifier.CODEC.fieldOf("template").forGetter(ModuleDefinition::template),
            ROLE.fieldOf("category").forGetter(ModuleDefinition::category),
            Codec.STRING.optionalFieldOf("courtyard", "outer").forGetter(ModuleDefinition::courtyard),
            Codec.INT.optionalFieldOf("order", 100).forGetter(ModuleDefinition::order),
            Codec.intRange(0, 100).optionalFieldOf("chance").forGetter(ModuleDefinition::probability),
            Codec.intRange(1, 64).optionalFieldOf("max_count").forGetter(ModuleDefinition::maxCount),
            Codec.intRange(1, 7).optionalFieldOf("clearance").forGetter(ModuleDefinition::clearance),
            Codec.BOOL.optionalFieldOf("after_market", false).forGetter(ModuleDefinition::afterMarket),
            Codec.BOOL.optionalFieldOf("counts_toward_minimum", false).forGetter(ModuleDefinition::countsTowardMinimum),
            Codec.floatRange(0, 1).optionalFieldOf("villager_chance").forGetter(ModuleDefinition::villagerChance),
            RegistryCodecs.homogeneousList(Registries.STRUCTURE).optionalFieldOf("structures").forGetter(ModuleDefinition::structures),
            StructureProcessorType.LIST_CODEC.optionalFieldOf("processors").forGetter(ModuleDefinition::processors),
            StructureTemplatePool.CODEC.optionalFieldOf("fallback").forGetter(ModuleDefinition::fallback),
            RecordCodecBuilder.<PartSettings>mapCodec(p -> p.group(
                    Codec.intRange(1, 10000).optionalFieldOf("weight", 1).forGetter(PartSettings::weight),
                    Codec.STRING.optionalFieldOf("side", "either").forGetter(PartSettings::side),
                    Codec.intRange(0, 240).optionalFieldOf("min_width", 0).forGetter(PartSettings::minWidth),
                    Codec.intRange(0, 240).optionalFieldOf("min_depth", 0).forGetter(PartSettings::minDepth),
                    Codec.intRange(-64, 64).optionalFieldOf("keep_offset", 0).forGetter(PartSettings::keepOffset)
            ).apply(p, PartSettings::new)).forGetter(ModuleDefinition::part)
    ).apply(i, ModuleDefinition::new)).validate(ModuleDefinition::validate);

    private DataResult<ModuleDefinition> validate() {
        if (!Set.of("outer", "inner", "both").contains(courtyard))
            return DataResult.error(() -> template + " expected courtyard outer, inner or both");
        if (category.ordinary() && probability.isEmpty() || !category.chanceBased() && probability.isPresent())
            return DataResult.error(() -> template + " check chance for " + category.key());
        if (afterMarket && category != Role.BUSINESS || countsTowardMinimum && category != Role.HOUSE && category != Role.COMPACT)
            return DataResult.error(() -> template + " incompatible population settings for " + category.key());
        if (!category.ordinary() && (fallback.isPresent() || clearance.isPresent() || maxCount.isPresent()))
            return DataResult.error(() -> template + " only freestanding buildings take fallback, clearance or max_count");
        if (category.ordinary() && part.weight() != 1)
            return DataResult.error(() -> template + " use chance for a freestanding building");
        if (!Set.of("west", "east", "either").contains(part.side()) || category != Role.ATTACHMENT && !part.side().equals("either")
                || category != Role.REAR_CORNER && part.keepOffset() != 0
                || category != Role.REAR_CORNER && category != Role.ATTACHMENT && (part.minWidth() != 0 || part.minDepth() != 0))
            return DataResult.error(() -> template + " invalid attachment settings");
        boolean allowed = switch (category) {
            case LANDING, KEEP, CLOSER, REAR_CORNER, ATTACHMENT -> courtyard.equals("inner");
            case TOWER, MARKET -> courtyard.equals("outer");
            default -> true;
        };
        if (!allowed) return DataResult.error(() -> template + " invalid courtyard for " + category.key());
        return DataResult.success(this);
    }

    public int chance() {
        return probability.orElse(100);
    }

    public boolean appliesTo(Holder<Structure> structure) {
        return structures.isEmpty() || structures.get().contains(structure);
    }

    public int limit() {
        return maxCount.orElse(category == Role.BUSINESS ? 1 : Integer.MAX_VALUE);
    }

    public int margin() {
        return clearance.orElse(category == Role.BUSINESS ? 3 : 2);
    }
}
