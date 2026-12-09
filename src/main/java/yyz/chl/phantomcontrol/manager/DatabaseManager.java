package yyz.chl.phantomcontrol.manager;

import org.bukkit.entity.Player;
import yyz.chl.phantomcontrol.PhantomControl;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** One worker owns storage I/O. The monitor protects cache state and never waits for I/O. */
public class DatabaseManager {
    private static final class Session {
        Boolean value;
        CompletableFuture<Boolean> loading;
    }

    private record Pending(boolean value, CompletableFuture<Boolean> saved) {}
    private record OfflineValue(boolean value, long time) {}
    public record SwitchResult(boolean changed, int migrated) {}

    private final Map<UUID, Session> online = new HashMap<>();
    private final Map<UUID, OfflineValue> offline = new HashMap<>();
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final Function<DatabaseSettings, DatabaseHandler> factory;
    private final Logger log;
    private final Supplier<Long> timeoutMinutes;
    private DatabaseSettings settings;
    private DatabaseHandler handler;
    private volatile java.util.function.Consumer<UUID> onLoaded = id -> {};
    private boolean switching;
    private boolean closed;
    private boolean flushQueued;

    public DatabaseManager(PhantomControl plugin, ConfigManager config) {
        this(config.databaseSettings(), settings -> settings.type().equals("flatfile")
                ? new FlatFileDatabaseHandler(plugin.getDataFolder().toPath().resolve("playerdata.yml"))
                : new SqlDatabaseHandler(settings), plugin.getLogger(),
                () -> config.getLong("database.cache-timeout-minutes", 60));
    }

    DatabaseManager(DatabaseSettings settings, Function<DatabaseSettings, DatabaseHandler> factory,
                    Logger log, Supplier<Long> timeoutMinutes) {
        this.settings = settings;
        this.factory = factory;
        this.log = log;
        this.timeoutMinutes = timeoutMinutes;
        this.handler = open(settings);
        worker.scheduleWithFixedDelay(this::maintain, 30, 30, TimeUnit.SECONDS);
    }

    private DatabaseHandler open(DatabaseSettings target) {
        DatabaseHandler next = factory.apply(target);
        try {
            next.connect();
            next.initialize();
            return next;
        } catch (RuntimeException e) {
            next.closeConnection();
            throw e;
        }
    }

    public void onPlayerLoaded(java.util.function.Consumer<UUID> listener) {
        this.onLoaded = listener;
    }

    private synchronized void maintain() {
        if (closed || switching) return;
        long cutoff = System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(timeoutMinutes.get());
        offline.values().removeIf(entry -> entry.time() <= cutoff);
        saveAllData();
        for (var entry : online.entrySet()) {
            Session session = entry.getValue();
            if (session.value == null && session.loading == null) load(entry.getKey(), session);
        }
    }

    public CompletableFuture<Boolean> loadPlayerData(Player player) {
        return loadOnline(player.getUniqueId());
    }

    synchronized CompletableFuture<Boolean> loadOnline(UUID id) {
        Session session = online.computeIfAbsent(id, unused -> new Session());
        offline.remove(id);
        if (closed || switching) return unavailable();
        return load(id, session);
    }

    synchronized CompletableFuture<Boolean> awaitOnline(UUID id) {
        Session session = online.get(id);
        return closed || switching || session == null ? unavailable() : load(id, session);
    }

    private CompletableFuture<Boolean> load(UUID id, Session session) {
        if (session.value != null) return CompletableFuture.completedFuture(session.value);
        Pending change = pending.get(id);
        if (change != null) {
            session.value = change.value();
            onLoaded.accept(id);
            return CompletableFuture.completedFuture(session.value);
        }
        if (session.loading != null) return session.loading;
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        session.loading = result;
        worker.execute(() -> {
            try {
                boolean value = handler.loadPlayerData(id);
                synchronized (this) {
                    if (online.get(id) != session) throw new IllegalStateException("Player session ended");
                    session.value = value;
                    session.loading = null;
                }
                onLoaded.accept(id);
                result.complete(value);
            } catch (RuntimeException e) {
                synchronized (this) { session.loading = null; }
                result.completeExceptionally(e);
                log.log(Level.WARNING, "Cannot load player " + id, e);
            }
        });
        return result;
    }

    public synchronized void savePlayerData(Player player) {
        online.remove(player.getUniqueId());
    }

    public synchronized Boolean cachedStatus(UUID id) {
        Session session = online.get(id);
        return switching || session == null ? null : session.value;
    }

    public boolean getPlayerPhantomsStatus(UUID id) {
        return Boolean.TRUE.equals(cachedStatus(id));
    }

    public synchronized CompletableFuture<Boolean> getPlayerPhantomsStatusAsync(UUID id) {
        if (closed || switching) return unavailable();
        Session session = online.get(id);
        if (session != null) return load(id, session);
        Pending change = pending.get(id);
        if (change != null) return CompletableFuture.completedFuture(change.value());
        OfflineValue cached = offline.get(id);
        if (cached != null && System.currentTimeMillis() - cached.time() < TimeUnit.MINUTES.toMillis(timeoutMinutes.get())) {
            return CompletableFuture.completedFuture(cached.value());
        }
        return CompletableFuture.supplyAsync(() -> {
            boolean value = handler.loadPlayerData(id);
            synchronized (this) {
                if (!online.containsKey(id) && !pending.containsKey(id)) {
                    offline.put(id, new OfflineValue(value, System.currentTimeMillis()));
                }
            }
            return value;
        }, worker);
    }

