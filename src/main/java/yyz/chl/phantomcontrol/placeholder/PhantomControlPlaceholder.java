package yyz.chl.phantomcontrol.placeholder;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import yyz.chl.phantomcontrol.PhantomControl;
import yyz.chl.phantomcontrol.manager.ConfigManager;

public class PhantomControlPlaceholder extends PlaceholderExpansion {

    private final PhantomControl plugin;
    private final ConfigManager configManager;

    public PhantomControlPlaceholder(PhantomControl plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    @Override
    public String getIdentifier() {
        return "phantomcontrol";
    }

    @Override
    public String getAuthor() {
        return "CHL_chun";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean canRegister() {
        return true;
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, String identifier) {
        if (player == null) {
            return "";
        }

        Boolean status = plugin.getDatabaseManager().cachedStatus(player.getUniqueId());
        switch (identifier.toLowerCase()) {
            case "enabled":
                return status == null ? "" : status.toString();
            case "status":
                if (status == null) return configManager.getMessage(player, "command.status-loading", "Loading");
                return status
                    ? configManager.getMessage(player, "command.status_enabled", "Enabled") 
                    : configManager.getMessage(player, "command.status_disabled", "Disabled");
            default:
                return null;
        }
    }
}
