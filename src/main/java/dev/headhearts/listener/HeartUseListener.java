package dev.headhearts.listener;

import dev.headhearts.HeadHeartsPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class HeartUseListener implements Listener {
    private final HeadHeartsPlugin plugin;
    // One right-click can fire for both hands in the same tick; only absorb one heart per tick.
    private final Map<UUID, Integer> lastUseTick = new HashMap<>();

    public HeartUseListener(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    // Not ignoreCancelled: PlayerInteractEvent reports air right-clicks as "cancelled" by default.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = event.getItem();
        if (!plugin.getItems().isHeart(item) || event.getHand() == null) {
            return;
        }

        Player player = event.getPlayer();
        int tick = player.getTicksLived();
        Integer previous = lastUseTick.put(player.getUniqueId(), tick);
        event.setCancelled(true);
        if (previous != null && previous == tick) {
            return;
        }
        plugin.getGame().consumeHeartItem(player, event.getHand());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastUseTick.remove(event.getPlayer().getUniqueId());
    }
}
