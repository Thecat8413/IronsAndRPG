package com.fantasyfools.ironsrpgbridge.bridge.mana;

import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge.ManaPaymentResult;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig.ResourceMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManaBridgeTest {

    private static final List<String> DEFAULT_SCHOOLS = List.of(
            "spell_power:fire",
            "spell_power:frost",
            "spell_power:arcane",
            "spell_power:healing",
            "spell_power:lightning",
            "spell_power:soul",
            "spell_power:air",
            "spell_power:earth",
            "spell_power:generic",
            "spell_power:nature",
            "spell_power:water",
            "spell_power:blood_element",
            "spell_power:corruption_element",
            "spell_power:nature_element",
            "spell_power:sound_element",
            "spell_power:water_element",
            "spell_power:wind_element"
    );

    @Test
    void schoolAllowlistIncludesMagicAndExcludesPhysicalClasses() {
        for (String magicSchool : DEFAULT_SCHOOLS) {
            assertTrue(ManaCostCalculator.isBridgedMagicSchool(magicSchool, DEFAULT_SCHOOLS),
                    "Expected magic school to be bridged: " + magicSchool);
        }

        // Case-insensitive match
        assertTrue(ManaCostCalculator.isBridgedMagicSchool("SPELL_POWER:FIRE", DEFAULT_SCHOOLS));

        // Physical Archer / Rogue / Warrior / Berserker schools must stay untouched
        assertFalse(ManaCostCalculator.isBridgedMagicSchool("spell_power:physical_melee", DEFAULT_SCHOOLS));
        assertFalse(ManaCostCalculator.isBridgedMagicSchool("spell_power:physical_ranged", DEFAULT_SCHOOLS));
        assertFalse(ManaCostCalculator.isBridgedMagicSchool((String) null, DEFAULT_SCHOOLS));
        assertFalse(ManaCostCalculator.isBridgedMagicSchool("   ", DEFAULT_SCHOOLS));
    }

    @Test
    void manaCostFormulaMatchesSpecAndHybridDiscount() {
        // Default config: base=15, perRune=20, perSecond=10; 1 rune + 1.5s cast => 15 + 20 + 15 = 50
        float standard = ManaCostCalculator.calculateCastCost(
                1, 1.5F, ResourceMode.MANA_FIRST_WAIVE_RUNES, 15.0, 20.0, 10.0);
        assertEquals(50.0F, standard, 1.0e-4F);

        // Hybrid discount halves Mana cost
        float hybrid = ManaCostCalculator.calculateCastCost(
                1, 1.5F, ResourceMode.HYBRID_DISCOUNT, 15.0, 20.0, 10.0);
        assertEquals(25.0F, hybrid, 1.0e-4F);

        // Channel tick cost
        assertEquals(1.5F, ManaCostCalculator.calculateChannelTickCost(ResourceMode.MANA_FIRST_WAIVE_RUNES, 1.5), 1.0e-4F);
        assertEquals(0.75F, ManaCostCalculator.calculateChannelTickCost(ResourceMode.HYBRID_DISCOUNT, 1.5), 1.0e-4F);
    }

    @Test
    void castAttemptMatrixAcrossAllFourResourceModes() {
        // DISABLED & non-magic bypass
        assertEquals(ManaPaymentResult.DISABLED,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.DISABLED, true, 100.0F, 50.0F, true));
        assertEquals(ManaPaymentResult.BYPASSED_NON_MAGIC,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.MANA_FIRST_WAIVE_RUNES, false, 0.0F, 50.0F, false));

        // MANA_FIRST_WAIVE_RUNES: enough mana with 0 runes -> waive runes
        assertEquals(ManaPaymentResult.PAID_BY_MANA_WAIVE_RUNES,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.MANA_FIRST_WAIVE_RUNES, true, 60.0F, 50.0F, false));
        // Insufficient mana + has runes -> fallback to runes
        assertEquals(ManaPaymentResult.FALLBACK_TO_RUNES,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.MANA_FIRST_WAIVE_RUNES, true, 10.0F, 50.0F, true));
        // Insufficient mana + 0 runes -> deny
        assertEquals(ManaPaymentResult.DENIED_INSUFFICIENT_MANA,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.MANA_FIRST_WAIVE_RUNES, true, 10.0F, 50.0F, false));

        // MANA_ONLY: denies even when player has runes
        assertEquals(ManaPaymentResult.PAID_BY_MANA_WAIVE_RUNES,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.MANA_ONLY, true, 50.0F, 50.0F, false));
        assertEquals(ManaPaymentResult.DENIED_INSUFFICIENT_MANA,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.MANA_ONLY, true, 49.9F, 50.0F, true));

        // HYBRID_DISCOUNT: pays discounted mana without waiving runes
        assertEquals(ManaPaymentResult.PAID_BY_MANA_HYBRID,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.HYBRID_DISCOUNT, true, 25.0F, 25.0F, true));
        assertEquals(ManaPaymentResult.DENIED_INSUFFICIENT_MANA,
                SpellEngineManaBridge.evaluateCastAttempt(ResourceMode.HYBRID_DISCOUNT, true, 10.0F, 25.0F, true));
    }

    @Test
    void channeledSpellDrainsSmoothlyUntilDepleted() {
        float manaPool = 5.0F;
        float tickCost = ManaCostCalculator.calculateChannelTickCost(ResourceMode.MANA_FIRST_WAIVE_RUNES, 1.5);
        int ticksSustained = 0;

        while (manaPool >= tickCost) {
            manaPool -= tickCost;
            ticksSustained++;
        }

        // 5.0 -> 3.5 -> 2.0 -> 0.5 (3 ticks drained, stops cleanly before going negative)
        assertEquals(3, ticksSustained);
        assertEquals(0.5F, manaPool, 1.0e-4F);
    }
}
