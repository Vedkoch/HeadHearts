package dev.headhearts.menu;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.data.PlayerData;
import dev.headhearts.game.GameService;
import dev.headhearts.game.GameService.AdminReviveOutcome;
import dev.headhearts.game.GameService.ChangeType;
import dev.headhearts.game.GameService.HeartChange;
import dev.headhearts.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Compact read-only menus: a small heart summary for players, and a three-step admin browser.
 * Titles are plain inventory labels; nothing here uses titles, bold headings or oversized text.
 */
public final class MenuManager {
    public enum View {
        HEARTS,
        ADMIN_HOME,
        ADMIN_PLAYERS,
        ADMIN_DETAIL
    }

    public static final class Holder implements InventoryHolder {
        private final View view;
        private final UUID target;
        private final int page;
        private final boolean eliminatedOnly;
        private Inventory inventory;

        private Holder(View view, UUID target, int page, boolean eliminatedOnly) {
            this.view = view;
            this.target = target;
            this.page = page;
            this.eliminatedOnly = eliminatedOnly;
        }

        public View view() {
            return view;
        }

        public UUID target() {
            return target;
        }

        public int page() {
            return page;
        }

        public boolean eliminatedOnly() {
            return eliminatedOnly;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int PAGE_SIZE = 45;

    private final HeadHeartsPlugin plugin;

    public MenuManager(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    public void openHearts(Player viewer, PlayerData target) {
        Holder holder = new Holder(View.HEARTS, target.getUuid(), 0, false);
        Inventory inventory = Bukkit.createInventory(
                holder,
                27,
                Text.mm("<gray>Hearts <dark_gray>·</dark_gray> <white><player></white>", "player", target.getName())
        );
        holder.setInventory(inventory);
        frame(inventory);

        Player online = Bukkit.getPlayer(target.getUuid());
        inventory.setItem(11, plugin.getItems().heartIcon(
                Text.mm("<white>Hearts</white>"),
                List.of(
                        Text.item("<gray>Current: <white><hearts></white></gray>", "hearts", target.getHearts()),
                        Text.item("<gray>Maximum: <white><max></white></gray>", "max", plugin.getSettings().getMaxHearts())
                )
        ));
        inventory.setItem(13, plugin.getItems().headIcon(
                target,
                online,
                Text.mm("<white><player></white>", "player", target.getName()),
                statusLore(target)
        ));
        inventory.setItem(15, icon(
                Material.BOOK,
                "<white>How it works</white>",
                Text.lore(
                        "<gray>PvP death costs 1 heart and drops your head.</gray>",
                        "<gray>Place a head to revive its owner.</gray>",
                        "<gray>A final head restores 1 heart.</gray>",
                        "<gray>Heart items can be used for +1 heart.</gray>"
                )
        ));
        viewer.openInventory(inventory);
    }

    public void openAdminHome(Player viewer) {
        Holder holder = new Holder(View.ADMIN_HOME, null, 0, false);
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.mm("<gray>HeadHearts</gray>"));
        holder.setInventory(inventory);
        frame(inventory);

        List<PlayerData> eliminated = sorted(true);
        List<PlayerData> all = sorted(false);

        ItemStack eliminatedIcon;
        if (eliminated.isEmpty()) {
            eliminatedIcon = plugin.getItems().heartIcon(
                    Text.mm("<white>Eliminated</white>"),
                    Text.lore("<dark_gray>Nobody is waiting for a revive.</dark_gray>")
            );
        } else {
            PlayerData first = eliminated.getFirst();
            eliminatedIcon = plugin.getItems().headIcon(
                    first,
                    Bukkit.getPlayer(first.getUuid()),
                    Text.mm("<white>Eliminated</white>"),
                    List.of(
                            Text.item("<gray><count> waiting for revival.</gray>", "count", playerCount(eliminated.size())),
                            Text.item("<dark_gray>Click to view.</dark_gray>")
                    )
            );
        }
        inventory.setItem(11, eliminatedIcon);

        inventory.setItem(13, icon(
                Material.PLAYER_HEAD,
                "<white>All players</white>",
                List.of(
                        Text.item("<gray><count></gray>", "count", playerCount(all.size())),
                        Text.item("<dark_gray>Click to manage.</dark_gray>")
                )
        ));
        inventory.setItem(15, icon(
                Material.BOOK,
                "<white>Reload config</white>",
                Text.lore("<dark_gray>Reloads config and messages.</dark_gray>")
        ));
        inventory.setItem(22, icon(
                Material.BARRIER,
                "<white>Close</white>",
                Text.lore("<dark_gray>Close this menu.</dark_gray>")
        ));
        viewer.openInventory(inventory);
    }

    public void openAdminPlayers(Player viewer, boolean eliminatedOnly, int page) {
        List<PlayerData> players = sorted(eliminatedOnly);
        int pages = Math.max(1, (players.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int safePage = Math.max(0, Math.min(page, pages - 1));

        Holder holder = new Holder(View.ADMIN_PLAYERS, null, safePage, eliminatedOnly);
        Inventory inventory = Bukkit.createInventory(
                holder,
                54,
                Text.mm("<gray>Players <dark_gray>·</dark_gray> <white><filter></white>",
                        "filter", eliminatedOnly ? "Eliminated" : "All")
        );
        holder.setInventory(inventory);

        ItemStack pane = filler();
        for (int slot = 0; slot < 54; slot++) {
            inventory.setItem(slot, pane.clone());
        }

        int start = safePage * PAGE_SIZE;
        int shown = Math.min(PAGE_SIZE, players.size() - start);
        for (int index = 0; index < shown; index++) {
            PlayerData data = players.get(start + index);
            List<Component> lore = new ArrayList<>(statusLore(data));
            lore.add(Text.item("<dark_gray>Click to manage.</dark_gray>"));
            inventory.setItem(index, plugin.getItems().headIcon(
                    data,
                    Bukkit.getPlayer(data.getUuid()),
                    Text.mm("<white><player></white>", "player", data.getName()),
                    lore
            ));
        }

        if (players.isEmpty()) {
            inventory.setItem(22, icon(
                    Material.PAPER,
                    "<gray>No players</gray>",
                    Text.lore(eliminatedOnly
                            ? "<dark_gray>Nobody is waiting for a revive.</dark_gray>"
                            : "<dark_gray>No player data yet.</dark_gray>")
            ));
        }

        if (safePage > 0) {
            inventory.setItem(45, icon(
                    Material.ARROW,
                    "<white>Previous page</white>",
                    Text.lore("<dark_gray>Go back one page.</dark_gray>")
            ));
        }
        inventory.setItem(48, icon(
                Material.PAPER,
                "<gray>Page <page> / <pages></gray>",
                List.of(Text.item("<dark_gray><count> listed.</dark_gray>", "count", playerCount(players.size()))),
                "page", safePage + 1,
                "pages", pages
        ));
        inventory.setItem(49, icon(
                Material.ARROW,
                "<white>Back</white>",
                Text.lore("<dark_gray>Back to the admin menu.</dark_gray>")
        ));
        if (safePage + 1 < pages) {
            inventory.setItem(53, icon(
                    Material.ARROW,
                    "<white>Next page</white>",
                    Text.lore("<dark_gray>Go forward one page.</dark_gray>")
            ));
        }
        viewer.openInventory(inventory);
    }

    public void openAdminDetail(Player viewer, UUID targetId, int returnPage, boolean returnEliminatedOnly) {
        PlayerData data = plugin.getStore().get(targetId);
        if (data == null) {
            openAdminPlayers(viewer, returnEliminatedOnly, returnPage);
            return;
        }

        Holder holder = new Holder(View.ADMIN_DETAIL, targetId, returnPage, returnEliminatedOnly);
        Inventory inventory = Bukkit.createInventory(
                holder,
                27,
                Text.mm("<gray>Player <dark_gray>·</dark_gray> <white><player></white>", "player", data.getName())
        );
        holder.setInventory(inventory);
        frame(inventory);

        Player online = Bukkit.getPlayer(data.getUuid());
        boolean eliminated = data.isEliminated();
        int max = plugin.getSettings().getMaxHearts();

        inventory.setItem(10, plugin.getItems().headIcon(
                data,
                online,
                Text.mm("<white><player></white>", "player", data.getName()),
                statusLore(data)
        ));

        if (eliminated) {
            List<Component> reviveLore = new ArrayList<>();
            reviveLore.add(Text.item("<gray>Returns them to alive.</gray>"));
            if (data.getState() == PlayerData.State.FINAL_ELIMINATED) {
                reviveLore.add(Text.item("<gray>Revives with <white><hearts></white>.</gray>",
                        "hearts", heartCount(plugin.getSettings().getAdminReviveHearts())));
            } else {
                reviveLore.add(Text.item("<gray>Keeps their remaining hearts.</gray>"));
            }
            inventory.setItem(12, icon(Material.TOTEM_OF_UNDYING, "<white>Revive</white>", reviveLore));
            inventory.setItem(14, plugin.getItems().headIcon(
                    data,
                    online,
                    Text.mm("<white>Give head</white>"),
                    Text.lore(
                            "<gray>Gives you their current revive head.</gray>",
                            "<dark_gray>Click to take it.</dark_gray>"
                    )
            ));
        } else {
            inventory.setItem(12, icon(
                    Material.GRAY_DYE,
                    "<gray>Revive</gray>",
                    Text.lore("<dark_gray>Not eliminated.</dark_gray>")
            ));
            inventory.setItem(14, icon(
                    Material.GRAY_DYE,
                    "<gray>Give head</gray>",
                    Text.lore("<dark_gray>No active head.</dark_gray>")
            ));
        }

        inventory.setItem(16, icon(
                Material.ARROW,
                "<white>Back</white>",
                Text.lore("<dark_gray>Back to the player list.</dark_gray>")
        ));

        if (eliminated) {
            List<Component> reviveFirst = Text.lore("<dark_gray>Revive first.</dark_gray>");
            inventory.setItem(20, icon(Material.GRAY_DYE, "<gray>Add 1 heart</gray>", reviveFirst));
            inventory.setItem(22, icon(Material.GRAY_DYE, "<gray>Remove 1 heart</gray>", reviveFirst));
        } else {
            inventory.setItem(20, plugin.getItems().heartIcon(
                    Text.mm("<white>Add 1 heart</white>"),
                    List.of(
                            Text.item("<gray>Hearts: <white><hearts> / <max></white></gray>",
                                    "hearts", data.getHearts(), "max", max),
                            Text.item("<dark_gray>Cannot go above the maximum.</dark_gray>")
                    )
            ));
            inventory.setItem(22, icon(
                    Material.GRAY_DYE,
                    "<white>Remove 1 heart</white>",
                    List.of(
                            Text.item("<gray>Hearts: <white><hearts> / <max></white></gray>",
                                    "hearts", data.getHearts(), "max", max),
                            Text.item("<dark_gray>Cannot go below 1.</dark_gray>")
                    )
            ));
        }

        inventory.setItem(24, plugin.getItems().heartIcon(
                Text.mm("<white>Give 1 heart</white>"),
                Text.lore(
                        "<gray>Hands them one Heart item.</gray>",
                        "<dark_gray>Usable for +1 heart.</dark_gray>"
                )
        ));
        viewer.openInventory(inventory);
    }

    public void handleClick(Player viewer, Holder holder, int slot) {
        if (holder.view() != View.HEARTS && !viewer.hasPermission("headhearts.admin")) {
            viewer.closeInventory();
            plugin.getMessages().send(viewer, "command.no-permission");
            return;
        }

        switch (holder.view()) {
            case HEARTS -> {
                // Summary only; every click is cancelled by the listener.
            }
            case ADMIN_HOME -> handleHomeClick(viewer, slot);
            case ADMIN_PLAYERS -> handlePlayersClick(viewer, holder, slot);
            case ADMIN_DETAIL -> handleDetailClick(viewer, holder, slot);
        }
    }

    private void handleHomeClick(Player viewer, int slot) {
        switch (slot) {
            case 11 -> {
                click(viewer);
                openAdminPlayers(viewer, true, 0);
            }
            case 13 -> {
                click(viewer);
                openAdminPlayers(viewer, false, 0);
            }
            case 15 -> {
                click(viewer);
                plugin.reloadAll();
                plugin.getMessages().send(viewer, "command.reloaded");
                openAdminHome(viewer);
            }
            case 22 -> {
                click(viewer);
                viewer.closeInventory();
            }
            default -> {
            }
        }
    }

    private void handlePlayersClick(Player viewer, Holder holder, int slot) {
        List<PlayerData> players = sorted(holder.eliminatedOnly());
        int pages = Math.max(1, (players.size() + PAGE_SIZE - 1) / PAGE_SIZE);

        if (slot >= 0 && slot < PAGE_SIZE) {
            int index = holder.page() * PAGE_SIZE + slot;
            if (index < players.size()) {
                click(viewer);
                openAdminDetail(viewer, players.get(index).getUuid(), holder.page(), holder.eliminatedOnly());
            }
            return;
        }
        if (slot == 45 && holder.page() > 0) {
            click(viewer);
            openAdminPlayers(viewer, holder.eliminatedOnly(), holder.page() - 1);
        } else if (slot == 49) {
            click(viewer);
            openAdminHome(viewer);
        } else if (slot == 53 && holder.page() + 1 < pages) {
            click(viewer);
            openAdminPlayers(viewer, holder.eliminatedOnly(), holder.page() + 1);
        }
    }

    private void handleDetailClick(Player viewer, Holder holder, int slot) {
        PlayerData data = plugin.getStore().get(holder.target());
        if (data == null) {
            openAdminPlayers(viewer, holder.eliminatedOnly(), holder.page());
            return;
        }

        switch (slot) {
            case 12 -> {
                if (!data.isEliminated()) {
                    return;
                }
                AdminReviveOutcome outcome = plugin.getGame().adminRevive(data, viewer.getName());
                click(viewer);
                plugin.getMessages().send(viewer, "command.revived",
                        "player", data.getName(), "hearts", data.getHearts());
                if (outcome.stillBanned()) {
                    plugin.getMessages().send(viewer, "revive.still-banned", "victim", data.getName());
                }
                openAdminDetail(viewer, data.getUuid(), holder.page(), holder.eliminatedOnly());
            }
            case 14 -> {
                if (!data.isEliminated()) {
                    return;
                }
                click(viewer);
                boolean overflow = plugin.getGame().giveReviveHead(viewer, data);
                plugin.getMessages().send(viewer, "command.gave-head", "player", data.getName());
                if (overflow) {
                    plugin.getMessages().send(viewer, "command.inventory-full");
                }
            }
            case 16 -> {
                click(viewer);
                openAdminPlayers(viewer, holder.eliminatedOnly(), holder.page());
            }
            case 20 -> changeHearts(viewer, holder, data, ChangeType.ADD);
            case 22 -> changeHearts(viewer, holder, data, ChangeType.REMOVE);
            case 24 -> giveHeart(viewer, data);
            default -> {
            }
        }
    }

    private void changeHearts(Player viewer, Holder holder, PlayerData data, ChangeType type) {
        HeartChange change = plugin.getGame().changeHearts(data, type, 1);
        plugin.getGame().sendHeartChangeFeedback(viewer, data, type, change);
        if (change.success()) {
            click(viewer);
        }
        openAdminDetail(viewer, data.getUuid(), holder.page(), holder.eliminatedOnly());
    }

    private void giveHeart(Player viewer, PlayerData data) {
        Player target = Bukkit.getPlayer(data.getUuid());
        if (target == null || !target.isOnline()) {
            plugin.getMessages().send(viewer, "command.target-online", "player", data.getName());
            return;
        }
        click(viewer);
        boolean overflow = plugin.getGame().giveHeartItems(target, 1);
        plugin.getMessages().send(viewer, "command.gave-heart", "amount", 1, "player", data.getName());
        if (overflow) {
            plugin.getMessages().send(viewer, "command.inventory-full");
        }
    }

    private List<PlayerData> sorted(boolean eliminatedOnly) {
        return plugin.getStore().all().stream()
                .filter(data -> !eliminatedOnly || data.isEliminated())
                .sorted(Comparator
                        .comparingInt(MenuManager::rank)
                        .thenComparing(PlayerData::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static int rank(PlayerData data) {
        return switch (data.getState()) {
            case FINAL_ELIMINATED -> 0;
            case ELIMINATED -> 1;
            case ALIVE -> 2;
        };
    }

    private List<Component> statusLore(PlayerData data) {
        return switch (data.getState()) {
            case ALIVE -> List.of(
                    Text.item("<#7ee787>Alive</#7ee787>"),
                    Text.item("<gray>Hearts: <white><hearts> / <max></white></gray>",
                            "hearts", data.getHearts(), "max", plugin.getSettings().getMaxHearts())
            );
            case ELIMINATED -> List.of(
                    Text.item("<#ff7b72>Eliminated</#ff7b72>"),
                    Text.item("<gray><left> left</gray>", "left", heartCount(data.getHearts())),
                    Text.item("<gray>Place their head to revive them.</gray>")
            );
            case FINAL_ELIMINATED -> List.of(
                    Text.item("<#ff7b72>No hearts left</#ff7b72>"),
                    Text.item("<gray>Only their final head or an admin</gray>"),
                    Text.item("<gray>can revive them.</gray>")
            );
        };
    }

    private static String heartCount(int hearts) {
        return hearts + (hearts == 1 ? " heart" : " hearts");
    }

    private static String playerCount(int players) {
        return players + (players == 1 ? " player" : " players");
    }

    private static void frame(Inventory inventory) {
        int lastRow = inventory.getSize() / 9 - 1;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            int row = slot / 9;
            int column = slot % 9;
            if (row == 0 || row == lastRow || column == 0 || column == 8) {
                inventory.setItem(slot, filler());
            }
        }
    }

    private static ItemStack filler() {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Text.item(Component.space()));
        pane.setItemMeta(meta);
        return pane;
    }

    private static ItemStack icon(Material material, String name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.item(name));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack icon(Material material, String name, List<Component> lore, Object... pairs) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.item(name, pairs));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static void click(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.MASTER, 0.35f, 1.2f);
    }
}
