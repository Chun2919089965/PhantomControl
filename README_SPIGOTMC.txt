[SIZE=7][B][CENTER]PhantomControl v2[/CENTER][/B][/SIZE]

PhantomControl is a powerful Minecraft server plugin for managing player phantom spawning, compatible with Folia, Paper, and Spigot servers.

[SIZE=5][B]Background[/B][/SIZE]

In Minecraft, phantoms are hostile mobs that spawn at night and attack players who haven't slept for a long time. Frequent phantom attacks often disrupt normal gameplay, especially for players focused on long-term tasks like building. However, if the server disables all phantoms entirely, it deprives players who need phantoms of their gaming experience.

To balance these two needs — allowing players to choose whether to enable phantoms themselves — I developed this plugin. It allows players to control phantom spawning according to their preferences, while supporting admin global management.

[I]If you have any suggestions or issues, feel free to let me know![/I]

[SIZE=5][B]Features[/B][/SIZE]

[LIST]
[*][B]Phantom Spawning Control[/B]: Allow players to enable or disable their own phantom spawning
[*][B]Admin Commands[/B]: Support admins managing other players' phantom settings, including batch operations
[*][B]Database Support[/B]: Supports FlatFile, MySQL and PostgreSQL storage
[*][B]HikariCP Connection Pool[/B]: Automatic HikariCP loading via Paper Libraries, no manual installation needed
[*][B]Folia Compatible[/B]: Full Folia support with automatic environment detection and optimized scheduling
[*][B]World Whitelist/Blacklist[/B]: Configure specific worlds for phantom control
[*][B]Auto-Save Mechanism[/B]: Periodic auto-save of player data, ensuring data security
[*][B]Config Hot Reload[/B]: Messages, GUI, world rules, and database settings reload without restart; command names and aliases require a server restart
[*][B]Complete Permission System[/B]: Fine-grained permission control
[*][B]Multi-language Support[/B]: Supports Chinese and English, auto-adjusts based on player client language
[*][B]GUI Interface[/B]: Provides graphical control interface for easy player operation
[*][B]PlaceholderAPI Support[/B]: Provides placeholders for other plugins to use
[*][B]Developer API[/B]: Provides custom Event for other plugins to listen for status changes
[*][B]bStats Integration[/B]: Plugin usage statistics, can be enabled/disabled in config
[*][B]Debug Mode[/B]: Configurable detailed log output for troubleshooting
[*][B]Config Validation[/B]: Automatically validates config file integrity, safely disables plugin on config errors
[/LIST]

[SIZE=5][B]Installation[/B][/SIZE]

[LIST=1]
[*]Download the latest version of [B]PhantomControl.jar[/B]
[*]Place the jar file in your server's [B]plugins[/B] folder
[*]Restart the server, the plugin will automatically generate config files
[*]Modify config as needed, then use [B]/phantomcontrolreload[/B] command to reload
[/LIST]

[I]Paper users: The plugin automatically downloads HikariCP and the MySQL and PostgreSQL drivers via Paper Libraries. No manual installation needed.[/I]

[SIZE=5][B]Configuration[/B][/SIZE]

The plugin generates config files at [B]plugins/PhantomControl/config.yml[/B].

[SIZE=4][B]Database Settings[/B][/SIZE]

[CODE]database:
  type: "flatfile" # Database type: flatfile, mysql, postgresql
  auto-save-interval: 300 # Auto-save interval (seconds), 0 = disabled
  cache-timeout-minutes: 60 # Cache expiry (minutes), auto-cleanup and save on timeout
  mysql:
    address: "localhost:3306" # MySQL address
    username: "username" # MySQL username
    password: "password" # MySQL password
    database: "phantom_control" # Database name
    prefix: "phc_" # Table prefix
  postgresql:
    address: "localhost:5432"
    username: "username"
    password: "password"
    database: "phantom_control"
    prefix: "phc_"
    sslmode: "prefer"[/CODE]

Start with the old backend, edit the destination settings, then run [B]/pcr migrate[/B] to transfer all players including offline records. Matching UUIDs use the source value. Destination-only records are retained. Plain [B]/pcr[/B] switches directly to the destination.

[SIZE=4][B]World Whitelist/Blacklist[/B][/SIZE]

[CODE]whitelist:
  world-whitelist-enabled: false # Enable world whitelist
  world-blacklist-enabled: true # Enable world blacklist
  world-whitelist: [] # Whitelist worlds
  world-blacklist: [] # Blacklist worlds[/CODE]

[SIZE=4][B]Message & Language Settings[/B][/SIZE]

