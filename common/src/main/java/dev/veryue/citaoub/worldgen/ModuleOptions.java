package dev.veryue.citaoub.worldgen;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

public class ModuleOptions {
    public static final StructureProcessorList EMPTY = new StructureProcessorList(List.of());

    public static void checkPool(StructureTemplatePool pool) {
        var empty = Identifier.withDefaultNamespace("empty");
        var terminal = pool.getFallback();
        if (pool.getTemplates().isEmpty() || !terminal.is(empty)
                || !terminal.value().getTemplates().isEmpty() || !terminal.value().getFallback().is(empty))
            throw new IllegalArgumentException("Expected a nonempty pool ending at minecraft:empty");
    }

    public static Identifier location(RegistryAccess access, StructurePoolElement element) {
        if (element.getClass() != SinglePoolElement.class
                || element.getProjection() != StructureTemplatePool.Projection.RIGID)
            throw new IllegalArgumentException("Fallback needs rigid minecraft:single_pool_element");
        // The element exposes neither its processor holder nor its liquid override.
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        JsonObject fields = SinglePoolElement.CODEC.codec().encodeStart(ops, (SinglePoolElement) element)
                .getOrThrow().getAsJsonObject();
        Holder<StructureProcessorList> processors = StructureProcessorType.LIST_CODEC
                .parse(ops, fields.get("processors")).getOrThrow();
        if (!processors.value().list().isEmpty() || fields.has("override_liquid_settings"))
            throw new IllegalArgumentException("Fallback cannot override processors or liquids");
        return Identifier.parse(fields.get("location").getAsString());
    }

    public static StructureProcessorList snapshot(StructureProcessorList list) {
        return new StructureProcessorList(List.copyOf(list.list()));
    }

    public static StructureProcessorList read(RegistryAccess access, CompoundTag tag) {
        if (!tag.contains("Processors")) return EMPTY;
        return snapshot(StructureProcessorType.DIRECT_CODEC
                .parse(access.createSerializationContext(NbtOps.INSTANCE), tag.get("Processors")).getOrThrow());
    }

    public static void save(RegistryAccess access, CompoundTag tag, StructureProcessorList list) {
        if (!list.list().isEmpty()) {
            tag.put("Processors", StructureProcessorType.DIRECT_CODEC
                    .encodeStart(access.createSerializationContext(NbtOps.INSTANCE), list).getOrThrow());
        }
    }
}
