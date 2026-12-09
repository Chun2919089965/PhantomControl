package yyz.chl.phantomcontrol.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import yyz.chl.phantomcontrol.PhantomControl;
import yyz.chl.phantomcontrol.manager.ConfigManager;

import java.util.logging.Level;

public class ReloadCommand implements CommandExecutor {
    
    private final PhantomControl plugin;
    private final ConfigManager configManager;
    
    public ReloadCommand(PhantomControl plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }
    
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("phantomcontrol.reload")) {
            sender.sendMessage(configManager.getMessage("reload-command.no-permission"));
            return true;
        }
        
        boolean migrate = args.length == 1 && args[0].equalsIgnoreCase("migrate");
        if (args.length > 0 && !migrate) {
            sender.sendMessage("/" + label + " [migrate]");
            return true;
        }
        plugin.reloadAllAsync(migrate).whenComplete((result, error) -> {
            Runnable report = () -> {
                if (error != null) {
                    Throwable cause = error;
                    while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
                        cause = cause.getCause();
                    }
                    sender.sendMessage(configManager.formatMessage("reload-command.error", "%error%", cause.toString()));
                    plugin.getLogger().log(Level.WARNING, "Reload failed", cause);
                    return;
                }
                sender.sendMessage(configManager.getMessage("reload-command.success"));
                if (migrate) sender.sendMessage(configManager.formatMessage("reload-command.migrated",
                        "%count%", Integer.toString(result.migrated())));
                if (result.commandsRequireRestart()) sender.sendMessage(configManager.getMessage("reload-command.commands-restart-required"));
            };
            if (sender instanceof org.bukkit.entity.Player player) {
                yyz.chl.phantomcontrol.util.SchedulerUtil.onPlayer(player, () -> { report.run(); return true; });
            } else {
                plugin.getServer().getGlobalRegionScheduler().execute(plugin, report);
            }
        });
        return true;
    }
}