[CODE]settings:
  message:
    default-type: "CHAT" # Default message display type: CHAT, ACTION_BAR, TITLE
    show-title-on-change: false # Show title message on status change
    show-actionbar-on-change: false # Show ActionBar message on status change
    language:
      mode: "auto" # Language mode: auto, chinese, english
      default: "messages_en" # Default language file name (without .yml)
  bstats:
    enabled: true # Enable bStats statistics[/CODE]

[SIZE=4][B]GUI Settings[/B][/SIZE]

[CODE]settings:
  gui:
    status-enabled-material: "GREEN_WOOL" # Enabled status block material
    status-disabled-material: "RED_WOOL" # Disabled status block material
    enable-button-material: "LIME_DYE" # Enable button material
    disable-button-material: "RED_DYE" # Disable button material
    info-button-material: "BOOK" # Info button material
    border-material: "GRAY_STAINED_GLASS_PANE" # Border material[/CODE]

[SIZE=4][B]Command Settings[/B][/SIZE]

Command names and aliases are registered at server startup. After changing them, reload applies all other settings and prompts for a server restart.

[CODE]settings:
  commands:
    main-command: "phantomcontrol" # Main command name
    main-aliases: ["pc", "phantom"] # Main command aliases
    reload-command: "phantomcontrolreload" # Reload command name
    reload-aliases: ["pcr", "phreload"] # Reload command aliases[/CODE]

[SIZE=4][B]Debug Mode[/B][/SIZE]

[CODE]settings:
  debug:
    enabled: false # Enable debug mode (shows detailed logs when enabled)[/CODE]

[SIZE=4][B]Message Configuration[/B][/SIZE]

Message configuration has been moved to [B]messages.yml[/B], supports multi-language settings.

[SIZE=5][B]Commands[/B][/SIZE]

Main command aliases: [B]/phantomcontrol[/B], [B]/pc[/B], [B]/phantom[/B]

[SIZE=4][B]Player Commands[/B][/SIZE]

[TABLE]
[TR]
[TH]Command[/TH]
[TH]Description[/TH]
[TH]Permission[/TH]
[/TR]
[TR]
[TD]/phantomcontrol enable (or on)[/TD]
[TD]Enable phantom spawning[/TD]
[TD]None[/TD]
[/TR]
[TR]
[TD]/phantomcontrol disable (or off)[/TD]
[TD]Disable phantom spawning[/TD]
[TD]None[/TD]
[/TR]
[TR]
[TD]/phantomcontrol status (or check)[/TD]
[TD]Check current phantom status[/TD]
[TD]None[/TD]
[/TR]
[TR]
[TD]/phantomcontrol gui (or menu)[/TD]
[TD]Open graphical control interface[/TD]
[TD]None[/TD]
[/TR]
[TR]
[TD]/phantomcontrol help[/TD]
[TD]Show help information[/TD]
[TD]None[/TD]
[/TR]
[/TABLE]

[SIZE=4][B]Admin Commands[/B][/SIZE]

[TABLE]
[TR]
[TH]Command[/TH]
[TH]Description[/TH]
[TH]Permission[/TH]
[/TR]
[TR]
[TD]/phantomcontrol admin enable <player>[/TD]
[TD]Enable phantoms for specified player[/TD]
[TD]phantomcontrol.admin[/TD]
[/TR]
[TR]
[TD]/phantomcontrol admin disable <player>[/TD]
[TD]Disable phantoms for specified player[/TD]
[TD]phantomcontrol.admin[/TD]
[/TR]
[TR]
[TD]/phantomcontrol admin status <player>[/TD]
[TD]Check specified player's phantom status[/TD]
[TD]phantomcontrol.admin[/TD]
[/TR]
[TR]
[TD]/phantomcontrol admin batch enable <player1> <player2> ...[/TD]
[TD]Batch enable phantoms for multiple players[/TD]
[TD]phantomcontrol.admin[/TD]
[/TR]
[TR]
[TD]/phantomcontrol admin batch disable <player1> <player2> ...[/TD]
[TD]Batch disable phantoms for multiple players[/TD]
[TD]phantomcontrol.admin[/TD]
[/TR]
[TR]
[TD]/phantomcontrol admin server[/TD]
[TD]View server phantom settings statistics[/TD]
[TD]phantomcontrol.admin[/TD]
[/TR]
[TR]
[TD]/phantomcontrolreload (or pcr, phreload)[/TD]
[TD]Reload plugin config[/TD]
[TD]phantomcontrol.reload[/TD]
[/TR]
[/TABLE]

[SIZE=5][B]Permissions[/B][/SIZE]

