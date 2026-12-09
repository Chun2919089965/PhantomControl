package yyz.chl.phantomcontrol.api;

import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface PhantomControlAPI {

    /**
     * Returns the cached status for an online player. Returns false while the preference is loading.
     */
    boolean arePhantomsEnabled(Player player);

    /**
     * Loads a player status without blocking the caller thread.
     */
    CompletableFuture<Boolean> arePhantomsEnabled(UUID playerId);

    /**
     * Call on the player's owning thread. Returns false if data is loading or the change is blocked.
     * A successful change is queued for persistence.
     */
    boolean setPhantomsEnabled(Player player, boolean enabled);

    /**
     * Changes an online player's status and marks the source for listeners.
     */
    boolean setPhantomsEnabled(Player player, boolean enabled, PhantomStatusChangeSource source);

    /**
     * Waits for online data and schedules online changes on the player's owning thread.
     * Completes after storage confirms the write, or exceptionally on a storage error.
     */
    CompletableFuture<Boolean> setPhantomsEnabled(UUID playerId, boolean enabled);

    boolean enablePhantoms(Player player);

    boolean disablePhantoms(Player player);

    boolean canDisablePhantoms(Player player);

    boolean isWorldControlled(World world);
}
