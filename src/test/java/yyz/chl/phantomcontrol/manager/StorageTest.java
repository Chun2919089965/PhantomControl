package yyz.chl.phantomcontrol.manager;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class StorageTest {
    static final DatabaseSettings FILE = new DatabaseSettings("flatfile", "", 0, "", "", "", "", "");
    static final DatabaseSettings SQL = new DatabaseSettings("postgresql", "localhost", 5432, "test", "test", "", "", "disable");
    @TempDir Path dir;

    static final class Memory implements DatabaseHandler {
        final Map<UUID, Boolean> data = new ConcurrentHashMap<>();
        volatile boolean failRead, failWrite;
        int writes;
        Runnable beforeRead = () -> {};
        Runnable beforeWrite = () -> {};
        public void connect() {}
        public void initialize() {}
        public void closeConnection() {}
        public Map<UUID, Boolean> readAll() { return Map.copyOf(data); }
        public boolean loadPlayerData(UUID id) {
            beforeRead.run();
            if (failRead) throw new IllegalStateException("read failure");
            return data.getOrDefault(id, true);
        }
        public void saveAllData(Map<UUID, Boolean> changes) {
            beforeWrite.run();
            if (failWrite) throw new IllegalStateException("write failure");
            writes++;
            data.putAll(changes);
        }
    }

    private DatabaseManager manager(Memory source, Memory target) {
        return new DatabaseManager(FILE, settings -> settings.equals(FILE) ? source : target,
                Logger.getAnonymousLogger(), () -> 60L);
    }

    @Test void loginWaitsForTheStoredValueAndSkipsCleanWrites() {
        Memory store = new Memory();
        CompletableFuture<Void> release = new CompletableFuture<>();
        store.beforeRead = release::join;
        DatabaseManager db = manager(store, new Memory());
        UUID id = UUID.randomUUID();
        try {
            var load = db.loadOnline(id);
            assertNull(db.cachedStatus(id));
            assertFalse(db.setPlayerPhantomsStatus(id, false));
            var change = load.thenApply(loaded -> db.setPlayerPhantomsStatus(id, false));
            release.complete(null);
            assertTrue(change.join());
            assertTrue(db.whenStored(id).join());
            assertEquals(false, store.data.get(id));
            assertEquals(false, db.cachedStatus(id));
            db.saveAllData();
        } finally {
            release.complete(null);
            db.closeConnection();
        }
        assertEquals(1, store.writes);
    }

    @Test void failedReadNeverBecomesADefaultOrASave() {
        Memory store = new Memory();
        UUID id = UUID.randomUUID();
        store.data.put(id, false);
        store.failRead = true;
        DatabaseManager db = manager(store, new Memory());
        try {
            assertThrows(CompletionException.class, () -> db.loadOnline(id).join());
            assertNull(db.cachedStatus(id));
            db.saveAllData();
            store.failRead = false;
            assertFalse(db.loadOnline(id).join());
        } finally { db.closeConnection(); }
        assertEquals(0, store.writes);
    }

    @Test void failedWriteIsReportedAndLatestPreferenceSurvivesRetry() {
        Memory store = new Memory();
        store.failWrite = true;
        DatabaseManager db = manager(store, new Memory());
        UUID id = UUID.randomUUID();
        try {
            assertThrows(CompletionException.class, () -> db.setPlayerPhantomsStatusAsync(id, false).join());
            assertTrue(store.data.isEmpty());
            store.failWrite = false;
            assertTrue(db.whenStored(id).join());
            assertEquals(false, store.data.get(id));
        } finally { db.closeConnection(); }
    }

    @Test void laterChangesSurviveAnInFlightWriteAndOfflineBatchUsesOneFlush() {
        Memory store = new Memory();
        CompletableFuture<Void> started = new CompletableFuture<>(), release = new CompletableFuture<>();
        store.beforeWrite = () -> {
            started.complete(null);
            release.join();
        };
        UUID id = UUID.randomUUID(), other = UUID.randomUUID();
        DatabaseManager db = manager(store, new Memory());
        try {
            var first = db.setPlayerPhantomsStatusAsync(id, false);
            started.orTimeout(5, TimeUnit.SECONDS).join();
            var batch = db.setOfflineBatch(List.of(id, other), true);
            release.complete(null);
            assertFalse(first.join());
            assertTrue(batch.stream().allMatch(CompletableFuture::join));
            assertEquals(Map.of(id, true, other, true), store.data);
            assertEquals(2, store.writes);
        } finally {
            release.complete(null);
            db.closeConnection();
        }
    }

    @Test void normalSwitchUsesDestinationAndMigrationIncludesOfflineRecords() {
        Memory src = new Memory(), dst = new Memory();
        UUID offline = UUID.randomUUID(), online = UUID.randomUUID(), existing = UUID.randomUUID();
        src.data.putAll(Map.of(offline, false, online, true));
        dst.data.putAll(Map.of(online, false, existing, true));
        DatabaseManager db = manager(src, dst);
        try {
            assertTrue(db.loadOnline(online).join());
            assertEquals(0, db.switchTo(SQL, false).join().migrated());
            assertNull(db.cachedStatus(online));
            assertFalse(db.loadOnline(online).join());
            assertFalse(dst.data.containsKey(offline));
            db.switchTo(FILE, false).join();
            dst.failWrite = true;
            assertThrows(CompletionException.class, () -> db.switchTo(SQL, true).join());
            assertTrue(db.loadOnline(online).join());
            dst.failWrite = false;
            assertEquals(2, db.switchTo(SQL, true).join().migrated());
            assertEquals(Map.of(offline, false, online, true, existing, true), dst.data);
        } finally { db.closeConnection(); }
    }

    @Test void flatFileReadsLegacyYamlAndOnlyReplacesChangedFiles() throws Exception {
        UUID player = UUID.randomUUID(), other = UUID.randomUUID();
        Path file = dir.resolve("playerdata.yml");
        Files.writeString(file, player + ": false\n");
        var handler = new FlatFileDatabaseHandler(file);
        handler.connect();
        assertFalse(handler.loadPlayerData(player));
        assertTrue(handler.loadPlayerData(other));
        var modified = Files.getLastModifiedTime(file);
        handler.savePlayerData(player, false);
        assertEquals(modified, Files.getLastModifiedTime(file));
        handler.savePlayerData(other, true);
        FlatFileDatabaseHandler reopened = new FlatFileDatabaseHandler(file);
        reopened.connect();
        assertEquals(Map.of(player, false, other, true), reopened.readAll());
        Files.writeString(file, "bad: [");
        assertThrows(IllegalStateException.class, reopened::connect);
    }

    @Test void parsesBothSqlBackendsAndRejectsBadPortsAndPrefixes() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(Path.of("src/main/resources/config.yml").toFile());
        for (String type : List.of("mysql", "postgresql")) {
            config.set("database.type", type);
            assertEquals(type.equals("mysql") ? 3306 : 5432, DatabaseSettings.from(config).port());
        }
        config.set("database.postgresql.address", "[::1]:55432");
        assertEquals(55432, DatabaseSettings.from(config).port());
        config.set("database.postgresql.address", "localhost:70000");
        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.from(config));
        config.set("database.postgresql.address", "localhost");
        config.set("database.postgresql.prefix", "bad-prefix");
        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.from(config));
    }
}
