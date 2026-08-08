package com.uhcroles.listener;

import com.uhcroles.UHCRolesPlugin;
import com.uhcroles.apollo.ApolloIntegration;
import com.uhcroles.game.GameManager;
import com.uhcroles.game.GamePlayer;
import com.uhcroles.game.GameState;
import com.uhcroles.role.Role;
import com.uhcroles.role.RoleAbilities;
import org.bukkit.GameMode;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class PlayerListener implements Listener {

    private final UHCRolesPlugin plugin;
    private final GameManager gameManager;
    private final ApolloIntegration apollo;
    private final RoleAbilities roleAbilities;

    public PlayerListener(UHCRolesPlugin plugin) {
        this.plugin = plugin;
        this.gameManager = plugin.getGameManager();
        this.apollo = plugin.getApolloIntegration();
        this.roleAbilities = plugin.getRoleAbilities();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        this.gameManager.handleQuit(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        if (!this.gameManager.isParticipant(victim.getUniqueId())) {
            return;
        }

        event.setDeathMessage(null);
        this.gameManager.onPlayerDeath(victim, victim.getKiller());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (!this.gameManager.isParticipant(player.getUniqueId())) {
            return;
        }
        if (this.gameManager.getState() == GameState.WAITING || this.gameManager.getState() == GameState.ENDED) {
            return;
        }

        event.setRespawnLocation(this.gameManager.getSpectatorRespawnLocation());
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> player.setGameMode(GameMode.SPECTATOR));
    }

    @EventHandler
    public void onFallDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        GamePlayer gamePlayer = this.gameManager.getGamePlayer(player.getUniqueId());
        if (gamePlayer != null && gamePlayer.getRole() == Role.PARATROOPER) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }

        Player attacker = this.resolveAttacker(event);

        if (attacker != null && this.gameManager.isParticipant(victim.getUniqueId()) && this.gameManager.isParticipant(attacker.getUniqueId())) {
            GameState state = this.gameManager.getState();
            if (state == GameState.WAITING || state == GameState.COUNTDOWN || state == GameState.GRACE_PERIOD) {
                event.setCancelled(true);
                return;
            }
        }

        if (attacker != null && event.getDamager() instanceof Arrow) {
            GamePlayer shooterGamePlayer = this.gameManager.getGamePlayer(attacker.getUniqueId());
            if (shooterGamePlayer != null && shooterGamePlayer.getRole() == Role.ARCHER && shooterGamePlayer.hasArrowBoost()) {
                event.setDamage(event.getDamage() * 1.5D);
            }
        }
    }

    private Player resolveAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) {
            return player;
        }
        if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }

    @EventHandler
    public void onAbilityTrigger(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        GamePlayer gamePlayer = this.gameManager.getGamePlayer(player.getUniqueId());
        if (gamePlayer == null || !gamePlayer.isAlive() || gamePlayer.getRole() == null) {
            return;
        }

        GameState state = this.gameManager.getState();
        if (state != GameState.GRACE_PERIOD && state != GameState.ACTIVE && state != GameState.DEATHMATCH) {
            return;
        }

        if (player.getInventory().getHeldItemSlot() != Role.ABILITY_SLOT) {
            return;
        }

        Role role = gamePlayer.getRole();
        if (event.getItem() == null || event.getItem().getType() != role.getIcon()) {
            return;
        }

        event.setCancelled(true);

        if (!gamePlayer.isAbilityReady()) {
            player.sendMessage("§cAptitude encore en recharge: " + gamePlayer.getAbilityCooldownRemainingSeconds() + "s");
            return;
        }

        gamePlayer.startAbilityCooldown(role.getCooldownSeconds());
        this.roleAbilities.activate(player, gamePlayer, role);
        this.apollo.showAbilityCooldown(player, role);
        player.sendMessage("§aAptitude activee : §e" + role.getDisplayName());
    }

}
