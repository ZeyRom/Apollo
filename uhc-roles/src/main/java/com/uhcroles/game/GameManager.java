package com.uhcroles.game;

import com.uhcroles.UHCRolesPlugin;
import com.uhcroles.apollo.ApolloIntegration;
import com.uhcroles.role.Role;
import com.uhcroles.role.RoleAbilities;
import com.uhcroles.util.Messages;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

/**
 * Drives the whole lifecycle of one UHC Roles game: lobby, countdown, role assignment,
 * grace period, border shrinking, deathmatch and victory. Only one game runs at a time.
 */
public final class GameManager {

    private static final double DEFAULT_BORDER_SIZE = 60_000_000.0D;

    private final UHCRolesPlugin plugin;
    private final ApolloIntegration apollo;
    private final RoleAbilities roleAbilities;
    private final Random random = new Random();

    private final Map<UUID, GamePlayer> gamePlayers = new LinkedHashMap<>();
    private GameState state = GameState.WAITING;

    private String worldName;
    private int minPlayers;
    private int countdownSeconds;
    private int gracePeriodSeconds;
    private double scatterRadius;
    private double borderInitialRadius;
    private double borderFinalRadius;
    private int shrinkStartDelaySeconds;
    private int shrinkDurationSeconds;
    private int deathmatchThreshold;

    private int countdownRemaining;
    private BukkitTask countdownTask;
    private BukkitTask heartbeatTask;

    public GameManager(UHCRolesPlugin plugin) {
        this.plugin = plugin;
        this.apollo = plugin.getApolloIntegration();
        this.roleAbilities = plugin.getRoleAbilities();
        this.reloadConfig();
    }

    public void reloadConfig() {
        FileConfiguration config = this.plugin.getConfig();

        this.worldName = config.getString("world", "world");
        this.minPlayers = Math.max(1, config.getInt("min-players", 2));
        this.countdownSeconds = config.getInt("countdown-seconds", 30);
        this.gracePeriodSeconds = config.getInt("grace-period-seconds", 300);
        this.scatterRadius = config.getDouble("scatter-radius", 250.0D);
        this.borderInitialRadius = config.getDouble("border-initial-radius", 300.0D);
        this.borderFinalRadius = config.getDouble("border-final-radius", 30.0D);
        this.shrinkStartDelaySeconds = config.getInt("border-shrink-start-delay-seconds", 300);
        this.shrinkDurationSeconds = config.getInt("border-shrink-duration-seconds", 900);
        this.deathmatchThreshold = config.getInt("deathmatch-player-threshold", 4);
    }

    // ------------------------------------------------------------------
    // World / location helpers
    // ------------------------------------------------------------------

    public World getWorld() {
        World world = Bukkit.getWorld(this.worldName);
        if (world == null && !Bukkit.getWorlds().isEmpty()) {
            world = Bukkit.getWorlds().get(0);
        }
        return world;
    }

    private Location getCenter() {
        return this.getWorld().getSpawnLocation();
    }

    public Location getLobbySpawn() {
        FileConfiguration config = this.plugin.getConfig();
        if (config.getBoolean("lobby.set", false)) {
            return new Location(this.getWorld(),
                config.getDouble("lobby.x"), config.getDouble("lobby.y"), config.getDouble("lobby.z"));
        }
        return this.getCenter();
    }

    // ------------------------------------------------------------------
    // Lobby
    // ------------------------------------------------------------------

    public GameState getState() {
        return this.state;
    }

    public GamePlayer getGamePlayer(UUID uuid) {
        return this.gamePlayers.get(uuid);
    }

    public boolean isParticipant(UUID uuid) {
        return this.gamePlayers.containsKey(uuid);
    }

    public int getParticipantCount() {
        return this.gamePlayers.size();
    }

