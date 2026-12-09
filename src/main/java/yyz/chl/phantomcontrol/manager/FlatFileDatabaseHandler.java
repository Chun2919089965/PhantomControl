package yyz.chl.phantomcontrol.manager;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.InvalidConfigurationException;
import java.io.IOException;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** All access is serialized by DatabaseManager. Publish the new image only after the rename succeeds. */
final class FlatFileDatabaseHandler implements DatabaseHandler {
    private final Path file;
    private Map<UUID, Boolean> records = new HashMap<>();

    FlatFileDatabaseHandler(Path file) {
        this.file = file;
    }

    public void connect() {
        try {
            Files.createDirectories(file.getParent());
            if (Files.notExists(file)) Files.createFile(file);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(file.toFile());
            for (String key : yaml.getKeys(false)) {
                if (!yaml.isBoolean(key)) throw new IllegalArgumentException("Expected boolean for " + key);
                records.put(UUID.fromString(key), yaml.getBoolean(key));
            }
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException("Cannot load " + file, e);
        }
    }

    public void initialize() {}

    public boolean loadPlayerData(UUID id) {
        return records.getOrDefault(id, true);
    }

    public Map<UUID, Boolean> readAll() {
        return Map.copyOf(records);
    }

    public void saveAllData(Map<UUID, Boolean> changes) {
        if (records.entrySet().containsAll(changes.entrySet())) return;
        Map<UUID, Boolean> next = new HashMap<>(records);
        next.putAll(changes);
        YamlConfiguration yaml = new YamlConfiguration();
        next.forEach((id, value) -> yaml.set(id.toString(), value));
        try {
            Path temp = Files.createTempFile(file.getParent(), "playerdata-", ".tmp");
            try {
                yaml.save(temp.toFile());
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                records = next;
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot replace " + file, e);
        }
    }

    public void closeConnection() {}
}