    public synchronized boolean setPlayerPhantomsStatus(UUID id, boolean value) {
        Session session = online.get(id);
        if (closed || switching || session == null || session.value == null) return false;
        if (session.value != value) {
            session.value = value;
            queueWrite(id, value);
        }
        return true;
    }

    public synchronized CompletableFuture<Boolean> whenStored(UUID id) {
        Pending change = pending.get(id);
        if (change == null) return CompletableFuture.completedFuture(true);
        if (change.saved().isCompletedExceptionally()) return queueWrite(id, change.value());
        return change.saved();
    }

    public synchronized CompletableFuture<Boolean> setPlayerPhantomsStatusAsync(UUID id, boolean value) {
        if (closed || switching || online.containsKey(id)) return unavailable();
        return queueWrite(id, value);
    }

    public synchronized List<CompletableFuture<Boolean>> setOfflineBatch(List<UUID> ids, boolean value) {
        List<CompletableFuture<Boolean>> results = new ArrayList<>(ids.size());
        for (UUID id : ids) results.add(setPlayerPhantomsStatusAsync(id, value).exceptionally(error -> false));
        return results;
    }

    private CompletableFuture<Boolean> queueWrite(UUID id, boolean value) {
        Pending previous = pending.get(id);
        if (previous != null && previous.value() == value && !previous.saved().isDone()) return previous.saved();
        Pending next = new Pending(value, new CompletableFuture<>());
        pending.put(id, next);
        offline.remove(id);
        if (previous != null && !previous.saved().isDone() && previous.value() != value) {
            previous.saved().complete(false);
        }
        saveAllData();
        return next.saved();
    }

    public synchronized void saveAllData() {
        if (closed || switching || flushQueued || pending.isEmpty()) return;
        flushQueued = true;
        worker.execute(() -> {
            synchronized (this) { flushQueued = false; }
            try {
                flush();
            } catch (RuntimeException e) {
                log.log(Level.WARNING, "Player changes retained for retry", e);
            }
        });
    }

    private void flush() {
        Map<UUID, Pending> snapshot;
        synchronized (this) { snapshot = Map.copyOf(pending); }
        if (snapshot.isEmpty()) return;
        Map<UUID, Boolean> values = new HashMap<>();
        snapshot.forEach((id, change) -> values.put(id, change.value()));
        try {
            handler.saveAllData(values);
        } catch (RuntimeException e) {
            snapshot.values().forEach(change -> change.saved().completeExceptionally(e));
            throw e;
        }
        synchronized (this) {
            snapshot.forEach((id, change) -> pending.remove(id, change));
        }
        snapshot.values().forEach(change -> change.saved().complete(true));
    }

    synchronized CompletableFuture<SwitchResult> switchTo(DatabaseSettings target, boolean migrate) {
        if (closed || switching) return unavailable();
        if (settings.equals(target)) {
            if (migrate) return CompletableFuture.failedFuture(new IllegalArgumentException("Source and destination are identical"));
            return CompletableFuture.completedFuture(new SwitchResult(false, 0));
        }
        switching = true;
        return CompletableFuture.supplyAsync(() -> {
            try {
                flush();
                DatabaseHandler next = open(target);
                int count = 0;
                try {
                    if (migrate) {
                        Map<UUID, Boolean> all = handler.readAll();
                        count = all.size();
                        try {
                            next.saveAllData(all);
                        } catch (RuntimeException e) {
                            throw new IllegalStateException("Migration: read " + count
                                    + ", committed 0, failed " + count, e);
                        }
                    }
                } catch (RuntimeException e) {
                    next.closeConnection();
                    throw e;
                }
                DatabaseHandler old = handler;
                synchronized (this) {
                    handler = next;
                    settings = target;
                    online.replaceAll((id, session) -> new Session());
                    offline.clear();
                }
                try {
                    old.closeConnection();
                } catch (RuntimeException e) {
                    log.log(Level.WARNING, "Destination active, previous connection failed to close", e);
                }
                return new SwitchResult(true, count);
            } finally {
                synchronized (this) { switching = false; }
            }
        }, worker);
    }

    public CompletableFuture<SwitchResult> reloadDatabase(ConfigManager config, boolean migrate) {
        return switchTo(config.databaseSettings(), migrate);
    }

    private static <T> CompletableFuture<T> unavailable() {
        return CompletableFuture.failedFuture(new IllegalStateException("Player or storage changed, retry the operation"));
    }

    public void closeConnection() {
        CompletableFuture<Void> drained;
        synchronized (this) {
            if (closed) return;
            closed = true;
            drained = CompletableFuture.runAsync(() -> {
                try { flush(); }
                finally { handler.closeConnection(); }
            }, worker);
            worker.shutdown();
        }
        drained.join();
    }
}
