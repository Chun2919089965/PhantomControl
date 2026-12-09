package yyz.chl.phantomcontrol.manager;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** JDBC operations run on the storage worker. Both dialects preserve the existing MySQL schema. */
final class SqlDatabaseHandler implements DatabaseHandler {
    private final DatabaseSettings settings;
    private final boolean postgres;
    private final String table;
    private HikariDataSource pool;

    SqlDatabaseHandler(DatabaseSettings settings) {
        this.settings = settings;
        postgres = settings.type().equals("postgresql");
        String quote = postgres ? "\"" : "`";
        table = quote + settings.prefix() + "playerdata" + quote;
    }

    public void connect() {
        HikariConfig config = new HikariConfig();
        config.setDataSourceClassName(postgres ? "org.postgresql.ds.PGSimpleDataSource"
                : "com.mysql.cj.jdbc.MysqlDataSource");
        config.addDataSourceProperty("serverName", settings.host());
        config.addDataSourceProperty("portNumber", settings.port());
        config.addDataSourceProperty("databaseName", settings.database());
        if (postgres) {
            config.addDataSourceProperty("sslMode", settings.sslmode());
            config.addDataSourceProperty("socketTimeout", 30);
        } else {
            config.addDataSourceProperty("useSSL", false);
            config.addDataSourceProperty("socketTimeout", 30000);
        }
        config.setUsername(settings.username());
        config.setPassword(settings.password());
        config.setMaximumPoolSize(2);
        config.setMinimumIdle(0);
        config.setConnectionTimeout(5000);
        pool = new HikariDataSource(config);
    }

    public void initialize() {
        String idType = postgres ? "UUID" : "VARCHAR(36)";
        String timestamp = postgres ? "TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP"
                : "TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP";
        String sql = "CREATE TABLE IF NOT EXISTS " + table + " (player_id " + idType
                + " PRIMARY KEY, phantoms_enabled BOOLEAN NOT NULL DEFAULT TRUE, last_updated " + timestamp + ")";
        try (Connection conn = pool.getConnection(); Statement st = conn.createStatement()) {
            st.executeUpdate(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot initialize " + table, e);
        }
    }

    public boolean loadPlayerData(UUID id) {
        try (Connection conn = pool.getConnection(); PreparedStatement st = conn.prepareStatement(
                "SELECT phantoms_enabled FROM " + table + " WHERE player_id = ?")) {
            bindId(st, id);
            try (ResultSet rows = st.executeQuery()) {
                return !rows.next() || rows.getBoolean(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot read player " + id, e);
        }
    }

    public Map<UUID, Boolean> readAll() {
        Map<UUID, Boolean> result = new HashMap<>();
        try (Connection conn = pool.getConnection(); Statement st = conn.createStatement();
             ResultSet rows = st.executeQuery("SELECT player_id, phantoms_enabled FROM " + table)) {
            while (rows.next()) result.put(UUID.fromString(rows.getString(1)), rows.getBoolean(2));
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot export " + table, e);
        }
    }

    public void saveAllData(Map<UUID, Boolean> changes) {
        if (changes.isEmpty()) return;
        String conflict = postgres ? "ON CONFLICT (player_id) DO UPDATE SET phantoms_enabled = EXCLUDED.phantoms_enabled, last_updated = CURRENT_TIMESTAMP"
                : "ON DUPLICATE KEY UPDATE phantoms_enabled = VALUES(phantoms_enabled)";
        String sql = "INSERT INTO " + table + " (player_id, phantoms_enabled) VALUES (?, ?) " + conflict;
        try (Connection conn = pool.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement st = conn.prepareStatement(sql)) {
                int batch = 0;
                for (var entry : changes.entrySet()) {
                    bindId(st, entry.getKey());
                    st.setBoolean(2, entry.getValue());
                    st.addBatch();
                    if (++batch == 500) {
                        st.executeBatch();
                        batch = 0;
                    }
                }
                if (batch > 0) st.executeBatch();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot commit " + changes.size() + " player records to " + table, e);
        }
    }

    private void bindId(PreparedStatement st, UUID id) throws SQLException {
        if (postgres) st.setObject(1, id);
        else st.setString(1, id.toString());
    }

    public void closeConnection() {
        if (pool != null) pool.close();
    }
}
