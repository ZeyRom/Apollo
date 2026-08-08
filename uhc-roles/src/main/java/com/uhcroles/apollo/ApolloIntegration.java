package com.uhcroles.apollo;

import com.lunarclient.apollo.Apollo;
import com.lunarclient.apollo.common.cuboid.Cuboid2D;
import com.lunarclient.apollo.common.icon.ItemStackIcon;
import com.lunarclient.apollo.common.location.ApolloBlockLocation;
import com.lunarclient.apollo.module.border.Border;
import com.lunarclient.apollo.module.border.BorderModule;
import com.lunarclient.apollo.module.cooldown.Cooldown;
import com.lunarclient.apollo.module.cooldown.CooldownModule;
import com.lunarclient.apollo.module.nametag.Nametag;
import com.lunarclient.apollo.module.nametag.NametagModule;
import com.lunarclient.apollo.module.notification.Notification;
import com.lunarclient.apollo.module.notification.NotificationModule;
import com.lunarclient.apollo.module.title.Title;
import com.lunarclient.apollo.module.title.TitleModule;
import com.lunarclient.apollo.module.title.TitleType;
import com.lunarclient.apollo.module.waypoint.Waypoint;
import com.lunarclient.apollo.module.waypoint.WaypointModule;
import com.lunarclient.apollo.player.ApolloPlayer;
import com.lunarclient.apollo.recipients.Recipients;
import com.uhcroles.role.Role;
import java.awt.Color;
import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Central place for every call into the Apollo API. Every method degrades to a silent
 * no-op when the {@code Apollo-Bukkit} plugin isn't installed/enabled, so the UHC game
 * itself works fine without it - Apollo only adds the extra client-side polish for
 * players running Lunar Client.
 */
public final class ApolloIntegration {

    private static final String BORDER_ID = "uhcroles-border";

    private final Plugin plugin;

    public ApolloIntegration(Plugin plugin) {
        this.plugin = plugin;
    }

    public boolean isAvailable() {
        return this.plugin.getServer().getPluginManager().isPluginEnabled("Apollo-Bukkit");
    }

