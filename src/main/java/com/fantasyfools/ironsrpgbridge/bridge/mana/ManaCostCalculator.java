package com.fantasyfools.ironsrpgbridge.bridge.mana;

import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Converts Spell Engine rune & cast duration costs into Iron's Spells Mana costs,
 * filtering out non-magical schools (e.g. PHYSICAL_MELEE, PHYSICAL_RANGED).
 */
public final class ManaCostCalculator {

    private static final double HYBRID_DISCOUNT_MULTIPLIER = 0.5;

    private ManaCostCalculator() {
    }

    /**
     * Returns true only when the Spell Engine school ID is present in the configured
     * {@code bridgedMagicSchools} allowlist. Physical classes are never bridged.
     */
    public static boolean isBridgedMagicSchool(ResourceLocation schoolId) {
        if (schoolId == null) {
            return false;
        }
        return isBridgedMagicSchool(schoolId.toString());
    }

    public static boolean isBridgedMagicSchool(String schoolId) {
        return isBridgedMagicSchool(schoolId, BridgeConfig.BRIDGED_MAGIC_SCHOOLS.get());
    }

    public static boolean isBridgedMagicSchool(String schoolId, List<? extends String> allowlist) {
        if (schoolId == null || schoolId.isBlank() || allowlist == null) {
            return false;
        }
        for (String allowed : allowlist) {
            if (schoolId.equalsIgnoreCase(allowed)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Computes the upfront Iron's Mana cost for a Spell Engine spell cast:
     * {@code baseManaPerSpell + (runeItemCount * manaPerRune) + (castDurationSeconds * manaPerCastSecond)}.
     */
    public static float calculateCastCost(int runeItemCount, float castDurationSeconds, BridgeConfig.ResourceMode mode) {
        return calculateCastCost(
                runeItemCount,
                castDurationSeconds,
                mode,
                BridgeConfig.BASE_MANA_PER_SPELL.get(),
                BridgeConfig.MANA_PER_RUNE.get(),
                BridgeConfig.MANA_PER_CAST_SECOND.get()
        );
    }

    public static float calculateCastCost(
            int runeItemCount,
            float castDurationSeconds,
            BridgeConfig.ResourceMode mode,
            double base,
            double perRune,
            double perSecond
    ) {
        double total = base
                + (Math.max(0, runeItemCount) * perRune)
                + (Math.max(0.0F, castDurationSeconds) * perSecond);

        if (mode == BridgeConfig.ResourceMode.HYBRID_DISCOUNT) {
            total *= HYBRID_DISCOUNT_MULTIPLIER;
        }

        return (float) Math.max(0.0, total);
    }

    /**
     * Computes the per-tick Iron's Mana drain for channeled Spell Engine spells.
     */
    public static float calculateChannelTickCost(BridgeConfig.ResourceMode mode) {
        return calculateChannelTickCost(mode, BridgeConfig.MANA_PER_CHANNEL_TICK.get());
    }

    public static float calculateChannelTickCost(BridgeConfig.ResourceMode mode, double perTick) {
        double cost = perTick;
        if (mode == BridgeConfig.ResourceMode.HYBRID_DISCOUNT) {
            cost *= HYBRID_DISCOUNT_MULTIPLIER;
        }
        return (float) Math.max(0.0, cost);
    }
}
