package dev.veryue.citaoub.discovery;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.citaoub.tomb.TombKind;
import dev.veryue.citaoub.tomb.TombStructure;
import dev.veryue.citaoub.worldgen.registry.CastleStructure;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class DiscoveryHistory extends SavedData {
    private static final int KEY_BYTES = 6;
    private static final int COORD_BITS = 22;
    private static final long COORD_MASK = (1L << COORD_BITS) - 1;
    private static final byte[] EMPTY = new byte[0];
    private static final Codec<byte[]> KEYS = Codec.BYTE_BUFFER.comapFlatMap(DiscoveryHistory::decode, ByteBuffer::wrap);
    private static final Codec<Map<UUID, byte[]>> PLAYERS = Codec.unboundedMap(UUIDUtil.STRING_CODEC, KEYS);
    private static final Codec<DiscoveryHistory> CODEC = RecordCodecBuilder.create(i -> i.group(
            PLAYERS.fieldOf("players").forGetter(history -> history.legacy),
            Codec.unboundedMap(Identifier.CODEC, PLAYERS).optionalFieldOf("by_structure", Map.of())
                    .forGetter(history -> history.byStructure)
    ).apply(i, DiscoveryHistory::new));
    public static final SavedDataType<DiscoveryHistory> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("cit_a_oub", "discoveries"), DiscoveryHistory::new, CODEC,
            DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<UUID, byte[]> legacy;
    private final Map<Identifier, Map<UUID, byte[]>> byStructure = new HashMap<>();

    public DiscoveryHistory() {
        this(Map.of(), Map.of());
    }

    private DiscoveryHistory(Map<UUID, byte[]> legacy, Map<Identifier, Map<UUID, byte[]>> groups) {
        this.legacy = legacy;
        groups.forEach((id, players) -> byStructure.put(id, new HashMap<>(players)));
    }

    public boolean markIfNew(UUID player, Identifier structure, StructureStart start) {
        var pos = start.getChunkPos();
        var players = byStructure.get(structure);
        byte[] keys = players == null ? EMPTY : players.getOrDefault(player, EMPTY);
        long key = (pos.x() & COORD_MASK) << COORD_BITS | (pos.z() & COORD_MASK);
        int index = search(keys, key);
        if (index >= 0) return false;
        byte[] previous = legacy.get(player);
        if (previous != null && wasDiscovered(previous, start.getStructure(), key)) return false;

        // Preserve exact capacity. New sightings are rare compared to repeat lookups.
        int offset = ~index * KEY_BYTES;
        byte[] updated = new byte[keys.length + KEY_BYTES];
        System.arraycopy(keys, 0, updated, 0, offset);
        System.arraycopy(keys, offset, updated, offset + KEY_BYTES, keys.length - offset);
        for (int i = 0; i < KEY_BYTES; i++) {
            updated[offset + i] = (byte) (key >>> (8 * i));
        }
        if (players == null) {
            players = new HashMap<>();
            byStructure.put(structure, players);
        }
        players.put(player, updated);
        setDirty();
        return true;
    }

    private boolean wasDiscovered(byte[] previous, Structure structure, long coordinates) {
        // Old saves stored four numeric kinds above the coordinates, before structures had separate histories.
        int kind;
        if (structure instanceof CastleStructure castle) kind = castle.rules().hasKeep() ? 1 : 0;
        else if (structure instanceof TombStructure tomb) kind = tomb.kind() == TombKind.CRYPT ? 2 : 3;
        else return false;
        return search(previous, (long) kind << (2 * COORD_BITS) | coordinates) >= 0;
    }

    private static int search(byte[] keys, long key) {
        int low = 0;
        int high = keys.length / KEY_BYTES;
        while (low < high) {
            int mid = (low + high) >>> 1;
            long found = read(keys, mid * KEY_BYTES);
            if (found == key) return mid;
            if (found < key) low = mid + 1;
            else high = mid;
        }
        return ~low;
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