    private Optional<ApolloPlayer> apolloPlayer(Player player) {
        if (!this.isAvailable()) {
            return Optional.empty();
        }
        try {
            return Apollo.getPlayerManager().getPlayer(player.getUniqueId());
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    private void safely(Runnable action) {
        if (!this.isAvailable()) {
            return;
        }
        try {
            action.run();
        } catch (Exception exception) {
            this.plugin.getLogger().warning("Apollo call failed: " + exception);
        }
    }

    private static TextColor color(Color awt) {
        return TextColor.color(awt.getRGB() & 0xFFFFFF);
    }

    // ------------------------------------------------------------------
    // Role reveal
    // ------------------------------------------------------------------

    public void sendRoleReveal(Player player, Role role) {
        this.safely(() -> this.apolloPlayer(player).ifPresent(apolloPlayer -> {
            TitleModule titleModule = Apollo.getModuleManager().getModule(TitleModule.class);

            titleModule.displayTitle(apolloPlayer, Title.builder()
                .type(TitleType.TITLE)
                .message(Component.text("Ton role : ", TextColor.color(0xFFFFFF))
                    .append(Component.text(role.getDisplayName(), color(role.getColor())).decorate(TextDecoration.BOLD)))
                .scale(1.2f)
                .displayTime(Duration.ofMillis(3500L))
                .fadeInTime(Duration.ofMillis(500L))
                .fadeOutTime(Duration.ofMillis(500L))
                .build());

            titleModule.displayTitle(apolloPlayer, Title.builder()
                .type(TitleType.SUBTITLE)
                .message(Component.text(role.getDescription(), TextColor.color(0xAAAAAA)))
                .scale(1.0f)
                .displayTime(Duration.ofMillis(3500L))
                .fadeInTime(Duration.ofMillis(500L))
                .fadeOutTime(Duration.ofMillis(500L))
                .build());
        }));

        this.broadcastNotification(
            player.getName() + " est " + role.getDisplayName() + " !",
            role.getDescription()
        );

        this.overrideNametag(player, role);
    }

    // ------------------------------------------------------------------
    // Phase announcements
    // ------------------------------------------------------------------

    public void broadcastTitle(String title, String subtitle, Color titleColor) {
        this.safely(() -> {
            TitleModule titleModule = Apollo.getModuleManager().getModule(TitleModule.class);
            Recipients everyone = Recipients.ofEveryone();

            titleModule.displayTitle(everyone, Title.builder()
                .type(TitleType.TITLE)
                .message(Component.text(title, color(titleColor)).decorate(TextDecoration.BOLD))
                .scale(1.3f)
                .displayTime(Duration.ofMillis(3000L))
                .fadeInTime(Duration.ofMillis(400L))
                .fadeOutTime(Duration.ofMillis(600L))
                .build());

            if (subtitle != null && !subtitle.isEmpty()) {
                titleModule.displayTitle(everyone, Title.builder()
                    .type(TitleType.SUBTITLE)
                    .message(Component.text(subtitle, TextColor.color(0xCCCCCC)))
                    .scale(1.0f)
                    .displayTime(Duration.ofMillis(3000L))
                    .fadeInTime(Duration.ofMillis(400L))
                    .fadeOutTime(Duration.ofMillis(600L))
                    .build());
            }
        });
    }

    public void broadcastNotification(String title, String description) {
        this.safely(() -> {
            NotificationModule notificationModule = Apollo.getModuleManager().getModule(NotificationModule.class);

            notificationModule.displayNotification(Recipients.ofEveryone(), Notification.builder()
                .titleComponent(Component.text(title))
                .descriptionComponent(Component.text(description))
                .displayTime(Duration.ofMillis(4000L))
                .build());
        });
    }

    // ------------------------------------------------------------------
    // Ability cooldown HUD
    // ------------------------------------------------------------------

    public void showAbilityCooldown(Player player, Role role) {
        this.safely(() -> this.apolloPlayer(player).ifPresent(apolloPlayer -> {
            CooldownModule cooldownModule = Apollo.getModuleManager().getModule(CooldownModule.class);

            cooldownModule.displayCooldown(apolloPlayer, Cooldown.builder()
                .name("uhcroles-ability")
                .duration(Duration.ofSeconds(role.getCooldownSeconds()))
                .icon(ItemStackIcon.builder().itemName(role.getIcon().name()).build())
                .build());
        }));
    }

    // ------------------------------------------------------------------
    // Legacy (1.7-1.12) border visuals - mirrors the real Bukkit WorldBorder
    // ------------------------------------------------------------------

    public void displayBorder(String world, double centerX, double centerZ, double radius, int durationTicks, boolean canShrinkOrExpand, Color borderColor) {
        this.safely(() -> {
            BorderModule borderModule = Apollo.getModuleManager().getModule(BorderModule.class);

            borderModule.displayBorder(Recipients.ofEveryone(), Border.builder()
                .id(BORDER_ID)
                .world(world)
                .cancelEntry(false)
                .cancelExit(false)
                .canShrinkOrExpand(canShrinkOrExpand)
                .color(borderColor)
                .bounds(Cuboid2D.builder()
                    .minX(centerX - radius)
                    .minZ(centerZ - radius)
                    .maxX(centerX + radius)
                    .maxZ(centerZ + radius)
                    .build())
                .durationTicks(durationTicks)
                .build());
        });
    }

    public void resetBorder() {
        this.safely(() -> {
            BorderModule borderModule = Apollo.getModuleManager().getModule(BorderModule.class);
            borderModule.resetBorders(Recipients.ofEveryone());
        });
    }

    // ------------------------------------------------------------------
    // Spectator waypoints
    // ------------------------------------------------------------------

    public void updateSpectatorWaypoints(Player spectator, Collection<Player> aliveTargets) {
        this.safely(() -> this.apolloPlayer(spectator).ifPresent(apolloPlayer -> {
            WaypointModule waypointModule = Apollo.getModuleManager().getModule(WaypointModule.class);
            waypointModule.resetWaypoints(apolloPlayer);

            for (Player target : aliveTargets) {
                if (target.equals(spectator)) {
                    continue;
                }

                Location location = target.getLocation();
                waypointModule.displayWaypoint(apolloPlayer, Waypoint.builder()
                    .name(target.getName())
                    .location(ApolloBlockLocation.builder()
                        .world(location.getWorld().getName())
                        .x(location.getBlockX())
                        .y(location.getBlockY())
                        .z(location.getBlockZ())
                        .build())
                    .color(Color.RED)
                    .preventRemoval(true)
                    .hidden(false)
                    .build());
            }
        }));
    }

    // ------------------------------------------------------------------
    // Nametags
    // ------------------------------------------------------------------

    public void overrideNametag(Player target, Role role) {
        this.safely(() -> {
            NametagModule nametagModule = Apollo.getModuleManager().getModule(NametagModule.class);

            nametagModule.overrideNametag(Recipients.ofEveryone(), target.getUniqueId(), Nametag.builder()
                .lines(java.util.List.of(
                    Component.text("[" + role.getDisplayName() + "] ", color(role.getColor()))
                        .append(Component.text(target.getName(), TextColor.color(0xFFFFFF)))
                ))
                .build());
        });
    }

    // ------------------------------------------------------------------
    // Reset
    // ------------------------------------------------------------------

    public void resetPlayer(Player player) {
        this.safely(() -> this.apolloPlayer(player).ifPresent(apolloPlayer -> {
            Apollo.getModuleManager().getModule(TitleModule.class).resetTitles(apolloPlayer);
            Apollo.getModuleManager().getModule(CooldownModule.class).resetCooldowns(apolloPlayer);
            Apollo.getModuleManager().getModule(WaypointModule.class).resetWaypoints(apolloPlayer);
            Apollo.getModuleManager().getModule(NametagModule.class).resetNametag(apolloPlayer, player.getUniqueId());
        }));
    }

    public void resetEveryone() {
        this.safely(() -> {
            Recipients everyone = Recipients.ofEveryone();
            Apollo.getModuleManager().getModule(TitleModule.class).resetTitles(everyone);
            Apollo.getModuleManager().getModule(CooldownModule.class).resetCooldowns(everyone);
            Apollo.getModuleManager().getModule(WaypointModule.class).resetWaypoints(everyone);
            Apollo.getModuleManager().getModule(NametagModule.class).resetNametags(everyone);
            Apollo.getModuleManager().getModule(BorderModule.class).resetBorders(everyone);
        });
    }

}
