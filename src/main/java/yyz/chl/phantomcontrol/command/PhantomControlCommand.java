package yyz.chl.phantomcontrol.command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import yyz.chl.phantomcontrol.util.SchedulerUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import yyz.chl.phantomcontrol.PhantomControl;
import yyz.chl.phantomcontrol.api.PhantomStatusChangeSource;
import yyz.chl.phantomcontrol.manager.ConfigManager;
import yyz.chl.phantomcontrol.manager.GUIManager;
import yyz.chl.phantomcontrol.manager.PhantomManager;
import yyz.chl.phantomcontrol.util.MessageUtil;

public class PhantomControlCommand implements CommandExecutor {
    
    private final PhantomControl plugin;
    private final PhantomManager phantomManager;
    private final ConfigManager configManager;
    private final GUIManager guiManager;
    private final MessageUtil messageUtil;
    private final String registeredMainCommand;
    private final String registeredReloadCommand;
    
    public PhantomControlCommand(PhantomControl plugin, PhantomManager phantomManager, 
                                  ConfigManager configManager, GUIManager guiManager, MessageUtil messageUtil,
                                  String registeredMainCommand, String registeredReloadCommand) {
        this.plugin = plugin;
        this.phantomManager = phantomManager;
        this.configManager = configManager;
        this.guiManager = guiManager;
        this.messageUtil = messageUtil;
        this.registeredMainCommand = registeredMainCommand;
        this.registeredReloadCommand = registeredReloadCommand;
    }
    
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(configManager.getMessage("command.not-player"));
            return true;
        }
        
        Player player = (Player) sender;
        
        if (!player.hasPermission("phantomcontrol.use")) {
            messageUtil.sendMessage(player, configManager.getMessage(player, "command.no-permission"));
            return true;
        }
        
        if (args.length < 1) {
            showHelp(player);
            return true;
        }
        
        String subCommand = args[0].toLowerCase();
        
        switch (subCommand) {
            case "enable":
            case "on":
                changeSelf(player, true);
                break;
            case "disable":
            case "off":
                changeSelf(player, false);
                break;
            case "toggle":
            case "switch":
            case "切换":
                changeSelf(player, null);
                break;
            case "status":
            case "check":
                messageUtil.onResult(player, phantomManager.withLoadedPlayer(player, () -> {
                    boolean status = phantomManager.hasPhantomsEnabled(player);
                    String value = configManager.getMessage(player, status ? "command.status_enabled" : "command.status_disabled");
                    messageUtil.sendMessage(player, configManager.formatMessage(player, "command.status", "%status%", value));
                    return true;
                }), () -> {});
                break;
            case "gui":
            case "menu":
            case "界面":
                messageUtil.onResult(player, phantomManager.withLoadedPlayer(player, () -> {
                    guiManager.openPhantomControlGUI(player);
                    return true;
                }), () -> {});
                break;
            case "admin":
                handleAdminCommand(player, args);
                break;
            case "help":
                showHelp(player);
                break;
            default:
                messageUtil.sendMessage(player, configManager.getMessage("command.usage"));
                break;
        }
        
        return true;
    }
    
    private void handleAdminCommand(Player player, String[] args) {
        if (!player.hasPermission("phantomcontrol.admin")) {
            messageUtil.sendMessage(player, configManager.getMessage(player, "command.no-permission"));
            return;
        }

        if (args.length < 2) {
            String message = configManager.formatMessage(
                    player, "admin.usage", "%maincommand%", registeredMainCommand);
            messageUtil.sendMessage(player, message);
            return;
        }

        String adminSubCommand = args[1].toLowerCase();
        if (adminSubCommand.equals("server")) {
            handleServerCommand(player);
            return;
        }
        if (adminSubCommand.equals("batch")) {
            handleBatchCommand(player, args);
            return;
        }
        if (!adminSubCommand.equals("enable")
                && !adminSubCommand.equals("disable")
                && !adminSubCommand.equals("status")) {
            String invalidMsg = configManager.formatMessage(
                    player, "admin.invalid-subcommand", "%maincommand%", registeredMainCommand);
            messageUtil.sendMessage(player, invalidMsg);
            return;
        }
        if (args.length < 3) {
            String message = configManager.formatMessage(
                    player, "admin.usage", "%maincommand%", registeredMainCommand);
            messageUtil.sendMessage(player, message);
            return;
        }

        String name = args[2];
        resolve(name).whenComplete((target, lookupError) -> {
            if (lookupError != null || target == null) {
                SchedulerUtil.onPlayer(player, () -> {
                    String key = lookupError == null ? "admin.player-not-found" : "command.storage-error";
                    messageUtil.sendMessage(player, configManager.formatMessage(player, key, "%player%", name));
                    return true;
                });
                return;
            }
            Player online = Bukkit.getPlayer(target);
            if (adminSubCommand.equals("status")) {
                var query = plugin.getDatabaseManager().getPlayerPhantomsStatusAsync(target);
                var report = query.thenCompose(status -> SchedulerUtil.onPlayer(player, () -> {
                    String value = configManager.getMessage(player, status ? "admin.status-enabled" : "admin.status-disabled");
                    String text = configManager.formatMessage(player, "admin.status", "%player%", name, "%status%", value);
                    if (online == null) text += " " + configManager.getMessage(player, "admin.status-offline");
                    messageUtil.sendMessage(player, text);
                    return true;
                }));
                messageUtil.onResult(player, report, () -> {});
            } else {
                boolean enabled = adminSubCommand.equals("enable");
                var change = online == null ? plugin.getDatabaseManager().setPlayerPhantomsStatusAsync(target, enabled)
                        : changeOnline(online, enabled);
                messageUtil.onResult(player, change, () -> messageUtil.sendMessage(player, configManager.formatMessage(
                        player, enabled ? "admin.enable-success" : "admin.disable-success", "%player%", name)));
            }
        });
    }

    private CompletableFuture<UUID> resolve(String name) {
        Player online = Bukkit.getPlayer(name);
        if (online != null) return CompletableFuture.completedFuture(online.getUniqueId());
        var result = new CompletableFuture<UUID>();
        Bukkit.getAsyncScheduler().runNow(plugin, task -> {
            try {
                OfflinePlayer target = Bukkit.getOfflinePlayer(name);
                result.complete(target.hasPlayedBefore() || target.isOnline() ? target.getUniqueId() : null);
            } catch (RuntimeException e) {
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    private void changeSelf(Player player, Boolean value) {
        messageUtil.onResult(player, messageUtil.changePlayer(phantomManager, player, value,
                PhantomStatusChangeSource.COMMAND), () -> {});
    }

    private CompletableFuture<Boolean> changeOnline(Player player, boolean value) {
        return messageUtil.changePlayer(phantomManager, player, value, PhantomStatusChangeSource.ADMIN_COMMAND);
    }

    private void showHelp(Player player) {
        String mainCommand = registeredMainCommand;
        String reloadCommand = registeredReloadCommand;
        
        messageUtil.sendMessage(player,
            configManager.getMessage(player, "help.header") + "\n"
            + configManager.formatMessage(player, "help.enable", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.disable", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.toggle", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.status", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.gui", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.admin", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.batch", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.server", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.help", "%maincommand%", mainCommand) + "\n"
            + configManager.formatMessage(player, "help.reload", "%maincommand%", mainCommand, "%reloadcommand%", reloadCommand)
        );
    }
    
    private void handleBatchCommand(Player player, String[] args) {
        if (args.length < 4) {
            String batchUsage = configManager.formatMessage(
                    player, "admin.batch-usage", "%maincommand%", registeredMainCommand);
            messageUtil.sendMessage(player, batchUsage);
            return;
        }

        String batchSubCommand = args[2].toLowerCase();
        if (!batchSubCommand.equals("enable") && !batchSubCommand.equals("disable")) {
            String batchInvalid = configManager.formatMessage(
                    player, "admin.batch-invalid-subcommand", "%maincommand%", registeredMainCommand);
            messageUtil.sendMessage(player, batchInvalid);
            return;
        }

        boolean enabled = batchSubCommand.equals("enable");
        List<CompletableFuture<UUID>> targets = new ArrayList<>();
        for (int i = 3; i < args.length; i++) targets.add(resolve(args[i]).exceptionally(error -> null));
        CompletableFuture.allOf(targets.toArray(CompletableFuture[]::new)).thenCompose(unused -> {
            List<CompletableFuture<Boolean>> changes = new ArrayList<>();
            List<UUID> offline = new ArrayList<>();
            for (var target : targets) {
                UUID id = target.join();
                if (id == null) {
                    changes.add(CompletableFuture.completedFuture(false));
                    continue;
                }
                Player online = Bukkit.getPlayer(id);
                if (online == null) offline.add(id);
                else changes.add(changeOnline(online, enabled).exceptionally(error -> false));
            }
            changes.addAll(plugin.getDatabaseManager().setOfflineBatch(offline, enabled));
            return CompletableFuture.allOf(changes.toArray(CompletableFuture[]::new))
                    .thenApply(done -> changes.stream().filter(CompletableFuture::join).count());
        }).thenAccept(success -> SchedulerUtil.onPlayer(player, () -> {
            String action = configManager.getMessage(player, enabled ? "command.status_enabled" : "command.status_disabled");
            messageUtil.sendMessage(player, configManager.formatMessage(player, "admin.batch-success",
                    "%action%", action, "%success%", Long.toString(success),
                    "%fail%", Long.toString(targets.size() - success)));
            return true;
        }));
    }

    private void handleServerCommand(Player player) {
        int loading = 0;
        int enabledCount = 0;
        int disabledCount = 0;
        
        for (Player onlinePlayer : org.bukkit.Bukkit.getOnlinePlayers()) {
            Boolean status = plugin.getDatabaseManager().cachedStatus(onlinePlayer.getUniqueId());
            if (status == null) {
                loading++;
            } else if (status) {
                enabledCount++;
            } else {
                disabledCount++;
            }
        }
        
        int totalPlayers = enabledCount + disabledCount + loading;
        double enabledPercentage = totalPlayers > 0 ? (double) enabledCount / totalPlayers * 100 : 0;
        double disabledPercentage = totalPlayers > 0 ? (double) disabledCount / totalPlayers * 100 : 0;
        
        messageUtil.sendMessage(player, configManager.getMessage(player, "admin.server-status-header"));
        messageUtil.sendMessage(player, configManager.formatMessage(player, "admin.server-status-total", "%count%", String.valueOf(totalPlayers)));
        messageUtil.sendMessage(player, configManager.formatMessage(player, "admin.server-status-enabled", 
            "%count%", String.valueOf(enabledCount), 
            "%percentage%", String.format("%.1f", enabledPercentage)));
        messageUtil.sendMessage(player, configManager.formatMessage(player, "admin.server-status-disabled", 
            "%count%", String.valueOf(disabledCount), 
            "%percentage%", String.format("%.1f", disabledPercentage)));
        
        if (loading > 0) messageUtil.sendMessage(player, configManager.formatMessage(player,
                "admin.server-status-loading", "%count%", Integer.toString(loading)));

        if (configManager.isDebugEnabled()) {
            plugin.getLogger().info("管理员 " + player.getName() + " 查看服务器幻翼状态: 总在线 " + totalPlayers + " 人, 启用 " + enabledCount + " 人, 禁用 " + disabledCount + " 人");
        }
    }

}
