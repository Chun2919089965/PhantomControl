package yyz.chl.phantomcontrol.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import yyz.chl.phantomcontrol.api.PhantomStatusChangeSource;
import yyz.chl.phantomcontrol.manager.GUIManager;
import yyz.chl.phantomcontrol.manager.PhantomManager;
import yyz.chl.phantomcontrol.util.MessageUtil;

public class GUIListener implements Listener {
    
    private final GUIManager guiManager;
    private final PhantomManager phantomManager;
    private final MessageUtil messageUtil;
    
    public GUIListener(GUIManager guiManager, PhantomManager phantomManager, MessageUtil messageUtil) {
        this.guiManager = guiManager;
        this.phantomManager = phantomManager;
        this.messageUtil = messageUtil;
    }
    
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        
        Player player = (Player) event.getWhoClicked();
        
        if (!guiManager.isPhantomControlInventory(event.getInventory())) return;
        
        event.setCancelled(true);
        
        int slot = event.getRawSlot();
        
        Boolean requested = null;
        if (slot == GUIManager.SLOT_ENABLE) requested = true;
        else if (slot == GUIManager.SLOT_DISABLE) requested = false;
        else if (slot != GUIManager.SLOT_STATUS) return;

        messageUtil.onResult(player, messageUtil.changePlayer(phantomManager, player, requested,
                PhantomStatusChangeSource.GUI), () -> guiManager.updateGUI(player));
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;
        
        Player player = (Player) event.getPlayer();
        guiManager.handleInventoryClose(player);
    }
}
