package dev.veryue.citaoub.dungeon;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.io.FileUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public class DungeonReset {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Path live;
    private final Path archive;
    private final long previous;

    public DungeonReset(Path live, @Nullable DungeonInstance instance) {
        var id = UUID.fromString(live.getFileName().toString());
        if (instance != null && !instance.id().equals(id)) throw new IllegalArgumentException("Wrong dungeon " + live);
        this.live = live;
        this.archive = live.resolveSibling("." + id + ".reset");
        this.previous = instance == null ? -1 : instance.generatedAt();
    }

    private Path backup() {
        return archive.resolve(Long.toString(previous));
    }

    // Only an uncommitted backup matches the generation in the server save.
    public void recover() throws IOException {
        if (previous < 0) {
            if (!Files.notExists(live, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Dungeon already exists " + live);
            return;
        }
        if (Files.notExists(archive, LinkOption.NOFOLLOW_LINKS)) return;
        checkDirectory(archive);
        if (!Files.notExists(backup(), LinkOption.NOFOLLOW_LINKS)) rollback();
        try (var entries = Files.newDirectoryStream(archive)) {
            for (var path : entries) {
                var name = path.getFileName().toString();
                if (name.matches("[0-9]{1,19}") && Long.parseLong(name) < previous) {
                    checkEntrance(live);
                    retire(path);
                }
            }
        }
    }

    public void begin() throws IOException {
        checkDirectory(live);
        checkEntrance(live);
        Files.createDirectories(archive);
        checkDirectory(archive);
        Files.move(live, backup(), StandardCopyOption.ATOMIC_MOVE);
    }

    public void rollback() throws IOException {
        if (previous < 0) {
            retire(live);
            return;
        }
        checkDirectory(backup());
        checkEntrance(backup());
        if (!Files.notExists(live, LinkOption.NOFOLLOW_LINKS)) {
            checkDirectory(live);
            FileUtils.deleteDirectory(live.toFile());
        }
        Files.move(backup(), live, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void checkDirectory(Path path) throws IOException {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path.toAbsolutePath().normalize())) {
            throw new IOException("Unsafe dungeon directory " + path);
        }
    }

    private static CompoundTag read(Path file, FieldSelector field) throws IOException {
        var fields = new CollectFields(field);
        NbtIo.parseCompressed(file, fields, NbtAccounter.unlimitedHeap());
        if (!(fields.getResult() instanceof CompoundTag root)) throw new IOException("Invalid dungeon data in " + file);
        return root.getCompoundOrEmpty("data");
    }

    private static void checkEntrance(Path path) throws IOException {
        var file = DungeonEntrance.TYPE.id().withSuffix(".dat").resolveAgainst(path.resolve("data"));
        if (read(file, new FieldSelector("data", StringTag.TYPE, "facing")).getString("facing").isEmpty()) {
            throw new IOException("Missing dungeon entrance in " + path);
        }
    }

    private static void checkChunk(DungeonLevel level, BlockPos pos) throws IOException {
        var chunk = ChunkPos.containing(pos);
        var saved = level.getChunkSource().chunkMap.read(chunk).join();
        if (SerializableChunkData.getChunkStatusFromTag(saved.orElse(null)) != ChunkStatus.FULL) {
            throw new IOException("Missing saved dungeon chunk " + chunk + " in " + level.dimension());
        }
    }

    public void commit(MinecraftServer server, DungeonLevel level, DungeonData data, String tomb, DungeonInstance next)
            throws IOException {
        level.save(null, true, false);
        // Vanilla logs saved-data write failures without failing the save future.
        checkEntrance(live);
        checkChunk(level, DungeonEntrance.LANDING);
        checkChunk(level, DungeonEntrance.get(level).exitPosition());
        data.register(tomb, next);
        server.getDataStorage().saveAndJoin();
        var file = DungeonData.TYPE.id().withSuffix(".dat").resolveAgainst(server.getWorldPath(LevelResource.DATA));
        var saved = read(file, new FieldSelector("data", "locations", CompoundTag.TYPE, tomb));
        if (saved.getCompoundOrEmpty("locations").read(tomb, DungeonInstance.CODEC).filter(next::equals).isEmpty()) {
            throw new IOException("Missing saved generation for " + tomb);
        }
        retire(backup());
    }

    private static void retire(Path path) {
        Util.ioPool().execute(() -> {
            try {
                if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) return;
                checkDirectory(path);
                FileUtils.deleteDirectory(path.toFile());
            } catch (IOException failure) {
                LOGGER.warn("Could not retire dungeon directory {}", path, failure);
            }
        });
    }
}
