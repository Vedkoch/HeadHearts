package dev.headhearts.command;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.data.PlayerData;
import dev.headhearts.game.GameService;
import dev.headhearts.game.GameService.AdminReviveOutcome;
import dev.headhearts.game.GameService.ChangeType;
import dev.headhearts.game.GameService.HeartChange;
import dev.headhearts.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class AdminCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of(
            "menu", "revive", "hearts", "givehead", "giveheart", "reload", "help"
    );
    private static final List<String> HEART_ACTIONS = List.of("get", "set", "add", "remove");

    private final HeadHeartsPlugin plugin;

    public AdminCommand(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("headhearts.admin")) {
            plugin.getMessages().send(sender, "command.no-permission");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("menu")) {
            if (sender instanceof Player viewer) {
                plugin.getMenus().openAdminHome(viewer);
            } else {
                sendHelp(sender);
            }
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "help" -> sendHelp(sender);
            case "revive" -> revive(sender, args);
            case "hearts" -> hearts(sender, args);
            case "givehead" -> giveHead(sender, args);
            case "giveheart" -> giveHeart(sender, args);
            case "reload" -> {
                plugin.reloadAll();
                plugin.getMessages().send(sender, "command.reloaded");
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void revive(CommandSender sender, String[] args) {
        if (args.length != 2) {
            sendHelp(sender);
            return;
        }
        PlayerData data = resolve(sender, args[1]);
        if (data == null) {
            return;
        }
        if (!data.isEliminated()) {
            plugin.getMessages().send(sender, "command.not-eliminated", "player", data.getName());
            return;
        }
        AdminReviveOutcome outcome = plugin.getGame().adminRevive(data, senderName(sender));
        plugin.getMessages().send(sender, "command.revived",
                "player", data.getName(), "hearts", data.getHearts());
        if (outcome.stillBanned()) {
            plugin.getMessages().send(sender, "revive.still-banned", "victim", data.getName());
        }
    }

    private void hearts(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sendHelp(sender);
            return;
        }
        PlayerData data = resolve(sender, args[1]);
        if (data == null) {
            return;
        }
        String action = args[2].toLowerCase();
        if (!HEART_ACTIONS.contains(action)) {
            sendHelp(sender);
            return;
        }
        if (action.equals("get")) {
            plugin.getGame().sendInfo(sender, data);
            return;
        }
        if (args.length != 4) {
            sendHelp(sender);
            return;
        }
        int max = plugin.getSettings().getMaxHearts();
        Integer amount = parseAmount(args[3], max);
        if (amount == null) {
            plugin.getMessages().send(sender, "command.invalid-number", "min", 1, "max", max);
            return;
        }
        ChangeType type = switch (action) {
            case "set" -> ChangeType.SET;
            case "add" -> ChangeType.ADD;
            default -> ChangeType.REMOVE;
        };
        HeartChange change = plugin.getGame().changeHearts(data, type, amount);
        plugin.getGame().sendHeartChangeFeedback(sender, data, type, change);
    }

    private void giveHead(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessages().send(sender, "command.player-only");
            return;
        }
        if (args.length != 2) {
            sendHelp(sender);
            return;
        }
        PlayerData data = resolve(sender, args[1]);
        if (data == null) {
            return;
        }
        if (!data.isEliminated()) {
            plugin.getMessages().send(sender, "command.not-eliminated", "player", data.getName());
            return;
        }
        boolean overflow = plugin.getGame().giveReviveHead(player, data);
        plugin.getMessages().send(sender, "command.gave-head", "player", data.getName());
        if (overflow) {
            plugin.getMessages().send(sender, "command.inventory-full");
        }
    }

    private void giveHeart(CommandSender sender, String[] args) {
        if (args.length < 2 || args.length > 3) {
            sendHelp(sender);
            return;
        }
        PlayerData data = resolve(sender, args[1]);
        if (data == null) {
            return;
        }
        Player target = Bukkit.getPlayer(data.getUuid());
        if (target == null || !target.isOnline()) {
            plugin.getMessages().send(sender, "command.target-online", "player", data.getName());
            return;
        }
        int max = plugin.getSettings().getMaxHearts();
        int amount = 1;
        if (args.length == 3) {
            Integer parsed = parseAmount(args[2], max);
            if (parsed == null) {
                plugin.getMessages().send(sender, "command.invalid-number", "min", 1, "max", max);
                return;
            }
            amount = parsed;
        }
        boolean overflow = plugin.getGame().giveHeartItems(target, amount);
        plugin.getMessages().send(sender, "command.gave-heart", "amount", amount, "player", data.getName());
        if (overflow) {
            plugin.getMessages().send(sender, "command.inventory-full");
        }
    }

    /**
     * Resolves an online player first, then stored player data. Sends unknown-player on failure.
     */
    private PlayerData resolve(CommandSender sender, String name) {
        Player online = Bukkit.getPlayerExact(name);
        PlayerData data = online != null ? plugin.getStore().getOrCreate(online) : plugin.getStore().getByName(name);
        if (data == null) {
            plugin.getMessages().send(sender, "command.unknown-player", "player", name);
        }
        return data;
    }

    private static Integer parseAmount(String raw, int max) {
        try {
            int value = Integer.parseInt(raw);
            return value >= 1 && value <= max ? value : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String senderName(CommandSender sender) {
        return sender instanceof Player player ? player.getName() : "Console";
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Text.mm("<gray>HeadHearts admin</gray>"));
        sender.sendMessage(Text.mm("<white>/hha</white> <dark_gray>·</dark_gray> <gray>open the admin menu</gray>"));
        sender.sendMessage(Text.mm("<white>/hha revive <player></white> <dark_gray>·</dark_gray> <gray>revive a player</gray>"));
        sender.sendMessage(Text.mm("<white>/hha hearts <player> get</white> <dark_gray>·</dark_gray> <gray>show hearts</gray>"));
        sender.sendMessage(Text.mm("<white>/hha hearts <player> set|add|remove <amount></white> <dark_gray>·</dark_gray> <gray>change hearts</gray>"));
        sender.sendMessage(Text.mm("<white>/hha givehead <player></white> <dark_gray>·</dark_gray> <gray>get their current revive head</gray>"));
        sender.sendMessage(Text.mm("<white>/hha giveheart <player> [amount]</white> <dark_gray>·</dark_gray> <gray>give Heart items</gray>"));
        sender.sendMessage(Text.mm("<white>/hha reload</white> <dark_gray>·</dark_gray> <gray>reload config and messages</gray>"));
        sender.sendMessage(Text.mm("<white>/hha help</white> <dark_gray>·</dark_gray> <gray>show this list</gray>"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("headhearts.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("revive") || sub.equals("hearts") || sub.equals("givehead") || sub.equals("giveheart")) {
                return filter(plugin.getStore().knownNames(), args[1]);
            }
            return List.of();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("hearts")) {
            return filter(HEART_ACTIONS, args[2]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase().startsWith(lower) && !result.contains(option)) {
                result.add(option);
            }
        }
        return result;
    }
}
