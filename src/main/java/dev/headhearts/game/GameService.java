package dev.headhearts.game;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.config.Messages;
import dev.headhearts.data.HeadType;
import dev.headhearts.data.PlayerData;
import dev.headhearts.data.StoredLocation;
import dev.headhearts.item.ItemFactory.HeadInfo;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.Map;

/**
 * Applies the pure rules from GameRules to the live server: attributes, bans, teleports and persistence.
 */
public final class GameService {
    public enum ChangeType {
        SET,
        ADD,
        REMOVE
    }

    public enum ChangeFailure {
        NONE,
        NOT_ALIVE,
        INVALID,
        AT_MAX,
        AT_MIN
    }

    public record HeartChange(boolean success, int before, int after, ChangeFailure failure) {
    }

    public record AdminReviveOutcome(boolean revived, boolean finalDeath, boolean stillBanned, int heartsAfter) {
    }

    public record HeadOutcome(GameRules.HeadUseResult result, boolean stillBanned) {
        public boolean revived() {
            return result == GameRules.HeadUseResult.REVIVED_NORMAL
                    || result == GameRules.HeadUseResult.REVIVED_FINAL;
        }

        public boolean finalRevive() {
            return result == GameRules.HeadUseResult.REVIVED_FINAL;
        }
    }

    private final HeadHeartsPlugin plugin;

    public GameService(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    public void applyOnline(PlayerData data, int bonusHeal) {
        Player player = Bukkit.getPlayer(data.getUuid());
        if (player == null || !player.isOnline() || player.isDead()) {
            return;
        }
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null) {
            return;
        }
        double maxHealth = data.getHearts() * 2.0;
        attribute.setBaseValue(maxHealth);
        if (player.getHealth() > maxHealth) {
            player.setHealth(maxHealth);
        }
        if (bonusHeal > 0 && player.getHealth() > 0.0) {
            player.setHealth(Math.min(maxHealth, player.getHealth() + bonusHeal));
        }
    }

