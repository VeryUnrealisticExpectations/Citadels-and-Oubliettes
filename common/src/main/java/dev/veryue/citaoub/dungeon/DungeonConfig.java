package dev.veryue.citaoub.dungeon;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.dedicated.Settings;
import org.slf4j.Logger;

public class DungeonConfig extends Settings<DungeonConfig> {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String KEY = "dungeon-reset-days";
    private static final int DEFAULT_DAYS = 365;
    private final int resetDays;

    private DungeonConfig(Properties properties) {
        super(properties);
        // Supply the default only for a missing key. The integer getter also falls back on malformed input.
        get(KEY, String::trim, Integer.toString(DEFAULT_DAYS));
        resetDays = get(KEY, -1);
        if (resetDays < 0) throw new IllegalArgumentException("Expected a non-negative number of days");
    }

    @Override
    public DungeonConfig reload(RegistryAccess registries, Properties properties) {
        return new DungeonConfig(properties);
    }

    public static int resetDays(Path directory) {
        var file = directory.resolve("cit_a_oub.properties");
        try {
            if (Files.notExists(file)) return createDefaults(file).resetDays;
            if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
                throw new IOException("Expected a readable properties file");
            }
            return new DungeonConfig(loadFromFile(file)).resetDays;
        } catch (IOException | IllegalArgumentException failure) {
            LOGGER.warn("Cannot read {} from {}. Disabling dungeon resets until next startup", KEY, file, failure);
            return 0;
        }
    }

    private static DungeonConfig createDefaults(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        var temporary = Files.createTempFile(file.getParent(), "cit_a_oub-", ".tmp");
        try {
            var defaults = new DungeonConfig(loadFromFile(temporary));
            defaults.store(temporary);
            if (Files.size(temporary) == 0) throw new IOException("Could not save dungeon settings");
            Files.writeString(temporary, "# Minecraft days from dungeon generation until the next reset. Set to 0 to disable automatic resets.\n",
                    StandardOpenOption.APPEND);
            Files.move(temporary, file);
            return defaults;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
