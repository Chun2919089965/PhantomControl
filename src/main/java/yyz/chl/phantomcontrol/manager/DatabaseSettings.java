package yyz.chl.phantomcontrol.manager;

import org.bukkit.configuration.ConfigurationSection;
import java.net.URI;
import java.util.List;
import java.util.Locale;

record DatabaseSettings(String type, String host, int port, String database, String username,
                        String password, String prefix, String sslmode) {
    static DatabaseSettings from(ConfigurationSection config) {
        String type = config.getString("database.type", "flatfile").toLowerCase(Locale.ROOT);
        if (type.equals("flatfile")) {
            return new DatabaseSettings(type, "", 0, "", "", "", "", "");
        }
        boolean postgres = type.equals("postgresql");
        if (!postgres && !type.equals("mysql")) {
            throw new IllegalArgumentException("database.type: flatfile / mysql / postgresql");
        }
        String path = "database." + type + ".";
        String address = required(config, path + "address");
        URI uri = URI.create("tcp://" + address);
        if (uri.getHost() == null || uri.getUserInfo() != null || !uri.getRawPath().isEmpty()
                || uri.getQuery() != null || uri.getFragment() != null || address.endsWith(":")) {
            throw new IllegalArgumentException(path + "address: expected host[:port]");
        }
        int port = uri.getPort();
        if (port == -1) port = postgres ? 5432 : 3306;
        if (port < 1 || port > 65535) throw new IllegalArgumentException(path + "address: invalid port");
        String prefix = config.getString(path + "prefix", "");
        if (!prefix.matches("[A-Za-z0-9_]*") || (postgres && prefix.length() + 10 > 63)) {
            throw new IllegalArgumentException(path + "prefix: invalid SQL identifier");
        }
        String mode = postgres ? config.getString(path + "sslmode", "prefer") : "";
        if (postgres && !List.of("disable","allow","prefer","require","verify-ca","verify-full").contains(mode)) {
            throw new IllegalArgumentException(path + "sslmode: invalid mode");
        }
        return new DatabaseSettings(type, uri.getHost(), port, required(config, path + "database"),
                required(config, path + "username"), required(config, path + "password"), prefix, mode);
    }

    private static String required(ConfigurationSection config, String key) {
        String value = config.getString(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(key + " is required");
        return value;
    }

    @Override
    public String toString() {
        return type + " " + host + ":" + port + "/" + database;
    }
}
