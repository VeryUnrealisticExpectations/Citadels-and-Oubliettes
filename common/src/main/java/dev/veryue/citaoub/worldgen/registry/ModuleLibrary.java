package dev.veryue.citaoub.worldgen.registry;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.veryue.citaoub.plan.Alternative;
import dev.veryue.citaoub.plan.ModuleRule;
import dev.veryue.citaoub.plan.CastlePlanner;
import dev.veryue.citaoub.plan.Footprint;
import dev.veryue.citaoub.plan.Marker;
import dev.veryue.citaoub.plan.Role;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import dev.veryue.citaoub.worldgen.*;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** One consistent set of templates for both planning and assembly of a structure start. */
public class ModuleLibrary {
    private static final Map<StructureTemplateManager, ModuleLibrary> CACHE = new WeakHashMap<>();
    private final WeakReference<Registry<ModuleDefinition>> source;
    private final Map<String, ModuleAsset> assets;
    private final Map<String, Footprint> shapes;
    private final Map<String, ModuleRule> rules;
    private final Map<List<ModuleRule>, CastlePlanner> planners = new HashMap<>();
    private final Map<List<ModuleRule>, CastlePlanner> singleCourts = new HashMap<>();

    public static void validate(MinecraftServer server) {
        var access = server.registryAccess();
        var library = load(server.getStructureManager(), access);
        for (var owner : access.lookupOrThrow(Registries.STRUCTURE)) {
            if (!(owner instanceof CastleStructure castle)) continue;
            try {
                library.validateOverrides(castle.rules().weights());
                var planner = library.planner(access, castle);
                if (planner.minimumSpan(castle.rules().minSize()) > castle.rules().maxSize())
                    throw new IllegalArgumentException("No tileable outer wall size in range");
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Structure " + access.lookupOrThrow(Registries.STRUCTURE).getKey(owner)
                        + ": " + error.getMessage(), error);
            }
        }
    }

    public static synchronized ModuleLibrary load(StructureTemplateManager manager, RegistryAccess access) {
        var registry = access.lookupOrThrow(ModuleDefinition.REGISTRY);
        var previous = CACHE.get(manager);
        if (previous != null && previous.source.get() == registry && previous.current(manager)) return previous;
        var library = new ModuleLibrary(manager, access, registry);
        CACHE.put(manager, library);
        return library;
    }

    public ModuleLibrary(StructureTemplateManager manager, RegistryAccess access, Registry<ModuleDefinition> registry) {
        source = new WeakReference<>(registry);
        Map<String, ModuleAsset> assets = new HashMap<>();
        Map<String, ModuleRule> modules = new HashMap<>();
        for (var entry : registry.listElements().toList()) {
            if (!(entry.value() instanceof CastleModule definition)) continue;
            var id = entry.key().identifier();
            String key = CastleTypes.moduleKey(id);
            try {
                if (modules.containsKey(key))
                    throw new IllegalArgumentException("Duplicate castle module key " + key + " for "
                            + assets.get(key).module() + " and " + id);
                var processors = definition.processors().map(p -> ModuleOptions.snapshot(p.value()))
                        .orElse(ModuleOptions.EMPTY);
                var primary = bind(manager, access, assets, key, id, definition.template(), definition, processors);
                var alternatives = new ArrayList<Alternative>();
                for (var location : definition.stallVariants()) {
                    String variant = key + "@" + alternatives.size();
                    var stall = bind(manager, access, assets, variant, id, location, definition, processors);
                    if (stall.width() != primary.width() || stall.depth() != primary.depth()
                            || !stall.anchor().equals(primary.anchor()))
                        throw new IllegalArgumentException(location + " must match the market footprint and anchor");
                    alternatives.add(new Alternative(stall, 1));
                }
                if (definition.fallback().isPresent()) {
                    var pool = definition.fallback().get().value();
                    ModuleOptions.checkPool(pool);
                    for (var pair : pool.getTemplates()) {
                        var location = ModuleOptions.location(access, pair.getFirst());
                        // The local variant key cannot collide with a resource ID. Saves retain both real IDs.
                        String variant = key + "@" + alternatives.size();
                        var shape = bind(manager, access, assets, variant, id, location, definition, processors);
                        alternatives.add(new Alternative(shape, pair.getSecond()));
                    }
                }
                modules.put(key, new ModuleRule(key, definition.courtyard(), definition.order(),
                        definition.chance(), definition.limit(), definition.margin(), definition.afterMarket(),
                        definition.countsTowardMinimum(), primary, alternatives, definition.part()));
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Module " + id + " template " + definition.template() + ": "
                        + error.getMessage(), error);
            }
        }
        HashMap<String, Footprint> shapes = new HashMap<>();
        assets.forEach((key, asset) -> shapes.put(key, asset.shape()));
        this.assets = Map.copyOf(assets);
        this.shapes = Map.copyOf(shapes);
        this.rules = Map.copyOf(modules);
    }

    private void validateOverrides(Map<String, Integer> weights) {
        for (String override : weights.keySet()) {
            if (!rules.containsKey(override) || !rules.get(override).role().chanceBased())
                throw new IllegalArgumentException("Unknown or non-chance module override " + override);
        }
    }

    public Map<String, ModuleAsset> assets() {
        return assets;
    }

    public synchronized CastlePlanner planner(RegistryAccess access, Structure structure) {
        var owner = access.lookupOrThrow(Registries.STRUCTURE).wrapAsHolder(structure);
        var eligible = access.lookupOrThrow(ModuleDefinition.REGISTRY).listElements()
                .filter(entry -> entry.value() instanceof CastleModule castle && castle.appliesTo(owner))
                .map(entry -> rules.get(CastleTypes.moduleKey(entry.key().identifier()))).toList();
        boolean hasKeep = structure instanceof CastleStructure castle && castle.rules().hasKeep();
        var cache = hasKeep ? planners : singleCourts;
        return cache.computeIfAbsent(eligible, roster -> new CastlePlanner(shapes, roster, hasKeep));
    }

    private static Footprint bind(StructureTemplateManager manager, RegistryAccess access,
                                  Map<String, ModuleAsset> assets, String key,
                                  Identifier id, Identifier location, CastleModule definition,
                                  StructureProcessorList processors) {
        var template = ModulePiece.load(manager, location.toString());
        var size = template.getSize();
        int headroom = definition.courtyard().equals("outer") ? 56 : 48;
        if (size.getY() > headroom || size.getX() > 128 || size.getZ() > 128)
            throw new IllegalArgumentException("Oversized template " + location + " " + size);
        try {
            var shape = inspect(key, definition.category(), template, access.lookupOrThrow(Registries.BLOCK));
            assets.put(key, new ModuleAsset(id, location, template, shape, definition.villagerChance(), processors));
            return shape;
        } catch (RuntimeException error) {
            throw new IllegalArgumentException(location + ": " + error.getMessage(), error);
        }
    }

    private boolean current(StructureTemplateManager manager) {
        for (var asset : assets.values()) {
            if (manager.get(asset.location()).orElse(null) != asset.template()) return false;
        }
        return true;
    }

    private static Footprint inspect(String id, Role role, StructureTemplate template, HolderLookup<Block> blocks) {
        var size = template.getSize();
        var markers = new ArrayList<Marker>();
        synchronized (template) {
            var geometry = template.save(new CompoundTag());
            validateGeometry(geometry, size);
            for (var jigsaw : template.getJigsaws(BlockPos.ZERO, Rotation.NONE)) {
                var info = jigsaw.info();
                var pos = info.pos();
                var facing = JigsawBlock.getFrontFacing(info.state());
                if (!jigsaw.name().getNamespace().equals(CastleTypes.MODULE_ID.getNamespace()))
                    throw new IllegalArgumentException(id + ": unexpected jigsaw " + jigsaw.name());
                var tag = info.nbt();
                if (!"minecraft:empty".equals(tag.getStringOr("pool", ""))
                        || !"minecraft:empty".equals(tag.getStringOr("target", ""))
                        || !"aligned".equals(tag.getStringOr("joint", "")))
                    throw new IllegalArgumentException(id + ": expected a passive aligned jigsaw at " + pos);
                String state = tag.getString("final_state").orElseThrow();
                try {
                    var replacement = BlockStateParser.parseForBlock(blocks, state, false).blockState();
                    if (replacement.is(Blocks.JIGSAW) || replacement.hasBlockEntity())
                        throw new IllegalArgumentException(id + ": unsafe jigsaw replacement at " + pos);
                } catch (CommandSyntaxException e) {
                    throw new IllegalArgumentException(id + ": invalid jigsaw replacement at " + pos, e);
                }
                markers.add(new Marker(jigsaw.name().getPath(), pos.getX(), pos.getY(), pos.getZ(),
                        facing.getStepX(), facing.getStepZ()));
            }
            boolean[][] occupied = role.sparse() ? projection(geometry, size) : null;
            return new Footprint(id, role, size.getX(), size.getY(), size.getZ(), markers, occupied);
        }
    }

    private static void validateGeometry(CompoundTag tag, Vec3i size) {
        if (tag.contains("palettes")) throw new IllegalArgumentException("Expected one template palette");
        for (String list : new String[]{"blocks", "entities"}) {
            var entries = tag.getListOrEmpty(list);
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.getCompoundOrEmpty(i);
                if (list.equals("entities")) {
                    var coords = entry.getListOrEmpty("pos");
                    for (int axis = 0; axis < 3; axis++) {
                        double value = coords.getDouble(axis).orElseThrow();
                        int bound = axis == 0 ? size.getX() : axis == 1 ? size.getY() : size.getZ();
                        if (!(value >= 0 && value < bound))
                            throw new IllegalArgumentException("Entity outside declared bounds at " + coords);
                    }
                }
                var pos = entry.getListOrEmpty(list.equals("blocks") ? "pos" : "blockPos");
                int x = pos.getInt(0).orElseThrow(), y = pos.getInt(1).orElseThrow(), z = pos.getInt(2).orElseThrow();
                if (x < 0 || y < 0 || z < 0 || x >= size.getX() || y >= size.getY() || z >= size.getZ())
                    throw new IllegalArgumentException(list + " outside declared bounds at " + x + "," + y + "," + z);
            }
        }
    }

    // Sparse curves and projecting roofs need their actual envelope, including deliberate air cells.
    private static boolean[][] projection(CompoundTag geometry, Vec3i size) {
        boolean[][] result = new boolean[size.getX()][size.getZ()];
        var blocks = geometry.getListOrEmpty("blocks");
        for (int i = 0; i < blocks.size(); i++) {
            var block = blocks.getCompoundOrEmpty(i);
            if (block.getCompoundOrEmpty("nbt").getStringOr("final_state", "").equals("minecraft:structure_void")) continue;
            var pos = block.getListOrEmpty("pos");
            result[pos.getInt(0).orElseThrow()][pos.getInt(2).orElseThrow()] = true;
        }
        return result;
    }
}
