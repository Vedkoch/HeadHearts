package dev.headhearts.command;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.data.PlayerData;
import dev.headhearts.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class HeartsCommand implements CommandExecutor, TabCompleter {
    private final HeadHeartsPlugin plugin;

    public HeartsCommand(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player viewer)) {
                plugin.getMessages().send(sender, "command.player-only");
                return true;
            }
            plugin.getMenus().openHearts(viewer, plugin.getStore().getOrCreate(viewer));
            return true;
        }

        if (args.length > 1 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        PlayerData target = resolve(args[0]);
        if (target == null) {
            plugin.getMessages().send(sender, "command.unknown-player", "player", args[0]);
            return true;
        }
        if (sender instanceof Player viewer) {
            plugin.getMenus().openHearts(viewer, target);
        } else {
            plugin.getGame().sendInfo(sender, target);
        }
        return true;
    }

    private PlayerData resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return plugin.getStore().getOrCreate(online);
        }
        return plugin.getStore().getByName(name);
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Text.mm("<gray>Hearts commands</gray>"));
        sender.sendMessage(Text.mm("<white>/hearts</white> <dark_gray>·</dark_gray> <gray>open your hearts menu</gray>"));
        sender.sendMessage(Text.mm("<white>/hearts <player></white> <dark_gray>·</dark_gray> <gray>view another player</gray>"));
        sender.sendMessage(Text.mm("<white>/hearts help</white> <dark_gray>·</dark_gray> <gray>show this list</gray>"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase();
        List<String> result = new ArrayList<>();
        if ("help".startsWith(prefix)) {
            result.add("help");
        }
        for (String name : plugin.getStore().knownNames()) {
            if (name.toLowerCase().startsWith(prefix) && !result.contains(name)) {
                result.add(name);
            }
        }
        return result;
    }
}
