package com.uhcroles.game;

import com.uhcroles.role.Role;
import java.util.UUID;

/**
 * Per-game state tracked for a participant, on top of their normal Bukkit player object.
 */
public final class GamePlayer {

    private final UUID uniqueId;
    private Role role;
    private boolean alive = true;
    private int kills = 0;
    private long abilityReadyAtMillis = 0L;
    private long arrowBoostUntilMillis = 0L;

    public GamePlayer(UUID uniqueId) {
        this.uniqueId = uniqueId;
    }

    public UUID getUniqueId() {
        return this.uniqueId;
    }

    public Role getRole() {
        return this.role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isAlive() {
        return this.alive;
    }

    public void setAlive(boolean alive) {
        this.alive = alive;
    }

    public int getKills() {
        return this.kills;
    }

    public void addKill() {
        this.kills++;
    }

    public boolean isAbilityReady() {
        return System.currentTimeMillis() >= this.abilityReadyAtMillis;
    }

    public long getAbilityCooldownRemainingSeconds() {
        return Math.max(0L, (this.abilityReadyAtMillis - System.currentTimeMillis()) / 1000L);
    }

    public void startAbilityCooldown(int cooldownSeconds) {
        this.abilityReadyAtMillis = System.currentTimeMillis() + (cooldownSeconds * 1000L);
    }

    public boolean hasArrowBoost() {
        return System.currentTimeMillis() < this.arrowBoostUntilMillis;
    }

    public void setArrowBoostUntilMillis(long arrowBoostUntilMillis) {
        this.arrowBoostUntilMillis = arrowBoostUntilMillis;
    }

}