    public void applyOnlineFull(Player player, PlayerData data) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return;
        }
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null) {
            return;
        }
        double maxHealth = data.getHearts() * 2.0;
        attribute.setBaseValue(maxHealth);
        player.setHealth(maxHealth);
        player.setFoodLevel(20);
        player.setSaturation(Math.max(5.0f, player.getSaturation()));
        player.setFireTicks(0);
        player.setFallDistance(0.0f);
        player.setVelocity(new Vector(0, 0, 0));
        player.setRemainingAir(player.getMaximumAir());
    }

    public HeadOutcome reviveWithHead(PlayerData data, HeadInfo info, Location skullBlockLocation, Player reviver) {
        if (data == null || info == null || !data.getUuid().equals(info.victimId())) {
            return new HeadOutcome(GameRules.HeadUseResult.INVALID_STALE, false);
        }

        GameRules.HeadUseResult result = GameRules.useHead(
                data,
                info.deathId(),
                info.type(),
                plugin.getSettings().getFinalReviveHearts()
        );
        if (result != GameRules.HeadUseResult.REVIVED_NORMAL
                && result != GameRules.HeadUseResult.REVIVED_FINAL) {
            return new HeadOutcome(result, false);
        }

        boolean stillBanned = plugin.getBans().pardon(data) == BanService.PardonResult.STILL_BANNED;

        Location safeSpot = findSafeSpot(skullBlockLocation, 0.0f, 0.0f, true);
        data.setPendingRevive(StoredLocation.from(safeSpot));
        plugin.getStore().save();

        Player online = Bukkit.getPlayer(data.getUuid());
        if (online != null && online.isOnline() && !online.isDead()) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                Player current = Bukkit.getPlayer(data.getUuid());
                if (current != null && current.isOnline()) {
                    processPendingRevive(current);
                }
            });
        }

        String broadcastKey = result == GameRules.HeadUseResult.REVIVED_FINAL
                ? "revive.final-broadcast"
                : "revive.broadcast";
        plugin.getMessages().broadcast(
                broadcastKey,
                "victim", data.getName(),
                "reviver", reviver == null ? "someone" : reviver.getName()
        );
        if (stillBanned && reviver != null) {
            plugin.getMessages().send(reviver, "revive.still-banned", "victim", data.getName());
        }

        World world = safeSpot.getWorld();
        if (world != null) {
            Location effect = safeSpot.clone().add(0, 1.0, 0);
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, effect, 24, 0.25, 0.4, 0.25, 0.02);
            world.playSound(safeSpot, Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.55f, 1.3f);
        }
        return new HeadOutcome(result, stillBanned);
    }

    /**
     * Handles a pending revival teleport on join or respawn. Safe to call when there is nothing pending.
     */
    public void processPendingRevive(Player player) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return;
        }
        PlayerData data = plugin.getStore().get(player.getUniqueId());
        if (data == null || data.isEliminated()) {
            return;
        }
        StoredLocation pending = data.getPendingRevive();
        if (pending == null) {
            return;
        }
        Location target = pending.toLocation();
        if (target == null) {
            plugin.getLogger().warning("Pending revive for " + data.getName() + " points at a missing world.");
            data.setPendingRevive(null);
            plugin.getStore().save();
            return;
        }
        Location safeSpot = findSafeSpot(target, target.getYaw(), target.getPitch(), false);
        if (!player.teleport(safeSpot)) {
            plugin.getLogger().warning("Could not teleport " + data.getName() + " to their revive location.");
            return;
        }
        applyOnlineFull(player, data);
        data.setPendingRevive(null);
        plugin.getStore().save();
        player.playSound(safeSpot, Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.35f, 1.5f);
        plugin.getMessages().actionBar(player, "revive.joined");
    }

    public AdminReviveOutcome adminRevive(PlayerData data, String actorName) {
        GameRules.AdminReviveResult result = GameRules.adminRevive(data, plugin.getSettings().getAdminReviveHearts());
        if (result == GameRules.AdminReviveResult.NOT_ELIMINATED) {
            return new AdminReviveOutcome(false, false, false, data.getHearts());
        }

        boolean stillBanned = plugin.getBans().pardon(data) == BanService.PardonResult.STILL_BANNED;
        data.setPendingRevive(null);
        plugin.getStore().save();

        Player online = Bukkit.getPlayer(data.getUuid());
        if (online != null && online.isOnline() && !online.isDead()) {
            applyOnlineFull(online, data);
        }

        plugin.getMessages().broadcast(
                "revive.admin",
                "victim", data.getName(),
                "actor", actorName == null ? "an admin" : actorName
        );
        return new AdminReviveOutcome(
                true,
                result == GameRules.AdminReviveResult.REVIVED_FINAL,
                stillBanned,
                data.getHearts()
        );
    }

    public HeartChange changeHearts(PlayerData data, ChangeType type, int value) {
        int before = data.getHearts();
        if (data.getState() != PlayerData.State.ALIVE) {
            return new HeartChange(false, before, before, ChangeFailure.NOT_ALIVE);
        }
        int max = plugin.getSettings().getMaxHearts();
        int after;
        switch (type) {
            case SET -> {
                if (value < 1 || value > max) {
                    return new HeartChange(false, before, before, ChangeFailure.INVALID);
                }
                after = value;
            }
            case ADD -> {
                if (value < 1) {
                    return new HeartChange(false, before, before, ChangeFailure.INVALID);
                }
                if (before >= max) {
                    return new HeartChange(false, before, before, ChangeFailure.AT_MAX);
                }
                after = Math.min(max, before + value);
            }
            case REMOVE -> {
                if (value < 1) {
                    return new HeartChange(false, before, before, ChangeFailure.INVALID);
                }
                if (before <= 1) {
                    return new HeartChange(false, before, before, ChangeFailure.AT_MIN);
                }
                after = Math.max(1, before - value);
                if (after == before) {
                    return new HeartChange(false, before, before, ChangeFailure.AT_MIN);
                }
            }
            default -> throw new IllegalStateException("Unexpected change type " + type);
        }

        if (after == before) {
            return new HeartChange(true, before, after, ChangeFailure.NONE);
        }
        data.setHearts(after);
        plugin.getStore().save();
        applyOnline(data, after > before ? (after - before) * 2 : 0);
        Player online = Bukkit.getPlayer(data.getUuid());
        if (online != null && online.isOnline()) {
            plugin.getMessages().actionBar(online, "hud.hearts", "hearts", after, "max", max);
        }
        return new HeartChange(true, before, after, ChangeFailure.NONE);
    }

    public void sendHeartChangeFeedback(CommandSender sender, PlayerData data, ChangeType type, HeartChange change) {
        Messages messages = plugin.getMessages();
        if (change.success()) {
            switch (type) {
                case SET -> messages.send(sender, "command.hearts-set",
                        "player", data.getName(), "hearts", change.after());
                case ADD -> messages.send(sender, "command.hearts-added",
                        "player", data.getName(), "amount", change.after() - change.before(), "hearts", change.after());
                case REMOVE -> messages.send(sender, "command.hearts-removed",
                        "player", data.getName(), "amount", change.before() - change.after(), "hearts", change.after());
            }
            return;
        }
        switch (change.failure()) {
            case NOT_ALIVE -> messages.send(sender, "command.revive-first", "player", data.getName());
            case INVALID -> messages.send(sender, "command.invalid-number",
                    "min", 1, "max", plugin.getSettings().getMaxHearts());
            case AT_MAX -> messages.send(sender, "command.hearts-max",
                    "player", data.getName(), "max", plugin.getSettings().getMaxHearts());
            case AT_MIN -> messages.send(sender, "command.hearts-min", "player", data.getName());
            case NONE -> {
            }
        }
    }

    public void sendInfo(CommandSender sender, PlayerData data) {
        Messages messages = plugin.getMessages();
        switch (data.getState()) {
            case ALIVE -> messages.send(sender, "info.alive",
                    "player", data.getName(),
                    "hearts", data.getHearts(),
                    "max", plugin.getSettings().getMaxHearts());
            case ELIMINATED -> messages.send(sender, "info.eliminated",
                    "player", data.getName(), "hearts", data.getHearts());
            case FINAL_ELIMINATED -> messages.send(sender, "info.final",
                    "player", data.getName());
        }
    }

    public boolean giveOrDrop(Player receiver, ItemStack item) {
        Map<Integer, ItemStack> leftover = receiver.getInventory().addItem(item);
        for (ItemStack rest : leftover.values()) {
            receiver.getWorld().dropItemNaturally(receiver.getLocation(), rest);
        }
        return !leftover.isEmpty();
    }

    public boolean giveHeartItems(Player target, int amount) {
        int stackSize = Math.max(1, plugin.getSettings().getHeartMaterial().getMaxStackSize());
        int remaining = amount;
        boolean overflow = false;
        while (remaining > 0) {
            int batch = Math.min(remaining, stackSize);
            overflow |= giveOrDrop(target, plugin.getItems().createHeart(target.getName(), batch));
            remaining -= batch;
        }
        target.playSound(target.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.35f, 1.4f);
        plugin.getMessages().actionBar(target, "heart.received", "amount", amount);
        return overflow;
    }

    public boolean giveReviveHead(Player receiver, PlayerData data) {
        HeadType type = data.getState() == PlayerData.State.FINAL_ELIMINATED ? HeadType.FINAL : HeadType.NORMAL;
        return giveOrDrop(receiver, plugin.getItems().createHead(data, type, Bukkit.getPlayer(data.getUuid())));
    }

    public GameRules.HeartUseResult consumeHeartItem(Player player, EquipmentSlot hand) {
        ItemStack stack = player.getInventory().getItem(hand);
        if (!plugin.getItems().isHeart(stack)) {
            return GameRules.HeartUseResult.NOT_ALIVE;
        }
        PlayerData data = plugin.getStore().getOrCreate(player);
        GameRules.HeartUseResult result = GameRules.absorbHeart(data, plugin.getSettings().getMaxHearts());
        if (result == GameRules.HeartUseResult.AT_MAX) {
            plugin.getMessages().actionBar(player, "heart.full", "max", plugin.getSettings().getMaxHearts());
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.3f, 0.9f);
            return result;
        }
        if (result != GameRules.HeartUseResult.ABSORBED) {
            return result;
        }

        plugin.getStore().save();
        applyOnline(data, 2);
        stack.setAmount(stack.getAmount() - 1);
        if (stack.getAmount() <= 0) {
            player.getInventory().setItem(hand, null);
        } else {
            player.getInventory().setItem(hand, stack);
        }
        plugin.getMessages().actionBar(player, "heart.consumed", "hearts", data.getHearts());
        player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EAT, SoundCategory.PLAYERS, 0.45f, 1.5f);
        if (player.getWorld() != null) {
            player.getWorld().spawnParticle(
                    Particle.HEART,
                    player.getEyeLocation().add(0, 0.35, 0),
                    5, 0.25, 0.2, 0.25, 0.0
            );
        }
        return result;
    }

    /**
     * Finds feet space near a block. Skull revives look beside the skull first, then above it;
     * pending revive spots keep their stored spot when it is still standable.
     */
    public Location findSafeSpot(Location origin, float yaw, float pitch) {
        return findSafeSpot(origin, yaw, pitch, false);
    }

    private Location findSafeSpot(Location origin, float yaw, float pitch, boolean besideFirst) {
        World world = origin.getWorld();
        if (world == null) {
            return origin.clone();
        }
        int x = origin.getBlockX();
        int y = origin.getBlockY();
        int z = origin.getBlockZ();

        if (!besideFirst && isStandable(world.getBlockAt(x, y, z))) {
            return feet(world, x, y, z, yaw, pitch);
        }

        int[][] offsets = {
                {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1},
                {1, 0, 1}, {1, 0, -1}, {-1, 0, 1}, {-1, 0, -1},
                {0, 1, 0},
                {1, 1, 0}, {-1, 1, 0}, {0, 1, 1}, {0, 1, -1},
                {0, 2, 0}
        };
        for (int[] offset : offsets) {
            int nx = x + offset[0];
            int ny = y + offset[1];
            int nz = z + offset[2];
            if (ny <= world.getMinHeight() || ny >= world.getMaxHeight() - 1) {
                continue;
            }
            if (isStandable(world.getBlockAt(nx, ny, nz))) {
                return feet(world, nx, ny, nz, yaw, pitch);
            }
        }

        Block highest = world.getHighestBlockAt(x, z);
        return feet(world, x, highest.getY() + 1, z, yaw, pitch);
    }

    private static Location feet(World world, int x, int y, int z, float yaw, float pitch) {
        return new Location(world, x + 0.5, y, z + 0.5, yaw, pitch);
    }

    private static boolean isStandable(Block feet) {
        Block head = feet.getRelative(0, 1, 0);
        Block below = feet.getRelative(0, -1, 0);
        return isFree(feet) && isFree(head) && below.getType().isSolid();
    }

    private static boolean isFree(Block block) {
        Material type = block.getType();
        if (type == Material.WATER || type == Material.LAVA || type == Material.FIRE
                || type == Material.SOUL_FIRE || type == Material.POWDER_SNOW) {
            return false;
        }
        return block.isPassable();
    }
}
