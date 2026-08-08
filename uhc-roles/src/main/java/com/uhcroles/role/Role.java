package com.uhcroles.role;

import java.awt.Color;
import org.bukkit.Material;

/**
 * A role assigned to a player at the start of a UHC Roles game. Each role has a passive
 * effect applied for the whole game and one active ability, triggered by right-clicking
 * the role's item, that is gated by a cooldown.
 */
public enum Role {

    SPEEDSTER(
        "Speedster",
        "Toujours plus rapide. Actif: rafale de vitesse.",
        Material.SUGAR,
        new Color(0x55FFFF),
        45,
        6
    ),
    TANK(
        "Tank",
        "Plus de vie que la moyenne. Actif: resistance temporaire.",
        Material.IRON_CHESTPLATE,
        new Color(0xAAAAAA),
        60,
        6
    ),
    ASSASSIN(
        "Assassin",
        "Frappe dans l'ombre. Actif: invisibilite.",
        Material.FERMENTED_SPIDER_EYE,
        new Color(0x555555),
        90,
        8
    ),
    HEALER(
        "Guerisseur",
        "Se soigne dans le temps. Actif: soin instantane.",
        Material.GOLDEN_APPLE,
        new Color(0xFF55FF),
        60,
        5
    ),
    MINER(
        "Mineur",
        "Mine plus vite. Actif: frenesie de minage.",
        Material.DIAMOND_PICKAXE,
        new Color(0x55FF55),
        75,
        8
    ),
    ARCHER(
        "Archer",
        "Fleches infinies. Actif: tir renforce.",
        Material.BOW,
        new Color(0xFFAA00),
        60,
        10
    ),
    ENDERMAN(
        "Enderman",
        "Se teleporte sur de courtes distances. Actif: teleportation.",
        Material.ENDER_PEARL,
        new Color(0xAA00AA),
        20,
        0
    ),
    PARATROOPER(
        "Parachutiste",
        "Insensible aux chutes. Actif: chute plumee.",
        Material.FEATHER,
        new Color(0xFFFFFF),
        45,
        6
    );

    /**
     * Hotbar slot the ability-trigger item is placed in. 1.8.8 has no item tagging API
     * (PersistentDataContainer is 1.14+), so the ability item is identified by convention:
     * whatever is in this slot for a player with an assigned role is their ability item.
     */
    public static final int ABILITY_SLOT = 8;

    private final String displayName;
    private final String description;
    private final Material icon;
    private final Color color;
    private final int cooldownSeconds;
    private final int abilityDurationSeconds;

    Role(String displayName, String description, Material icon, Color color, int cooldownSeconds, int abilityDurationSeconds) {
        this.displayName = displayName;
        this.description = description;
        this.icon = icon;
        this.color = color;
        this.cooldownSeconds = cooldownSeconds;
        this.abilityDurationSeconds = abilityDurationSeconds;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public String getDescription() {
        return this.description;
    }

    public Material getIcon() {
        return this.icon;
    }

    public Color getColor() {
        return this.color;
    }

    public int getCooldownSeconds() {
        return this.cooldownSeconds;
    }

    public int getAbilityDurationSeconds() {
        return this.abilityDurationSeconds;
    }

}
