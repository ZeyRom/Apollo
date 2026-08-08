package com.uhcroles.command;

import com.uhcroles.UHCRolesPlugin;
import com.uhcroles.game.GameManager;
import com.uhcroles.game.GamePlayer;
import com.uhcroles.role.Role;
import com.uhcroles.util.Messages;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class UHCCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of("join", "leave", "start", "stop", "role", "roles");

    private final GameManager gameManager;

    public UHCCommand(UHCRolesPlugin plugin) {
        this.gameManager = plugin.getGameManager();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Messages.PREFIX + "§7/uhc <join|leave|start|stop|role|roles>");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "join" -> this.requirePlayer(sender, this.gameManager::join);
            case "leave" -> this.requirePlayer(sender, this.gameManager::leave);
            case "start" -> {
                if (this.requirePermission(sender)) {
                    this.gameManager.requestStart(sender);
                }
            }
            case "stop" -> {
                if (this.requirePermission(sender)) {
                    this.gameManager.stop(sender);
                }
            }
            case "role" -> this.requirePlayer(sender, this::sendOwnRole);
            case "roles" -> this.sendRoleList(sender);
            default -> sender.sendMessage(Messages.PREFIX + "§7/uhc <join|leave|start|stop|role|roles>");
        }

        return true;
    }

    private void requirePlayer(CommandSender sender, java.util.function.Consumer<Player> action) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Messages.PREFIX + "§cCommande reservee aux joueurs.");
            return;
        }
        action.accept(player);
    }

    private boolean requirePermission(CommandSender sender) {
        if (!sender.hasPermission("uhcroles.admin")) {
            sender.sendMessage(Messages.PREFIX + "§cTu n'as pas la permission.");
            return false;
        }
        return true;
    }

    private void sendOwnRole(Player player) {
        GamePlayer gamePlayer = this.gameManager.getGamePlayer(player.getUniqueId());
        if (gamePlayer == null) {
            player.sendMessage(Messages.PREFIX + "§cTu n'es pas dans la partie.");
            return;
        }
        if (gamePlayer.getRole() == null) {
            player.sendMessage(Messages.PREFIX + "§7Ton role sera revele au debut de la partie.");
            return;
        }

        Role role = gamePlayer.getRole();
        player.sendMessage(Messages.PREFIX + "§7Ton role : §e" + role.getDisplayName());
        player.sendMessage("§7" + role.getDescription());
        player.sendMessage("§7Aptitude prete: " + (gamePlayer.isAbilityReady() ? "§aoui" : "§c" + gamePlayer.getAbilityCooldownRemainingSeconds() + "s"));
    }

    private void sendRoleList(CommandSender sender) {
        sender.sendMessage(Messages.PREFIX + "§7Roles disponibles :");
        for (Role role : Role.values()) {
            sender.sendMessage("§e" + role.getDisplayName() + " §8- §7" + role.getDescription());
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }

        List<String> matches = new ArrayList<>();
        for (String subcommand : SUBCOMMANDS) {
            if (subcommand.startsWith(args[0].toLowerCase())) {
                matches.add(subcommand);
            }
        }
        return matches;
    }

}
