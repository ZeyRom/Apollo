package com.uhcroles.role;

import com.uhcroles.UHCRolesPlugin;
import com.uhcroles.game.GamePlayer;
import com.uhcroles.util.Messages;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * Applies each {@link Role}'s passive effect and handles activation of its active ability.
 * Kept as plain switch-based logic rather than per-enum-constant subclasses since there are
 * only a handful of roles and most of the behaviour is a couple of lines of Bukkit API calls.
 *
 * <p>Targets the 1.8.8 Bukkit API: no Attribute API (1.9+), no Particle enum (1.9+),
 * no slow falling potion (1.13+) - everything here sticks to what existed back then.</p>
 */
public final class RoleAbilities {

    private static final double TANK_BONUS_HEALTH = 8.0D;
    private static final double DEFAULT_MAX_HEALTH = 20.0D;

    private final UHCRolesPlugin plugin;

    public RoleAbilities(UHCRolesPlugin plugin) {
        this.plugin = plugin;
    }

    public void applyPassive(Player player, Role role) {
        switch (role) {
            case SPEEDSTER -> player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 0, true), true);
            case MINER -> player.addPotionEffect(new PotionEffect(PotionEffectType.FAST_DIGGING, Integer.MAX_VALUE, 1, true), true);
            case TANK -> {
                if (player.getMaxHealth() < DEFAULT_MAX_HEALTH + TANK_BONUS_HEALTH) {
                    player.setMaxHealth(DEFAULT_MAX_HEALTH + TANK_BONUS_HEALTH);
                    player.setHealth(player.getMaxHealth());
                }
            }
            default -> {
                // no baseline passive effect for this role
            }
        }
    }

    public void clearPassive(Player player, Role role) {
        player.removePotionEffect(PotionEffectType.SPEED);
        player.removePotionEffect(PotionEffectType.FAST_DIGGING);

        if (role == Role.TANK) {
            if (player.getHealth() > DEFAULT_MAX_HEALTH) {
                player.setHealth(DEFAULT_MAX_HEALTH);
            }
            player.setMaxHealth(DEFAULT_MAX_HEALTH);
        }
    }

    /**
     * Activates {@code role}'s ability for {@code player}. Assumes the caller has already
     * verified the ability is off cooldown.
     */
    public void activate(Player player, GamePlayer gamePlayer, Role role) {
        int durationTicks = role.getAbilityDurationSeconds() * 20;

        switch (role) {
            case SPEEDSTER -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 2, false), true);
                this.plugin.getServer().getScheduler().runTaskLater(this.plugin,
                    () -> this.applyPassive(player, Role.SPEEDSTER), durationTicks + 1L);
            }
            case TANK -> player.addPotionEffect(new PotionEffect(PotionEffectType.DAMAGE_RESISTANCE, durationTicks, 1, false), true);
            case ASSASSIN -> player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, durationTicks, 0, false), true);
            case HEALER -> {
                player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + 8.0D));
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 5 * 20, 1, false), true);
            }
            case MINER -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.FAST_DIGGING, durationTicks, 2, false), true);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 0, false), true);
                this.plugin.getServer().getScheduler().runTaskLater(this.plugin,
                    () -> this.applyPassive(player, Role.MINER), durationTicks + 1L);
            }
            case ARCHER -> {
                gamePlayer.setArrowBoostUntilMillis(System.currentTimeMillis() + (role.getAbilityDurationSeconds() * 1000L));
                player.sendMessage(Messages.PREFIX + "§6Vos prochaines fleches infligent plus de degats pendant " + role.getAbilityDurationSeconds() + "s !");
            }
            case ENDERMAN -> this.blink(player);
            case PARATROOPER -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP, durationTicks, 4, false), true);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks, 1, false), true);
            }
        }
    }

    private void blink(Player player) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().normalize();

        Location destination = player.getLocation();
        for (double distance = 0.5D; distance <= 6.0D; distance += 0.5D) {
            Location point = eye.clone().add(direction.clone().multiply(distance));
            Block block = point.getBlock();
            if (block.getType().isSolid()) {
                break;
            }
            destination = point;
        }

        destination.setYaw(player.getLocation().getYaw());
        destination.setPitch(player.getLocation().getPitch());
        player.teleport(destination);
    }

}
