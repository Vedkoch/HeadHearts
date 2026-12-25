package dev.headhearts.config;

import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads messages.yml with built-in defaults as a fallback for missing keys.
 */
public final class Messages {
    private final HeadHeartsPlugin plugin;
    private Map<String, String> defaults = Map.of();
    private YamlConfiguration file = new YamlConfiguration();
    private Component prefix = Component.empty();

    public Messages(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        File messagesFile = new File(plugin.getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        defaults = readResourceDefaults();
        file = YamlConfiguration.loadConfiguration(messagesFile);
        prefix = Text.mm(template("prefix"));
    }

    private Map<String, String> readResourceDefaults() {
        Map<String, String> result = new HashMap<>();
        InputStream stream = plugin.getResource("messages.yml");
        if (stream == null) {
            return result;
        }
        YamlConfiguration resource = YamlConfiguration.loadConfiguration(
                new InputStreamReader(stream, StandardCharsets.UTF_8)
        );
        for (String key : resource.getKeys(true)) {
            if (resource.isString(key)) {
                result.put(key, resource.getString(key));
            }
        }
        return result;
    }

    private String template(String key) {
        String value = file.getString(key);
        if (value == null) {
            value = defaults.get(key);
        }
        return value == null ? key : value;
    }

    public Component raw(String key, Object... pairs) {
        return Text.mm(template(key), pairs);
    }

    public Component prefixed(String key, Object... pairs) {
        return prefix.append(raw(key, pairs));
    }

    public void send(CommandSender sender, String key, Object... pairs) {
        sender.sendMessage(prefixed(key, pairs));
    }

    public void sendRaw(CommandSender sender, String key, Object... pairs) {
        sender.sendMessage(raw(key, pairs));
    }

    public void actionBar(Player player, String key, Object... pairs) {
        player.sendActionBar(raw(key, pairs));
    }

    public void broadcast(String key, Object... pairs) {
        plugin.getServer().broadcast(raw(key, pairs));
    }

    public String legacyRaw(String key, Object... pairs) {
        return Text.legacy(raw(key, pairs));
    }
}