    public boolean join(Player player) {
        if (this.state != GameState.WAITING) {
            player.sendMessage(Messages.PREFIX + "§cLa partie a deja commence, tu ne peux plus rejoindre.");
            return false;
        }
        if (this.gamePlayers.containsKey(player.getUniqueId())) {
            player.sendMessage(Messages.PREFIX + "§cTu es deja dans la partie.");
            return false;
        }

        this.gamePlayers.put(player.getUniqueId(), new GamePlayer(player.getUniqueId()));
        player.teleport(this.getLobbySpawn());
        player.setGameMode(GameMode.ADVENTURE);

        Bukkit.broadcastMessage(Messages.PREFIX + "§e" + player.getName() + " §7a rejoint la partie ! §8(" + this.gamePlayers.size() + "/" + this.minPlayers + " min.)");
        return true;
    }

    public boolean leave(Player player) {
        if (this.state != GameState.WAITING) {
            player.sendMessage(Messages.PREFIX + "§cImpossible de quitter une partie en cours.");
            return false;
        }
        if (this.gamePlayers.remove(player.getUniqueId()) == null) {
            player.sendMessage(Messages.PREFIX + "§cTu n'es pas dans la partie.");
            return false;
        }

        Bukkit.broadcastMessage(Messages.PREFIX + "§e" + player.getName() + " §7a quitte la partie.");
        return true;
    }

    public boolean requestStart(CommandSender sender) {
        if (this.state != GameState.WAITING) {
            sender.sendMessage(Messages.PREFIX + "§cUne partie est deja en cours.");
            return false;
        }
        if (this.gamePlayers.size() < this.minPlayers) {
            sender.sendMessage(Messages.PREFIX + "§cIl faut au moins " + this.minPlayers + " joueurs (" + this.gamePlayers.size() + " actuellement).");
            return false;
        }

        this.startCountdown();
        return true;
    }

    public void stop(CommandSender sender) {
        if (this.state == GameState.WAITING) {
            sender.sendMessage(Messages.PREFIX + "§cAucune partie en cours.");
            return;
        }

        this.cancelTasks();
        this.apollo.resetEveryone();

        for (UUID uuid : this.gamePlayers.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            GamePlayer gamePlayer = this.gamePlayers.get(uuid);
            if (gamePlayer.getRole() != null) {
                this.roleAbilities.clearPassive(player, gamePlayer.getRole());
            }
            this.resetToLobby(player);
        }

        this.resetWorldBorder();
        this.gamePlayers.clear();
        this.state = GameState.WAITING;

        Bukkit.broadcastMessage(Messages.PREFIX + "§cLa partie a ete annulee.");
    }

    // ------------------------------------------------------------------
    // Countdown -> role assignment -> grace period
    // ------------------------------------------------------------------

