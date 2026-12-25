package dev.headhearts.data;

import java.util.UUID;

public final class PlayerData {
    public enum State {
        ALIVE,
        ELIMINATED,
        FINAL_ELIMINATED
    }

    private final UUID uuid;
    private String name;
    private int hearts;
    private State state = State.ALIVE;
    private UUID activeDeathId;
    private StoredLocation pendingRevive;
    private String skinValue;
    private String skinSignature;
    private String pluginBanReason;

    public PlayerData(UUID uuid, String name, int hearts) {
        this.uuid = uuid;
        this.name = name;
        this.hearts = hearts;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getHearts() {
        return hearts;
    }

    public void setHearts(int hearts) {
        this.hearts = hearts;
    }

    public State getState() {
        return state;
    }

    public void setState(State state) {
        this.state = state;
    }

    public boolean isEliminated() {
        return state != State.ALIVE;
    }

    public UUID getActiveDeathId() {
        return activeDeathId;
    }

    public void setActiveDeathId(UUID activeDeathId) {
        this.activeDeathId = activeDeathId;
    }

    public StoredLocation getPendingRevive() {
        return pendingRevive;
    }

    public void setPendingRevive(StoredLocation pendingRevive) {
        this.pendingRevive = pendingRevive;
    }

    public String getSkinValue() {
        return skinValue;
    }

    public void setSkinValue(String skinValue) {
        this.skinValue = skinValue;
    }

    public String getSkinSignature() {
        return skinSignature;
    }

    public void setSkinSignature(String skinSignature) {
        this.skinSignature = skinSignature;
    }

    public String getPluginBanReason() {
        return pluginBanReason;
    }

    public void setPluginBanReason(String pluginBanReason) {
        this.pluginBanReason = pluginBanReason;
    }
}
