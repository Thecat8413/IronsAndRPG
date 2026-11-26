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
        if (schoolId == null || schoolId.isBlank()) {
            return false;
        }
        List<? extends String> allowlist = BridgeConfig.BRIDGED_MAGIC_SCHOOLS.get();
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
        double base = BridgeConfig.BASE_MANA_PER_SPELL.get();
        double perRune = BridgeConfig.MANA_PER_RUNE.get();
        double perSecond = BridgeConfig.MANA_PER_CAST_SECOND.get();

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
        double perTick = BridgeConfig.MANA_PER_CHANNEL_TICK.get();
        if (mode == BridgeConfig.ResourceMode.HYBRID_DISCOUNT) {
            perTick *= HYBRID_DISCOUNT_MULTIPLIER;
        }
        return (float) Math.max(0.0, perTick);
    }
}
