package dev.headhearts.game;

import dev.headhearts.data.HeadType;
import dev.headhearts.data.PlayerData;

import java.util.UUID;

/**
 * Pure state transitions for death, revival and heart absorption. No Bukkit calls in this class.
 */
public final class GameRules {
    private GameRules() {
    }

    public record DeathOutcome(int heartsLeft, HeadType headType, boolean finalDeath) {
    }

    public enum HeadUseResult {
        REVIVED_NORMAL,
        REVIVED_FINAL,
        INVALID_STALE,
        FINAL_REQUIRED
    }

    public enum AdminReviveResult {
        REVIVED,
        REVIVED_FINAL,
        NOT_ELIMINATED
    }

    public enum HeartUseResult {
        ABSORBED,
        AT_MAX,
        NOT_ALIVE
    }

    /**
     * Applies a PvP death. The heart is removed at death, so any later revival has that same one-heart deficit.
     */
    public static DeathOutcome applyPvpDeath(PlayerData data) {
        if (data.getState() != PlayerData.State.ALIVE) {
            return null;
        }
        int before = Math.max(1, data.getHearts());
        int after = Math.max(0, before - 1);
        data.setHearts(after);
        data.setActiveDeathId(UUID.randomUUID());
        data.setPendingRevive(null);

        if (after == 0) {
            data.setState(PlayerData.State.FINAL_ELIMINATED);
            return new DeathOutcome(0, HeadType.FINAL, true);
        }
        data.setState(PlayerData.State.ELIMINATED);
        return new DeathOutcome(after, HeadType.NORMAL, false);
    }

    public static HeadUseResult useHead(PlayerData data, UUID deathId, HeadType type, int finalReviveHearts) {
        if (data == null || data.getState() == PlayerData.State.ALIVE || deathId == null) {
            return HeadUseResult.INVALID_STALE;
        }
        if (!deathId.equals(data.getActiveDeathId())) {
            return HeadUseResult.INVALID_STALE;
        }

        if (data.getState() == PlayerData.State.FINAL_ELIMINATED) {
            if (type != HeadType.FINAL) {
                return HeadUseResult.FINAL_REQUIRED;
            }
            data.setHearts(Math.max(1, finalReviveHearts));
            data.setState(PlayerData.State.ALIVE);
            data.setActiveDeathId(null);
            return HeadUseResult.REVIVED_FINAL;
        }

        // A normal elimination can only be revived by its own normal head.
        if (type != HeadType.NORMAL) {
            return HeadUseResult.INVALID_STALE;
        }
        if (data.getHearts() < 1) {
            data.setHearts(1);
        }
        data.setState(PlayerData.State.ALIVE);
        data.setActiveDeathId(null);
        return HeadUseResult.REVIVED_NORMAL;
    }

    public static AdminReviveResult adminRevive(PlayerData data, int reviveHearts) {
        if (data.getState() == PlayerData.State.ALIVE) {
            return AdminReviveResult.NOT_ELIMINATED;
        }
        boolean wasFinal = data.getState() == PlayerData.State.FINAL_ELIMINATED;
        if (wasFinal || data.getHearts() < 1) {
            data.setHearts(Math.max(1, reviveHearts));
        }
        data.setState(PlayerData.State.ALIVE);
        data.setActiveDeathId(null);
        data.setPendingRevive(null);
        return wasFinal ? AdminReviveResult.REVIVED_FINAL : AdminReviveResult.REVIVED;
    }

    public static HeartUseResult absorbHeart(PlayerData data, int maxHearts) {
        if (data.getState() != PlayerData.State.ALIVE) {
            return HeartUseResult.NOT_ALIVE;
        }
        if (data.getHearts() >= maxHearts) {
            return HeartUseResult.AT_MAX;
        }
        data.setHearts(data.getHearts() + 1);
        return HeartUseResult.ABSORBED;
    }

    /**
     * Makes loaded data self-consistent. Final-dead players always have zero hearts.
     */
    public static void sanitize(PlayerData data, int maxHearts, int startingHearts) {
        int cap = Math.max(1, maxHearts);
        int start = clamp(startingHearts, 1, cap);
        int hearts = clamp(data.getHearts(), 0, cap);

        switch (data.getState()) {
            case ALIVE -> data.setHearts(Math.max(1, hearts == 0 ? start : hearts));
            case ELIMINATED -> {
                if (hearts < 1) {
                    data.setState(PlayerData.State.FINAL_ELIMINATED);
                    data.setHearts(0);
                } else {
                    data.setHearts(hearts);
                }
            }
            case FINAL_ELIMINATED -> data.setHearts(0);
        }

        if (data.isEliminated() && data.getActiveDeathId() == null) {
            data.setActiveDeathId(UUID.randomUUID());
        }
        if (!data.isEliminated()) {
            data.setActiveDeathId(null);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
