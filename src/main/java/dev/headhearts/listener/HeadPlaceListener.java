package dev.headhearts.listener;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.data.PlayerData;
import dev.headhearts.game.GameRules;
import dev.headhearts.game.GameService;
import dev.headhearts.item.ItemFactory.HeadInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;

public final class HeadPlaceListener implements Listener {
    private final HeadHeartsPlugin plugin;

    public HeadPlaceListener(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        HeadInfo info = plugin.getItems().readHead(event.getItemInHand());
        if (info == null) {
            return;
        }

        Player player = event.getPlayer();
        PlayerData data = plugin.getStore().get(info.victimId());
        GameService.HeadOutcome outcome = plugin.getGame().reviveWithHead(
                data,
                info,
                event.getBlockPlaced().getLocation(),
                player
        );
        if (outcome.revived()) {
            return;
        }

        String victim = data == null ? "that player" : data.getName();
        if (outcome.result() == GameRules.HeadUseResult.FINAL_REQUIRED) {
            plugin.getMessages().actionBar(player, "heads.final-required", "victim", victim);
        } else {
            plugin.getMessages().actionBar(player, "heads.invalid", "victim", victim);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        ItemStack item = event.getItem();
        if (plugin.getItems().isReviveHead(item)) {
            event.setCancelled(true);
        }
    }
}
