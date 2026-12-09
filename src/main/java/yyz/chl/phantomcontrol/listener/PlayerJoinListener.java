package yyz.chl.phantomcontrol.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import yyz.chl.phantomcontrol.manager.DatabaseManager;

public class PlayerJoinListener implements Listener {
    
    private final DatabaseManager databaseManager;
    
    public PlayerJoinListener(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }
    
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        databaseManager.loadPlayerData(event.getPlayer());
    }
}
