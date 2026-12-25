package dev.headhearts.config;

import dev.headhearts.HeadHeartsPlugin;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

public final class Settings {
    public static final int HARD_MAX_HEARTS = 100;

    private final HeadHeartsPlugin plugin;

    private int startingHearts = 10;
    private int maxHearts = 20;
    private int finalReviveHearts = 1;
    private int adminReviveHearts = 1;

    private Material heartMaterial = Material.RED_DYE;
    private int heartCustomModelData = 1001;
    private boolean heartGlint = true;

    public Settings(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        FileConfiguration config = plugin.getConfig();

        int configuredMax = config.getInt("hearts.maximum", 20);
        if (configuredMax < 1 || configuredMax > HARD_MAX_HEARTS) {
            plugin.getLogger().warning("hearts.maximum must be between 1 and " + HARD_MAX_HEARTS + "; using 20.");
            configuredMax = 20;
        }
        maxHearts = configuredMax;

        startingHearts = clampSetting("hearts.starting", config.getInt("hearts.starting", 10), 1, maxHearts, Math.min(10, maxHearts));
        finalReviveHearts = clampSetting("hearts.final-revive", config.getInt("hearts.final-revive", 1), 1, maxHearts, 1);
        adminReviveHearts = clampSetting("hearts.admin-revive", config.getInt("hearts.admin-revive", 1), 1, maxHearts, 1);

        String materialName = config.getString("heart-item.material", "RED_DYE");
        Material matched = materialName == null ? null : Material.matchMaterial(materialName);
        if (matched == null || matched.isAir() || !matched.isItem() || matched.isBlock()) {
            plugin.getLogger().warning("heart-item.material '" + materialName + "' is not a usable item; using RED_DYE.");
            matched = Material.RED_DYE;
        }
        heartMaterial = matched;

        heartCustomModelData = config.getInt("heart-item.custom-model-data", 1001);
        heartGlint = config.getBoolean("heart-item.glint", true);
    }

    private int clampSetting(String path, int value, int min, int max, int fallback) {
        if (value < min || value > max) {
            plugin.getLogger().warning(path + " must be between " + min + " and " + max + "; using " + fallback + ".");
            return fallback;
        }
        return value;
    }

    public int getStartingHearts() {
        return startingHearts;
    }

    public int getMaxHearts() {
        return maxHearts;
    }

    public int getFinalReviveHearts() {
        return finalReviveHearts;
    }

    public int getAdminReviveHearts() {
        return adminReviveHearts;
    }

    public Material getHeartMaterial() {
        return heartMaterial;
    }

    public int getHeartCustomModelData() {
        return heartCustomModelData;
    }

    public boolean isHeartGlint() {
        return heartGlint;
    }
}
