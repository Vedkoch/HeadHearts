package dev.headhearts.listener;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.data.PlayerData;
import dev.headhearts.game.GameRules;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;

public final class DeathListener implements Listener {
    private final HeadHeartsPlugin plugin;

    public DeathListener(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }

        PlayerData data = plugin.getStore().getOrCreate(victim);
        GameRules.DeathOutcome outcome = GameRules.applyPvpDeath(data);
        if (outcome == null) {
            return;
        }

        event.getDrops().add(plugin.getItems().createHead(data, outcome.headType(), victim));
        if (!outcome.finalDeath()) {
            event.getDrops().add(plugin.getItems().createHeart(victim.getName(), 1));
        }

        data.setPluginBanReason(plugin.getMessages().legacyRaw(
                outcome.finalDeath() ? "eliminated.final-ban-reason" : "eliminated.ban-reason"
        ));
        plugin.getStore().save();
        plugin.getBans().scheduleBan(victim.getUniqueId());

        if (outcome.finalDeath()) {
            plugin.getMessages().broadcast(
                    "eliminated.final-broadcast",
                    "victim", victim.getName(),
                    "killer", killer.getName(),
                    "hearts", outcome.heartsLeft()
            );
        } else {
            plugin.getMessages().broadcast(
                    "eliminated.broadcast",
                    "victim", victim.getName(),
                    "killer", killer.getName(),
                    "hearts", outcome.heartsLeft()
            );
        }
    }
}