[TABLE]
[TR]
[TH]Permission[/TH]
[TH]Description[/TH]
[TH]Default[/TH]
[/TR]
[TR]
[TD]phantomcontrol.use[/TD]
[TD]Allow usage of basic phantom control commands[/TD]
[TD]All players[/TD]
[/TR]
[TR]
[TD]phantomcontrol.admin[/TD]
[TD]Allow usage of admin commands to manage other players[/TD]
[TD]OP[/TD]
[/TR]
[TR]
[TD]phantomcontrol.reload[/TD]
[TD]Allow reloading plugin config[/TD]
[TD]OP[/TD]
[/TR]
[/TABLE]

[SIZE=5][B]PlaceholderAPI Support[/B][/SIZE]

PhantomControl supports PlaceholderAPI. Note: PlaceholderAPI version 2.11.7+ supports Folia.

[TABLE]
[TR]
[TH]Placeholder[/TH]
[TH]Description[/TH]
[TH]Example Output[/TH]
[/TR]
[TR]
[TD]%phantomcontrol_enabled%[/TD]
[TD]Returns boolean value of whether player's phantoms are enabled[/TD]
[TD][B]true[/B] or [B]false[/B][/TD]
[/TR]
[TR]
[TD]%phantomcontrol_status%[/TD]
[TD]Returns text of player's phantom status[/TD]
[TD][B]Enabled[/B] or [B]Disabled[/B][/TD]
[/TR]
[/TABLE]

[SIZE=5][B]Developer API[/B][/SIZE]

PhantomControl v2 provides a custom Event for other plugins to listen for phantom status changes.

[CODE]import yyz.chl.phantomcontrol.event.PhantomStatusChangeEvent;

@EventHandler
public void onPhantomChange(PhantomStatusChangeEvent event) {
    Player player = event.getPlayer();
    boolean nowEnabled = event.isEnabled();

    getLogger().info(player.getName() + " phantoms: " + (nowEnabled ? "enabled" : "disabled"));
    // Integration logic here
}[/CODE]

[TABLE]
[TR]
[TH]API[/TH]
[TH]Description[/TH]
[/TR]
[TR]
[TD]PhantomStatusChangeEvent[/TD]
[TD]Fired when a player's phantom status changes, contains the player object and current state[/TD]
[/TR]
[/TABLE]

[SIZE=5][B]FAQ[/B][/SIZE]

[B]Q: Which server versions does this plugin support?[/B]
A: The plugin supports Minecraft 1.18+ versions, including Spigot, Paper, and Folia servers.

[B]Q: Why are phantoms still spawning after a player disables them?[/B]
A: Please check:
[LIST=1]
[*]Whether the player's world is in the whitelist/blacklist
[*]Whether the plugin has sufficient permissions
[*]Whether other plugins on the server affect phantom spawning
[/LIST]

[B]Q: How can I view a player's TIME_SINCE_REST statistic?[/B]
A: In-game, press ESC → Statistics, look for "Time Since Last Rest".

[B]Q: Which languages does the plugin support?[/B]
A: The plugin supports Chinese and English, auto-adjusts based on player client language. Can also force a specific language in config.

[B]Q: How do I control bStats statistics?[/B]
A: You can enable/disable bStats in [B]settings.bstats.enabled[/B] in the config file.

[B]Q: How to enable debug mode?[/B]
A: Set [B]settings.debug.enabled[/B] to [B]true[/B] in [B]config.yml[/B], then restart the server or reload the plugin to view detailed logs in the console.

[B]Q: Do I need to install MySQL driver manually?[/B]
A: For Paper servers, the plugin automatically loads HikariCP and the MySQL and PostgreSQL drivers via Paper Libraries.

[SIZE=5][B]Developer Info[/B][/SIZE]

[LIST]
[*][B]Author[/B]: CHL_chun
[*][B]License[/B]: AGPL3
[*][B]Latest Version[/B]: v2
[*][B]GitHub[/B]: [URL="https://github.com/Chun2919089965/PhantomControl"]https://github.com/Chun2919089965/PhantomControl[/URL]
[/LIST]

Feel free to submit Issues and Pull Requests to help improve the plugin!

[SIZE=4][B]bStats Page[/B][/SIZE]

[URL="https://bstats.org/plugin/bukkit/PhantomControl/29276"][IMG]https://bstats.org/signatures/bukkit/PhantomControl.svg[/IMG][/URL]

[I]Statistics update every 30 minutes. Data source: [URL=https://bstats.org]bStats.org[/URL][/I]

[SIZE=5][B]Contact[/B][/SIZE]

[LIST]
[*]If you have any questions or suggestions, please leave a comment on the platform where I posted this plugin
[*]QQ Group: 1093090518
[*]Or contact via QQ: 2919089965
[/LIST]

[HR]

Thank you for using PhantomControl! If you have any questions, feel free to contact me.