    private void startCountdown() {
        this.state = GameState.COUNTDOWN;
        this.countdownRemaining = this.countdownSeconds;

        Bukkit.broadcastMessage(Messages.PREFIX + "§aLa partie va commencer dans " + this.countdownSeconds + " secondes !");

        this.countdownTask = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, () -> {
            if (this.countdownRemaining <= 0) {
                this.cancelCountdown();
                this.beginGame();
                return;
            }

            if (this.countdownRemaining <= 5 || this.countdownRemaining % 10 == 0) {
                Bukkit.broadcastMessage(Messages.PREFIX + "§e" + this.countdownRemaining + "...");
                this.apollo.broadcastTitle(String.valueOf(this.countdownRemaining), null, Color.YELLOW);
            }

            this.countdownRemaining--;
        }, 0L, 20L);
    }

    private void cancelCountdown() {
        if (this.countdownTask != null) {
            this.countdownTask.cancel();
            this.countdownTask = null;
        }
    }

    private void beginGame() {
        this.state = GameState.GRACE_PERIOD;

        List<UUID> participants = new ArrayList<>(this.gamePlayers.keySet());
        List<Role> rolePool = this.buildRolePool(participants.size());
        List<Location> scatterPoints = this.scatterLocations(participants.size());

        for (int i = 0; i < participants.size(); i++) {
            UUID uuid = participants.get(i);
            Player player = Bukkit.getPlayer(uuid);
            GamePlayer gamePlayer = this.gamePlayers.get(uuid);
            Role role = rolePool.get(i);
            gamePlayer.setRole(role);
            gamePlayer.setAlive(true);

            if (player == null) {
                continue;
            }

            player.teleport(scatterPoints.get(i));
            player.setGameMode(GameMode.SURVIVAL);
            player.getInventory().clear();
            player.setHealth(player.getMaxHealth());
            player.setFoodLevel(20);
            player.setFireTicks(0);

            this.roleAbilities.applyPassive(player, role);
            this.giveAbilityItem(player, role);
            this.apollo.sendRoleReveal(player, role);
        }

        this.applyWorldBorder(this.borderInitialRadius, 0, false, Color.WHITE);

        Bukkit.broadcastMessage(Messages.PREFIX + "§aLes roles ont ete distribues ! §7PVP desactive pendant " + (this.gracePeriodSeconds / 60) + " minutes.");
        this.apollo.broadcastTitle("Grace Period", "PVP desactive pendant " + (this.gracePeriodSeconds / 60) + " min", Color.GREEN);

        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, this::activateGame, this.gracePeriodSeconds * 20L);
        this.startHeartbeat();
    }

    private List<Role> buildRolePool(int playerCount) {
        List<Role> pool = new ArrayList<>();
        List<Role> shuffledRoles = new ArrayList<>(java.util.Arrays.asList(Role.values()));

        while (pool.size() < playerCount) {
            Collections.shuffle(shuffledRoles, this.random);
            pool.addAll(shuffledRoles);
        }

        return pool.subList(0, playerCount);
    }

    private void giveAbilityItem(Player player, Role role) {
        ItemStack item = new ItemStack(role.getIcon());
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§6Aptitude: §e" + role.getDisplayName());
        meta.setLore(List.of("§7" + role.getDescription(), "§8Clic droit pour activer"));
        item.setItemMeta(meta);
        player.getInventory().setItem(Role.ABILITY_SLOT, item);
    }

    // ------------------------------------------------------------------
    // Active game / border shrink / deathmatch
    // ------------------------------------------------------------------

    private void activateGame() {
        if (this.state != GameState.GRACE_PERIOD) {
            return;
        }

        this.state = GameState.ACTIVE;
        Bukkit.broadcastMessage(Messages.PREFIX + "§c§lPVP ACTIVE ! §7Que la chasse commence.");
        this.apollo.broadcastTitle("PVP Active !", "Que la chasse commence", Color.RED);

        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, this::shrinkBorder, this.shrinkStartDelaySeconds * 20L);
    }

    private void shrinkBorder() {
        if (this.state != GameState.ACTIVE) {
            return;
        }

        Bukkit.broadcastMessage(Messages.PREFIX + "§cLa bordure commence a retrecir !");
        this.apollo.broadcastTitle("La bordure retrecit !", null, Color.RED);
        this.applyWorldBorder(this.borderFinalRadius, this.shrinkDurationSeconds, true, Color.RED);
    }

    private void applyWorldBorder(double radius, int durationSeconds, boolean animated, Color color) {
        Location center = this.getCenter();
        WorldBorder border = this.getWorld().getWorldBorder();
        border.setCenter(center);
        if (animated) {
            border.setSize(radius * 2, durationSeconds);
        } else {
            border.setSize(radius * 2);
        }

        this.apollo.displayBorder(this.getWorld().getName(), center.getX(), center.getZ(), radius, durationSeconds * 20, animated, color);
    }

    private void resetWorldBorder() {
        WorldBorder border = this.getWorld().getWorldBorder();
        border.setCenter(this.getWorld().getSpawnLocation());
        border.setSize(DEFAULT_BORDER_SIZE);
        this.apollo.resetBorder();
    }

    private void triggerDeathmatch() {
        if (this.state != GameState.ACTIVE) {
            return;
        }
        this.state = GameState.DEATHMATCH;

        Bukkit.broadcastMessage(Messages.PREFIX + "§c§lDEATHMATCH ! §7Tous les survivants sont rassembles.");
        this.apollo.broadcastTitle("DEATHMATCH", "Le combat final commence", Color.RED);

        this.applyWorldBorder(this.borderFinalRadius, 0, false, Color.RED);

        List<Player> alive = this.getAlivePlayers();
        double radius = Math.max(5.0D, this.borderFinalRadius * 0.6D);
        Location center = this.getCenter();

        for (int i = 0; i < alive.size(); i++) {
            double angle = (2 * Math.PI * i) / Math.max(1, alive.size());
            double x = center.getX() + radius * Math.cos(angle);
            double z = center.getZ() + radius * Math.sin(angle);
            int y = this.getWorld().getHighestBlockYAt((int) x, (int) z) + 1;
            alive.get(i).teleport(new Location(this.getWorld(), x, y, z));
        }
    }

    // ------------------------------------------------------------------
    // Death / respawn / win condition
    // ------------------------------------------------------------------

    public void onPlayerDeath(Player victim, Player killer) {
        GamePlayer gamePlayer = this.gamePlayers.get(victim.getUniqueId());
        if (gamePlayer == null || !gamePlayer.isAlive()) {
            return;
        }

        gamePlayer.setAlive(false);
        if (gamePlayer.getRole() != null) {
            this.roleAbilities.clearPassive(victim, gamePlayer.getRole());
        }
        this.apollo.resetPlayer(victim);

        String victimRole = gamePlayer.getRole() != null ? gamePlayer.getRole().getDisplayName() : "?";
        if (killer != null && !killer.equals(victim)) {
            GamePlayer killerGamePlayer = this.gamePlayers.get(killer.getUniqueId());
            String killerRole = "?";
            if (killerGamePlayer != null) {
                killerGamePlayer.addKill();
                killerRole = killerGamePlayer.getRole() != null ? killerGamePlayer.getRole().getDisplayName() : "?";
            }
            Bukkit.broadcastMessage(Messages.PREFIX + "§c" + victim.getName() + " §7(" + victimRole + ") a ete elimine par §c" + killer.getName() + " §7(" + killerRole + ")");
        } else {
            Bukkit.broadcastMessage(Messages.PREFIX + "§c" + victim.getName() + " §7(" + victimRole + ") a ete elimine.");
        }

        this.checkWinCondition();
    }

    public void handleQuit(Player player) {
        GamePlayer gamePlayer = this.gamePlayers.get(player.getUniqueId());
        if (gamePlayer == null) {
            return;
        }

        if (this.state == GameState.WAITING) {
            this.gamePlayers.remove(player.getUniqueId());
            return;
        }

        if (gamePlayer.isAlive()) {
            gamePlayer.setAlive(false);
            if (gamePlayer.getRole() != null) {
                this.roleAbilities.clearPassive(player, gamePlayer.getRole());
            }
            Bukkit.broadcastMessage(Messages.PREFIX + "§7" + player.getName() + " a quitte le serveur et est elimine.");
            this.checkWinCondition();
        }
    }

    public Location getSpectatorRespawnLocation() {
        Location center = this.getCenter().clone();
        center.setY(Math.min(this.getWorld().getMaxHeight() - 5, center.getY() + 40));
        return center;
    }

    private List<Player> getAlivePlayers() {
        List<Player> alive = new ArrayList<>();
        for (Map.Entry<UUID, GamePlayer> entry : this.gamePlayers.entrySet()) {
            if (!entry.getValue().isAlive()) {
                continue;
            }
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) {
                alive.add(player);
            }
        }
        return alive;
    }

    private void checkWinCondition() {
        if (this.state != GameState.GRACE_PERIOD && this.state != GameState.ACTIVE && this.state != GameState.DEATHMATCH) {
            return;
        }

        List<Player> alive = this.getAlivePlayers();
        if (alive.size() > 1) {
            return;
        }

        this.endGame(alive.isEmpty() ? null : alive.get(0));
    }

    private void endGame(Player winner) {
        this.state = GameState.ENDED;
        this.cancelTasks();

        if (winner != null) {
            GamePlayer gamePlayer = this.gamePlayers.get(winner.getUniqueId());
            String roleName = gamePlayer != null && gamePlayer.getRole() != null ? gamePlayer.getRole().getDisplayName() : "?";
            Bukkit.broadcastMessage(Messages.PREFIX + "§6§l" + winner.getName() + " §7(" + roleName + ") §aremporte la partie !");
            this.apollo.broadcastTitle(winner.getName() + " gagne !", roleName, Color.YELLOW);
        } else {
            Bukkit.broadcastMessage(Messages.PREFIX + "§7La partie se termine sans vainqueur.");
            this.apollo.broadcastTitle("Partie terminee", null, Color.GRAY);
        }

        for (UUID uuid : this.gamePlayers.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            GamePlayer gamePlayer = this.gamePlayers.get(uuid);
            if (gamePlayer.getRole() != null) {
                this.roleAbilities.clearPassive(player, gamePlayer.getRole());
            }
        }

        this.apollo.resetEveryone();
        this.resetWorldBorder();

        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            for (UUID uuid : new ArrayList<>(this.gamePlayers.keySet())) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null) {
                    this.resetToLobby(player);
                }
            }
            this.gamePlayers.clear();
            this.state = GameState.WAITING;
            Bukkit.broadcastMessage(Messages.PREFIX + "§7Retour au lobby. Utilisez §e/uhc join §7pour rejouer.");
        }, 10 * 20L);
    }

    private void resetToLobby(Player player) {
        player.setGameMode(GameMode.ADVENTURE);
        player.getInventory().clear();
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.teleport(this.getLobbySpawn());
    }

    // ------------------------------------------------------------------
    // Heartbeat: spectator waypoints + deathmatch/win polling
    // ------------------------------------------------------------------

    private void startHeartbeat() {
        this.heartbeatTask = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, () -> {
            if (this.state == GameState.ACTIVE) {
                List<Player> alive = this.getAlivePlayers();
                if (alive.size() <= this.deathmatchThreshold) {
                    this.triggerDeathmatch();
                }
            }

            if (this.state == GameState.ACTIVE || this.state == GameState.DEATHMATCH || this.state == GameState.GRACE_PERIOD) {
                List<Player> alive = this.getAlivePlayers();
                for (Map.Entry<UUID, GamePlayer> entry : this.gamePlayers.entrySet()) {
                    if (entry.getValue().isAlive()) {
                        continue;
                    }
                    Player spectator = Bukkit.getPlayer(entry.getKey());
                    if (spectator != null) {
                        this.apollo.updateSpectatorWaypoints(spectator, alive);
                    }
                }
            }
        }, 100L, 100L);
    }

    private void cancelTasks() {
        this.cancelCountdown();
        if (this.heartbeatTask != null) {
            this.heartbeatTask.cancel();
            this.heartbeatTask = null;
        }
    }

    // ------------------------------------------------------------------
    // Scatter
    // ------------------------------------------------------------------

    private List<Location> scatterLocations(int count) {
        List<Location> points = new ArrayList<>();
        Location center = this.getCenter();
        World world = this.getWorld();

        for (int i = 0; i < count; i++) {
            double angle = ((2 * Math.PI * i) / count) + this.random.nextDouble();
            double distance = this.scatterRadius * Math.sqrt(0.3D + (0.7D * this.random.nextDouble()));

            int x = (int) (center.getX() + (distance * Math.cos(angle)));
            int z = (int) (center.getZ() + (distance * Math.sin(angle)));
            int y = world.getHighestBlockYAt(x, z) + 1;

            points.add(new Location(world, x + 0.5D, y, z + 0.5D));
        }

        return points;
    }

}
