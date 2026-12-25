package dev.headhearts.game;

import com.destroystokyo.paper.profile.PlayerProfile;
import dev.headhearts.HeadHeartsPlugin;
import dev.headhearts.data.PlayerData;
import io.papermc.paper.ban.BanListType;
import org.bukkit.BanEntry;
import org.bukkit.Bukkit;
import org.bukkit.ban.ProfileBanList;
import org.bukkit.entity.Player;

import java.util.Date;
import java.util.UUID;

/**
 * Elimination bans use Paper's profile ban list. An existing ban is never overwritten,
 * and pardon only removes the entry this plugin wrote.
 */
public final class BanService {
    public static final String SOURCE = "HeadHearts";

    public enum PardonResult {
        PARDONED,
        STILL_BANNED
    }

    private final HeadHeartsPlugin plugin;

    public BanService(HeadHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    public String rawReason(boolean finalDeath) {
        return plugin.getMessages().legacyRaw(finalDeath ? "eliminated.final-ban-reason" : "eliminated.ban-reason");
    }

    public void scheduleBan(UUID uuid) {
        plugin.getServer().getScheduler().runTask(plugin, () -> enforceBan(uuid));
    }

    /**
     * Adds the elimination ban only when the profile has no ban at all. If another plugin or
     * staff already banned the player, that entry is left untouched and still keeps them out.
     */
    public void enforceBan(UUID uuid) {
        PlayerData data = plugin.getStore().get(uuid);
        if (data == null || !data.isEliminated()) {
            return;
        }
        if (data.getPluginBanReason() == null) {
            data.setPluginBanReason(rawReason(data.getState() == PlayerData.State.FINAL_ELIMINATED));
            plugin.getStore().save();
        }

        Player online = Bukkit.getPlayer(uuid);
        PlayerProfile profile = plugin.getItems().profileFor(data, online);
        try {
            ProfileBanList banList = Bukkit.getBanList(BanListType.PROFILE);
            BanEntry<PlayerProfile> existing = banList.getBanEntry(profile);
            if (existing == null) {
                banList.addBan(profile, data.getPluginBanReason(), (Date) null, SOURCE);
            }
        } catch (Exception exception) {
            plugin.getLogger().severe("Could not ban " + data.getName() + ": " + exception.getMessage());
        }

        if (online != null && online.isOnline()) {
            String loginKey = data.getState() == PlayerData.State.FINAL_ELIMINATED
                    ? "eliminated.login-final"
                    : "eliminated.login";
            online.kick(plugin.getMessages().raw(loginKey));
        }
    }

    public PardonResult pardon(PlayerData data) {
        String ourReason = data.getPluginBanReason();
        try {
            Player online = Bukkit.getPlayer(data.getUuid());
            PlayerProfile profile = plugin.getItems().profileFor(data, online);
            ProfileBanList banList = Bukkit.getBanList(BanListType.PROFILE);
            BanEntry<PlayerProfile> entry = banList.getBanEntry(profile);
            PardonResult result = PardonResult.PARDONED;
            if (entry != null) {
                if (ourReason != null && ourReason.equals(entry.getReason())) {
                    banList.pardon(profile);
                } else {
                    result = PardonResult.STILL_BANNED;
                }
            }
            data.setPluginBanReason(null);
            return result;
        } catch (Exception exception) {
            plugin.getLogger().severe("Could not pardon " + data.getName() + ": " + exception.getMessage());
            data.setPluginBanReason(null);
            return PardonResult.STILL_BANNED;
        }
    }
}
