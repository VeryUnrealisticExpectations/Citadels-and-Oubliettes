package dev.veryue.citaoub.discovery;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class DiscoveryHistory extends SavedData {
    private static final int KEY_BYTES = 6;
    private static final int COORD_BITS = 22;
    private static final long COORD_MASK = (1L << COORD_BITS) - 1;
    private static final byte[] EMPTY = new byte[0];
    private static final Codec<byte[]> KEYS = Codec.BYTE_BUFFER.comapFlatMap(DiscoveryHistory::decode, ByteBuffer::wrap);
    private static final Codec<DiscoveryHistory> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, KEYS)
            .fieldOf("players").codec().xmap(DiscoveryHistory::new, history -> history.players);
    public static final SavedDataType<DiscoveryHistory> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("cit_a_oub", "discoveries"), DiscoveryHistory::new, CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, byte[]> players;

    public DiscoveryHistory() {
        this(Map.of());
    }

    private DiscoveryHistory(Map<UUID, byte[]> players) {
        this.players = new HashMap<>(players);
    }

    public static boolean markIfNew(ServerPlayer player, StructureDiscovery kind, ChunkPos start) {
        return player.level().getDataStorage().computeIfAbsent(TYPE).markIfNew(player.getUUID(), kind, start);
    }

    public boolean markIfNew(UUID player, StructureDiscovery kind, ChunkPos start) {
        byte[] keys = players.getOrDefault(player, EMPTY);
        long key = pack(kind, start);
        int low = 0;
        int high = keys.length / KEY_BYTES;
        while (low < high) {
            int mid = (low + high) >>> 1;
            long found = read(keys, mid * KEY_BYTES);
            if (found == key) return false;
            if (found < key) low = mid + 1;
            else high = mid;
        }

        // Discoveries are rare compared to repeat sightings. Keep no spare capacity between insertions.
        int offset = low * KEY_BYTES;
        byte[] updated = new byte[keys.length + KEY_BYTES];
        System.arraycopy(keys, 0, updated, 0, offset);
        System.arraycopy(keys, offset, updated, offset + KEY_BYTES, keys.length - offset);
        for (int i = 0; i < KEY_BYTES; i++) {
            updated[offset + i] = (byte) (key >>> (8 * i));
        }
        players.put(player, updated);
        setDirty();
        return true;
    }

    private static long pack(StructureDiscovery kind, ChunkPos start) {
        // Vanilla's 26-bit horizontal block coordinates need only 22 bits each at chunk resolution.
        return (long) kind.id() << (2 * COORD_BITS)
                | (start.x() & COORD_MASK) << COORD_BITS | (start.z() & COORD_MASK);
    }

    private static long read(byte[] keys, int offset) {
        long key = 0;
        for (int i = 0; i < KEY_BYTES; i++) {
            key |= Byte.toUnsignedLong(keys[offset + i]) << (8 * i);
        }
        return key;
    }

    private static DataResult<byte[]> decode(ByteBuffer buffer) {
        if (buffer.remaining() % KEY_BYTES != 0) return DataResult.error(() -> "Truncated discovery key");
        byte[] keys = new byte[buffer.remaining()];
        buffer.get(keys);
        long previous = -1;
        for (int offset = 0; offset < keys.length; offset += KEY_BYTES) {
            long key = read(keys, offset);
            if (key <= previous) return DataResult.error(() -> "Unsorted discovery keys");
            previous = key;
        }
        return DataResult.success(keys);
    }
}
