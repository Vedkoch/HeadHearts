package dev.headhearts.listener;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.data.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class PlayerLifecycleListener implements Listener {
    private final HeadHeartsPlugin plugin;

    public PlayerLifecycleListener(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        PlayerData data = plugin.getStore().get(event.getUniqueId());
        if (data == null || !data.isEliminated()) {
            return;
        }
        String key = data.getState() == PlayerData.State.FINAL_ELIMINATED
                ? "eliminated.login-final"
                : "eliminated.login";
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, plugin.getMessages().raw(key));
        plugin.getBans().scheduleBan(data.getUuid());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        PlayerData data = plugin.getStore().get(player.getUniqueId());
        if (data != null && data.isEliminated()) {
            String key = data.getState() == PlayerData.State.FINAL_ELIMINATED
                    ? "eliminated.login-final"
                    : "eliminated.login";
            plugin.getBans().scheduleBan(data.getUuid());
            player.kick(plugin.getMessages().raw(key));
            return;
        }
        if (data == null) {
            data = plugin.getStore().getOrCreate(player);
        }
        plugin.getGame().applyOnlineFull(player, data);
        if (data.getPendingRevive() == null) {
            plugin.getMessages().actionBar(
                    player,
                    "hud.hearts",
                    "hearts", data.getHearts(),
                    "max", plugin.getSettings().getMaxHearts()
            );
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                plugin.getGame().processPendingRevive(player);
            }
        });
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            PlayerData data = plugin.getStore().get(player.getUniqueId());
            if (data == null || data.isEliminated()) {
                return;
            }
            if (data.getPendingRevive() != null) {
                plugin.getGame().processPendingRevive(player);
            } else {
                plugin.getGame().applyOnlineFull(player, data);
            }
        });
    }
}
