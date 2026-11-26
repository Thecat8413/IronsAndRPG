package com.fantasyfools.ironsrpgbridge.bridge.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatBridgeMathTest {

    private static final double EPS = 1.0e-5;

    @Test
    void critChanceAndDamageNormalizeHundredAndOneBasedScales() {
        // 100-based Spell Power critical_chance: 105.0 => 5%, 125.0 => 25%, 90.0 => 0%
        assertEquals(0.05, CritBridgeHandler.normalizeCritChance(105.0, 100.0), EPS);
        assertEquals(0.25, CritBridgeHandler.normalizeCritChance(125.0, 100.0), EPS);
        assertEquals(0.0, CritBridgeHandler.normalizeCritChance(90.0, 100.0), EPS);

        // 1.0-based scale
        assertEquals(0.30, CritBridgeHandler.normalizeCritChance(0.30, 0.05), EPS);

        // critical_damage: 150.0 => 1.5x, 210.0 => 2.1x, floor at 1.0x
        assertEquals(1.5, CritBridgeHandler.normalizeCritDamageMultiplier(150.0, 100.0), EPS);
        assertEquals(2.1, CritBridgeHandler.normalizeCritDamageMultiplier(210.0, 100.0), EPS);
        assertEquals(1.0, CritBridgeHandler.normalizeCritDamageMultiplier(80.0, 100.0), EPS);
        assertEquals(1.75, CritBridgeHandler.normalizeCritDamageMultiplier(1.75, 1.5), EPS);
    }

    @Test
    void critDamageAndHealBonusScaleCorrectly() {
        assertEquals(15.0F, CritBridgeHandler.calculateCritDamage(10.0F, 1.5), 1.0e-4F);
        assertEquals(10.0F, CritBridgeHandler.calculateCritDamage(10.0F, 1.0), 1.0e-4F);

        // SpellHealEvent does not allow setHealAmount, so bonus heal is (multiplier - 1.0) * baseHeal
        assertEquals(4.0F, CritBridgeHandler.calculateBonusCritHeal(8.0F, 1.5), 1.0e-4F);
        assertEquals(0.0F, CritBridgeHandler.calculateBonusCritHeal(8.0F, 1.0), 1.0e-4F);
        assertEquals(0.0F, CritBridgeHandler.calculateBonusCritHeal(0.0F, 2.0), 1.0e-4F);
    }

    @Test
    void magicResistParityScalesAndClampsAtConfiguredMax() {
        // Baseline 1.0 general + 1.0 school -> unchanged
        assertEquals(20.0F, ResistBridgeHandler.calculateResistedDamage(20.0F, 1.0, 1.0, 0.85), 1.0e-4F);

        // +20% general resist + 25% school resist = 45% reduction -> 55% damage
        assertEquals(11.0F, ResistBridgeHandler.calculateResistedDamage(20.0F, 1.20, 1.25, 0.85), 1.0e-4F);

        // Over-capped resists (e.g. +60% general + 60% school = 120%) clamp to maxReduction 0.85 -> 15% damage
        assertEquals(3.0F, ResistBridgeHandler.calculateResistedDamage(20.0F, 1.60, 1.60, 0.85), 1.0e-4F);

        // Negative resistance / vulnerability (< 1.0) increases damage taken
        assertEquals(25.0F, ResistBridgeHandler.calculateResistedDamage(20.0F, 0.75, 1.0, 0.85), 1.0e-4F);
    }
}
