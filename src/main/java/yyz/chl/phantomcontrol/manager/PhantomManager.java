package yyz.chl.phantomcontrol.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import yyz.chl.phantomcontrol.PhantomControl;
import yyz.chl.phantomcontrol.api.PhantomStatusChangeSource;
import yyz.chl.phantomcontrol.event.PhantomStatusChangeEvent;
import yyz.chl.phantomcontrol.event.PhantomStatusPreChangeEvent;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import yyz.chl.phantomcontrol.util.SchedulerUtil;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;

public class PhantomManager {

    private final Map<UUID, CompletableFuture<?>> actions = new HashMap<>();
    private final DatabaseManager databaseManager;
    private final ConfigManager configManager;
    private final PhantomControl plugin;

    private volatile boolean worldWhitelistEnabled;
    private volatile boolean worldBlacklistEnabled;
    private volatile List<String> worldWhitelist;
    private volatile List<String> worldBlacklist;

    public PhantomManager(PhantomControl plugin, DatabaseManager databaseManager, ConfigManager configManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.configManager = configManager;
        refreshWorldConfig();
    }

    public void reloadConfig() {
        refreshWorldConfig();
    }

    private void refreshWorldConfig() {
        this.worldWhitelistEnabled = configManager.getBoolean("whitelist.world-whitelist-enabled");
        this.worldBlacklistEnabled = configManager.getBoolean("whitelist.world-blacklist-enabled");
        this.worldWhitelist = configManager.getStringList("whitelist.world-whitelist");
        this.worldBlacklist = configManager.getStringList("whitelist.world-blacklist");
    }

    public boolean enablePhantoms(Player player) {
        return setPhantomsEnabled(player, true, PhantomStatusChangeSource.PLUGIN);
    }

    public boolean enablePhantoms(Player player, PhantomStatusChangeSource source) {
        return setPhantomsEnabled(player, true, source);
    }

    public boolean canDisablePhantoms(Player player) {
        return player.hasPermission("phantomcontrol.use");
    }

    public boolean disablePhantoms(Player player) {
        return setPhantomsEnabled(player, false, PhantomStatusChangeSource.PLUGIN);
    }

    public boolean disablePhantoms(Player player, PhantomStatusChangeSource source) {
        return setPhantomsEnabled(player, false, source);
    }

    public boolean setPhantomsEnabled(Player player, boolean enabled, PhantomStatusChangeSource source) {
        if (source == null) {
            source = PhantomStatusChangeSource.PLUGIN;
        }

        if (!enabled && !canDisablePhantoms(player)) {
            return false;
        }

        UUID playerId = player.getUniqueId();
        Boolean oldEnabled = databaseManager.cachedStatus(playerId);
        if (oldEnabled == null) return false;
        if (oldEnabled == enabled) {
            return true;
        }

        PhantomStatusPreChangeEvent preChangeEvent = new PhantomStatusPreChangeEvent(player, oldEnabled, enabled, source);
        Bukkit.getPluginManager().callEvent(preChangeEvent);
        if (preChangeEvent.isCancelled()) {
            return false;
        }

        if (!databaseManager.setPlayerPhantomsStatus(playerId, enabled)) return false;
        Bukkit.getPluginManager().callEvent(new PhantomStatusChangeEvent(player, oldEnabled, enabled, source));

        if (configManager.isDebugEnabled()) {
            plugin.getLogger().info("Updated phantom status for " + player.getName() + " (" + playerId + ") to "
                    + (enabled ? "enabled" : "disabled") + " via " + source);
        }

        return true;
    }

    public <T> CompletableFuture<T> withLoadedPlayer(Player player, Supplier<T> action) {
        UUID id = player.getUniqueId();
        synchronized (actions) {
            CompletableFuture<?> previous = actions.getOrDefault(id, CompletableFuture.completedFuture(null));
            var next = previous.handle((done, error) -> true)
                    .thenCompose(done -> databaseManager.awaitOnline(id))
                    .thenCompose(value -> SchedulerUtil.onPlayer(player, () -> {
                        if (databaseManager.cachedStatus(id) == null) throw new IllegalStateException("Storage changed");
                        return action.get();
                    }));
            actions.put(id, next);
            next.whenComplete((done, error) -> {
                synchronized (actions) { actions.remove(id, next); }
            });
            return next;
        }
    }

    public CompletableFuture<Boolean> changeAsync(Player player, boolean requested, PhantomStatusChangeSource source) {
        return withLoadedPlayer(player, () -> changeAndSave(player, requested, source)).thenCompose(saved -> saved);
    }

    public CompletableFuture<Boolean> changeAndSave(Player player, boolean value, PhantomStatusChangeSource source) {
        if (!setPhantomsEnabled(player, value, source)) return CompletableFuture.completedFuture(false);
        return databaseManager.whenStored(player.getUniqueId());
    }

    public boolean hasPhantomsEnabled(Player player) {
        UUID playerId = player.getUniqueId();
        return databaseManager.getPlayerPhantomsStatus(playerId);
    }

    public void applyPhantomSettings(Player player) {
        if (!isWorldAllowed(player.getWorld().getName())) {
            return;
        }

        if (!canDisablePhantoms(player) && !hasPhantomsEnabled(player)) {
            enablePhantoms(player, PhantomStatusChangeSource.PERMISSION_ENFORCE);
        }
    }

    public boolean isWorldAllowed(String worldName) {
        if (worldWhitelistEnabled && !worldWhitelist.isEmpty() && !worldWhitelist.contains(worldName)) {
            return false;
        }

        return !worldBlacklistEnabled || worldBlacklist.isEmpty() || !worldBlacklist.contains(worldName);
    }

    public void shutdown() {
    }
}
