package dev.headhearts.item;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.config.Settings;
import dev.headhearts.data.HeadType;
import dev.headhearts.data.PlayerData;
import dev.headhearts.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;

public final class ItemFactory {
    private static final String KIND_HEAD = "revive_head";
    private static final String KIND_HEART = "heart";

    private final HeadHeartsPlugin plugin;
    private final NamespacedKey keyKind;
    private final NamespacedKey keyVictim;
    private final NamespacedKey keyDeath;
    private final NamespacedKey keyHeadType;

    public record HeadInfo(UUID victimId, UUID deathId, HeadType type) {
    }

    public ItemFactory(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
        this.keyKind = new NamespacedKey(plugin, "kind");
        this.keyVictim = new NamespacedKey(plugin, "victim");
        this.keyDeath = new NamespacedKey(plugin, "death_id");
        this.keyHeadType = new NamespacedKey(plugin, "head_type");
    }

    private Settings settings() {
        return plugin.getSettings();
    }

    public PlayerProfile profileFor(PlayerData data, Player online) {
        if (online != null && online.isOnline()) {
            return online.getPlayerProfile();
        }
        PlayerProfile profile = Bukkit.createProfile(data.getUuid(), data.getName());
        String value = data.getSkinValue();
        if (value != null && !value.isBlank()) {
            String signature = data.getSkinSignature();
            profile.setProperty(new ProfileProperty(
                    "textures",
                    value,
                    signature == null || signature.isBlank() ? null : signature
            ));
        }
        return profile;
    }

    public ItemStack headIcon(PlayerData data, Player online, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setPlayerProfile(profileFor(data, online));
        meta.displayName(Text.item(name));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createHead(PlayerData data, HeadType type, Player online) {
        String deathId = data.getActiveDeathId() == null ? "" : data.getActiveDeathId().toString();
        Component name = type == HeadType.FINAL
                ? Text.mm("<white>Final Head of <player></white>", "player", data.getName())
                : Text.mm("<white>Head of <player></white>", "player", data.getName());
        List<Component> lore = type == HeadType.FINAL
                ? List.of(
                        Text.item("<gray>Place to revive <white><player></white>.</gray>", "player", data.getName()),
                        Text.item("<dark_gray>Final head. Only this head works now.</dark_gray>")
                )
                : List.of(
                        Text.item("<gray>Place to revive <white><player></white>.</gray>", "player", data.getName()),
                        Text.item("<dark_gray>Returns them with their remaining hearts.</dark_gray>")
                );

        ItemStack item = headIcon(data, online, name, lore);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keyKind, PersistentDataType.STRING, KIND_HEAD);
        pdc.set(keyVictim, PersistentDataType.STRING, data.getUuid().toString());
        pdc.set(keyDeath, PersistentDataType.STRING, deathId);
        pdc.set(keyHeadType, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    public HeadInfo readHead(ItemStack item) {
        if (item == null || item.getType() != Material.PLAYER_HEAD || !item.hasItemMeta()) {
            return null;
        }
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        if (!KIND_HEAD.equals(pdc.get(keyKind, PersistentDataType.STRING))) {
            return null;
        }
        String victim = pdc.get(keyVictim, PersistentDataType.STRING);
        String death = pdc.get(keyDeath, PersistentDataType.STRING);
        String typeName = pdc.get(keyHeadType, PersistentDataType.STRING);
        if (victim == null || death == null || typeName == null) {
            return null;
        }
        try {
            return new HeadInfo(UUID.fromString(victim), UUID.fromString(death), HeadType.valueOf(typeName));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public boolean isReviveHead(ItemStack item) {
        return readHead(item) != null;
    }

    public ItemStack createHeart(String victimName, int amount) {
        Component name = victimName == null || victimName.isBlank()
                ? Text.mm("<white>Heart</white>")
                : Text.mm("<white>Heart of <victim></white>", "victim", victimName);
        List<Component> lore = List.of(
                Text.item("<gray>Right-click to gain <white>+1 heart</white>.</gray>"),
                Text.item("<dark_gray>Up to the maximum.</dark_gray>")
        );
        ItemStack item = heartIcon(name, lore);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(keyKind, PersistentDataType.STRING, KIND_HEART);
        item.setItemMeta(meta);
        item.setAmount(Math.max(1, Math.min(amount, item.getType().getMaxStackSize())));
        return item;
    }

    /**
     * A Heart-shaped menu icon with the same configured look, without gameplay persistent data.
     */
    public ItemStack heartIcon(Component name, List<Component> lore) {
        ItemStack item = new ItemStack(settings().getHeartMaterial());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.item(name));
        meta.lore(lore);
        if (settings().getHeartCustomModelData() >= 0) {
            meta.setCustomModelData(settings().getHeartCustomModelData());
        }
        if (settings().isHeartGlint()) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    public boolean isHeart(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        return KIND_HEART.equals(item.getItemMeta().getPersistentDataContainer()
                .get(keyKind, PersistentDataType.STRING));
    }
}
