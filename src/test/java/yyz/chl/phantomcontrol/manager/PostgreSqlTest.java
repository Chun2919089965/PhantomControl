package yyz.chl.phantomcontrol.manager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "PHANTOM_TEST_PG_PORT", matches = "[0-9]+")
class PostgreSqlTest {
    @TempDir Path dir;

    @Test void nativeUuidUpsertTransactionalBatchesAndFlatFileRoundTrip() throws Exception {
        int port = Integer.parseInt(System.getenv("PHANTOM_TEST_PG_PORT"));
        String prefix = "test_" + UUID.randomUUID().toString().replace("-", "") + "_";
        String table = prefix + "playerdata";
        var settings = new DatabaseSettings("postgresql", "127.0.0.1", port, "postgres",
                "postgres", "test", prefix, "disable");
        var pg = new SqlDatabaseHandler(settings);
        var file = new FlatFileDatabaseHandler(dir.resolve("playerdata.yml"));
        file.connect();
        Map<UUID, Boolean> source = new LinkedHashMap<>();
        for (int i = 0; i < 1001; i++) source.put(UUID.randomUUID(), i % 2 == 0);
        file.saveAllData(source);
        UUID extra = UUID.randomUUID(), conflict = source.keySet().iterator().next();
        pg.connect();
        try (Connection conn = DriverManager.getConnection("jdbc:postgresql://127.0.0.1:" + port + "/postgres", "postgres", "test");
             Statement st = conn.createStatement()) {
            try {
                pg.initialize();
                assertTrue(pg.loadPlayerData(extra));
                pg.saveAllData(Map.of(extra, false, conflict, false));
                pg.saveAllData(file.readAll());
                assertTrue(pg.loadPlayerData(conflict));
                source.put(extra, false);
                assertEquals(source, pg.readAll());
                file.saveAllData(pg.readAll());
                assertEquals(source, file.readAll());

                UUID rejected = UUID.randomUUID();
                st.executeUpdate("ALTER TABLE " + table + " ADD CHECK (player_id <> '" + rejected + "')");
                Map<UUID, Boolean> invalid = new LinkedHashMap<>();
                for (int i = 0; i < 510; i++) invalid.put(UUID.randomUUID(), false);
                invalid.put(rejected, true);
                assertThrows(IllegalStateException.class, () -> pg.saveAllData(invalid));
                assertEquals(source, pg.readAll());
                st.executeUpdate("DROP TABLE " + table);
                assertThrows(IllegalStateException.class, () -> pg.loadPlayerData(extra));
            } finally { st.executeUpdate("DROP TABLE IF EXISTS " + table); }
        } finally { pg.closeConnection(); }
    }
}
