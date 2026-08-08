package com.uhcroles;

import com.uhcroles.apollo.ApolloIntegration;
import com.uhcroles.command.UHCCommand;
import com.uhcroles.game.GameManager;
import com.uhcroles.game.GameState;
import com.uhcroles.listener.PlayerListener;
import com.uhcroles.role.RoleAbilities;
import org.bukkit.plugin.java.JavaPlugin;

public final class UHCRolesPlugin extends JavaPlugin {

    private ApolloIntegration apolloIntegration;
    private RoleAbilities roleAbilities;
    private GameManager gameManager;

    @Override
    public void onEnable() {
        this.saveDefaultConfig();

        this.apolloIntegration = new ApolloIntegration(this);
        this.roleAbilities = new RoleAbilities(this);
        this.gameManager = new GameManager(this);

        UHCCommand command = new UHCCommand(this);
        this.getCommand("uhc").setExecutor(command);
        this.getCommand("uhc").setTabCompleter(command);

        this.getServer().getPluginManager().registerEvents(new PlayerListener(this), this);

        if (this.apolloIntegration.isAvailable()) {
            this.getLogger().info("Apollo-Bukkit detecte : titres, notifications, cooldowns, bordure et waypoints Lunar Client actives.");
        } else {
            this.getLogger().warning("Apollo-Bukkit introuvable : le mini-jeu fonctionne, mais sans les effets visuels Lunar Client. Installe-le pour l'experience complete.");
        }
    }

    @Override
    public void onDisable() {
        if (this.gameManager != null && this.gameManager.getState() != GameState.WAITING) {
            this.gameManager.stop(this.getServer().getConsoleSender());
        }
    }

    public ApolloIntegration getApolloIntegration() {
        return this.apolloIntegration;
    }

    public RoleAbilities getRoleAbilities() {
        return this.roleAbilities;
    }

    public GameManager getGameManager() {
        return this.gameManager;
    }

}
