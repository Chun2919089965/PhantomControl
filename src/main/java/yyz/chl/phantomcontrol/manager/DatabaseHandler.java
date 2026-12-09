package yyz.chl.phantomcontrol.manager;

import java.util.Map;
import java.util.UUID;

public interface DatabaseHandler {
    
    void connect();
    
    void initialize();

    Map<UUID, Boolean> readAll();
    
    boolean loadPlayerData(UUID playerId);
    
    default void savePlayerData(UUID playerId, boolean phantomsEnabled) {
        saveAllData(Map.of(playerId, phantomsEnabled));
    }
    
    void saveAllData(Map<UUID, Boolean> playerDataMap);
    
    void closeConnection();
}
