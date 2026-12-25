package dev.headhearts.data;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.game.GameRules;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerDataStore {
    private final HeadHeartsPlugin plugin;
    private final Path file;
    // Read from async pre-login as well as the main thread.
    private final Map<UUID, PlayerData> players = new ConcurrentHashMap<>();

    public PlayerDataStore(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
        this.file = plugin.getDataFolder().toPath().resolve("data.yml");
    }

    public void load() {
        players.clear();
        File dataFile = file.toFile();
        if (!dataFile.exists()) {
            return;
        }

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection root = yaml.getConfigurationSection("players");
        if (root == null) {
            return;
        }

        for (String rawId : root.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(rawId);
                ConfigurationSection section = root.getConfigurationSection(rawId);
                if (section == null) {
                    continue;
                }

                String name = section.getString("name", rawId.substring(0, Math.min(8, rawId.length())));
                int hearts = section.getInt("hearts", plugin.getSettings().getStartingHearts());
                PlayerData data = new PlayerData(uuid, name, hearts);

                PlayerData.State state;
                try {
                    state = PlayerData.State.valueOf(section.getString("state", "ALIVE"));
                } catch (IllegalArgumentException exception) {
                    state = PlayerData.State.ALIVE;
                }
                data.setState(state);

                String deathId = section.getString("death-id");
                if (deathId != null && !deathId.isBlank()) {
                    try {
                        data.setActiveDeathId(UUID.fromString(deathId));
                    } catch (IllegalArgumentException ignored) {
                        // A missing death id is repaired by sanitize().
                    }
                }

                ConfigurationSection pending = section.getConfigurationSection("pending-revive");
                if (pending != null && pending.isString("world")) {
                    data.setPendingRevive(new StoredLocation(
                            pending.getString("world"),
                            pending.getDouble("x"),
                            pending.getDouble("y"),
                            pending.getDouble("z"),
                            (float) pending.getDouble("yaw"),
                            (float) pending.getDouble("pitch")
                    ));
                }

                data.setSkinValue(blankToNull(section.getString("skin.value")));
                data.setSkinSignature(blankToNull(section.getString("skin.signature")));
                data.setPluginBanReason(blankToNull(section.getString("plugin-ban-reason")));

                GameRules.sanitize(data, plugin.getSettings().getMaxHearts(), plugin.getSettings().getStartingHearts());
                players.put(uuid, data);
            } catch (Exception exception) {
                plugin.getLogger().warning("Skipping invalid player data for '" + rawId + "': " + exception.getMessage());
            }
        }
    }

    public void sanitizeAll() {
        boolean changed = false;
        for (PlayerData data : players.values()) {
            PlayerData.State beforeState = data.getState();
            int beforeHearts = data.getHearts();
            UUID beforeDeath = data.getActiveDeathId();
            GameRules.sanitize(data, plugin.getSettings().getMaxHearts(), plugin.getSettings().getStartingHearts());
            if (beforeState != data.getState() || beforeHearts != data.getHearts()
                    || !java.util.Objects.equals(beforeDeath, data.getActiveDeathId())) {
                changed = true;
            }
        }
        if (changed) {
            save();
        }
    }

    public PlayerData get(UUID uuid) {
        return players.get(uuid);
    }

    public PlayerData getByName(String name) {
        for (PlayerData data : players.values()) {
            if (data.getName().equalsIgnoreCase(name)) {
                return data;
            }
        }
        return null;
    }

    public Collection<PlayerData> all() {
        return players.values();
    }

    public List<String> knownNames() {
        Set<String> names = new HashSet<>();
        for (PlayerData data : players.values()) {
            names.add(data.getName());
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            names.add(online.getName());
        }
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(String.CASE_INSENSITIVE_ORDER);
        return sorted;
    }

    /**
     * Gets existing data, or creates it for an online player. Name and skin are refreshed from the online player.
     */
    public PlayerData getOrCreate(Player player) {
        PlayerData data = players.get(player.getUniqueId());
        boolean changed = false;
        if (data == null) {
            data = new PlayerData(player.getUniqueId(), player.getName(), plugin.getSettings().getStartingHearts());
            players.put(data.getUuid(), data);
            changed = true;
        }
        if (!player.getName().equals(data.getName())) {
            data.setName(player.getName());
            changed = true;
        }
        if (captureSkin(data, player)) {
            changed = true;
        }
        if (changed) {
            save();
        }
        return data;
    }

    public boolean captureSkin(PlayerData data, Player player) {
        try {
            PlayerProfile profile = player.getPlayerProfile();
            for (ProfileProperty property : profile.getProperties()) {
                if ("textures".equalsIgnoreCase(property.getName()) && property.getValue() != null
                        && !property.getValue().isBlank()) {
                    String signature = blankToNull(property.getSignature());
                    if (!property.getValue().equals(data.getSkinValue())
                            || !java.util.Objects.equals(signature, data.getSkinSignature())) {
                        data.setSkinValue(property.getValue());
                        data.setSkinSignature(signature);
                        return true;
                    }
                    return false;
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not read skin for " + player.getName() + ": " + exception.getMessage());
        }
        return false;
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (PlayerData data : players.values()) {
            String base = "players." + data.getUuid();
            yaml.set(base + ".name", data.getName());
            yaml.set(base + ".hearts", data.getHearts());
            yaml.set(base + ".state", data.getState().name());
            if (data.getActiveDeathId() != null) {
                yaml.set(base + ".death-id", data.getActiveDeathId().toString());
            }
            StoredLocation pending = data.getPendingRevive();
            if (pending != null) {
                yaml.set(base + ".pending-revive.world", pending.world());
                yaml.set(base + ".pending-revive.x", pending.x());
                yaml.set(base + ".pending-revive.y", pending.y());
                yaml.set(base + ".pending-revive.z", pending.z());
                yaml.set(base + ".pending-revive.yaw", pending.yaw());
                yaml.set(base + ".pending-revive.pitch", pending.pitch());
            }
            if (data.getSkinValue() != null) {
                yaml.set(base + ".skin.value", data.getSkinValue());
                if (data.getSkinSignature() != null) {
                    yaml.set(base + ".skin.signature", data.getSkinSignature());
                }
            }
            if (data.getPluginBanReason() != null) {
                yaml.set(base + ".plugin-ban-reason", data.getPluginBanReason());
            }
        }

        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save data.yml: " + exception.getMessage());
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
