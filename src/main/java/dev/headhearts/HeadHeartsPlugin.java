package dev.headhearts;

import dev.headhearts.command.AdminCommand;
import dev.headhearts.command.HeartsCommand;
import dev.headhearts.config.Messages;
import dev.headhearts.config.Settings;
import dev.headhearts.data.PlayerData;
import dev.headhearts.data.PlayerDataStore;
import dev.headhearts.game.BanService;
import dev.headhearts.game.GameService;
import dev.headhearts.item.ItemFactory;
import dev.headhearts.listener.DeathListener;
import dev.headhearts.listener.HeadPlaceListener;
import dev.headhearts.listener.HeartUseListener;
import dev.headhearts.listener.MenuListener;
import dev.headhearts.listener.PlayerLifecycleListener;
import dev.headhearts.menu.MenuManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class HeadHeartsPlugin extends JavaPlugin {
    private Settings settings;
    private Messages messages;
    private ItemFactory items;
    private BanService bans;
    private GameService game;
    private PlayerDataStore store;
    private MenuManager menus;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();

        settings = new Settings(this);
        settings.reload();
        messages = new Messages(this);
        messages.reload();
        items = new ItemFactory(this);
        bans = new BanService(this);
        game = new GameService(this);

        store = new PlayerDataStore(this);
        store.load();
        store.sanitizeAll();

        boolean reasonsChanged = false;
        for (PlayerData data : store.all()) {
            if (data.isEliminated() && data.getPluginBanReason() == null) {
                data.setPluginBanReason(bans.rawReason(data.getState() == PlayerData.State.FINAL_ELIMINATED));
                reasonsChanged = true;
            }
        }
        if (reasonsChanged) {
            store.save();
        }

        menus = new MenuManager(this);

        getServer().getPluginManager().registerEvents(new PlayerLifecycleListener(this), this);
        getServer().getPluginManager().registerEvents(new DeathListener(this), this);
        getServer().getPluginManager().registerEvents(new HeadPlaceListener(this), this);
        getServer().getPluginManager().registerEvents(new HeartUseListener(this), this);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);

        registerCommand("hearts", new HeartsCommand(this));
        registerCommand("hha", new AdminCommand(this));

        for (PlayerData data : store.all()) {
            if (data.isEliminated()) {
                bans.scheduleBan(data.getUuid());
            }
        }
        getLogger().info("HeadHearts enabled with " + store.all().size() + " stored players.");
    }

    @Override
    public void onDisable() {
        if (store != null) {
            store.save();
        }
    }

    private void registerCommand(String name, Object executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().severe("Command '" + name + "' is missing from plugin.yml.");
            return;
        }
        command.setExecutor((org.bukkit.command.CommandExecutor) executor);
        if (executor instanceof org.bukkit.command.TabCompleter completer) {
            command.setTabCompleter(completer);
        }
    }

    public void reloadAll() {
        reloadConfig();
        settings.reload();
        messages.reload();
        store.sanitizeAll();
        for (Player online : Bukkit.getOnlinePlayers()) {
            PlayerData data = store.get(online.getUniqueId());
            if (data != null && !data.isEliminated()) {
                game.applyOnline(data, 0);
            }
        }
    }

    public Settings getSettings() {
        return settings;
    }

    public Messages getMessages() {
        return messages;
    }

    public PlayerDataStore getStore() {
        return store;
    }

    public ItemFactory getItems() {
        return items;
    }

    public BanService getBans() {
        return bans;
    }

    public GameService getGame() {
        return game;
    }

    public MenuManager getMenus() {
        return menus;
    }
}
