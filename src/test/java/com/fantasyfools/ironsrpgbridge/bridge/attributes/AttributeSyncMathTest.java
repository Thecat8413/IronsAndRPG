package com.fantasyfools.ironsrpgbridge.bridge.attributes;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AttributeSyncMathTest {

    private static final double EPS = 1.0e-6;

    @Test
    void bidirectionalSyncDoesNotCompoundAcrossTwentyTicks() {
        // External gear modifiers: +10.0 Fire Spell Power, +0.40 Iron's Fire Spell Power, +0.20 Iron's general Spell Power
        ResourceLocation spGearId = ResourceLocation.fromNamespaceAndPath("wizards", "fire_ring");
        ResourceLocation ironsGearId = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "pyromancer_robe");
        ResourceLocation ironsGeneralGearId = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "arcane_amulet");

        ResourceLocation bridgedToIronsId = IronsRpgBridgeMod.id("from_spell_power/irons_spellbooks_fire_spell_power");
        ResourceLocation bridgedToSpId = IronsRpgBridgeMod.id("from_irons/spell_power_fire");

        double spBase = 1.0;
        double ironsBase = 1.0;
        double generalBase = 1.0;

        List<AttributeSyncHandler.ModifierEntry> spMods = new ArrayList<>();
        spMods.add(new AttributeSyncHandler.ModifierEntry(spGearId, 10.0, Operation.ADD_VALUE));

        List<AttributeSyncHandler.ModifierEntry> ironsMods = new ArrayList<>();
        ironsMods.add(new AttributeSyncHandler.ModifierEntry(ironsGearId, 0.40, Operation.ADD_VALUE));

        List<AttributeSyncHandler.ModifierEntry> generalMods = List.of(
                new AttributeSyncHandler.ModifierEntry(ironsGeneralGearId, 0.20, Operation.ADD_VALUE)
        );

        double lastIronsBonus = -1.0;
        double lastSpBonus = -1.0;

        for (int tick = 0; tick < 20; tick++) {
            double rawSp = AttributeSyncHandler.computeRawValue(spBase, spMods, AttributeSyncHandler.IS_BRIDGED_MODIFIER);
            double rawIrons = AttributeSyncHandler.computeRawValue(ironsBase, ironsMods, AttributeSyncHandler.IS_BRIDGED_MODIFIER);
            double rawGeneral = AttributeSyncHandler.computeRawValue(generalBase, generalMods, AttributeSyncHandler.IS_BRIDGED_MODIFIER);

            double toIrons = AttributeSyncHandler.computeSpellPowerToIronsBonus(rawSp, spBase, 0.04, 1.0, 2.0);
            double toSpFromSchool = AttributeSyncHandler.computeIronsToSpellPowerBonus(rawIrons, 15.0, 1.0);
            double toSpFromGeneral = AttributeSyncHandler.computeIronsToSpellPowerBonus(rawGeneral, 15.0, 0.5);
            double totalToSp = toSpFromSchool + toSpFromGeneral;

            // Replace transient modifiers just like AttributeSyncHandler does
            ironsMods.removeIf(m -> m.id().equals(bridgedToIronsId));
            ironsMods.add(new AttributeSyncHandler.ModifierEntry(bridgedToIronsId, toIrons, Operation.ADD_VALUE));

            spMods.removeIf(m -> m.id().equals(bridgedToSpId));
            spMods.add(new AttributeSyncHandler.ModifierEntry(bridgedToSpId, totalToSp, Operation.ADD_VALUE));

            assertEquals(0.40, toIrons, EPS, "Expected +10 SP * 0.04 = +0.40 Iron's bonus at tick " + tick);
            assertEquals(7.50, totalToSp, EPS, "Expected (0.40*15 + 0.20*15*0.5) = +7.50 SP at tick " + tick);

            if (tick > 0) {
                assertEquals(lastIronsBonus, toIrons, EPS);
                assertEquals(lastSpBonus, totalToSp, EPS);
            }
            lastIronsBonus = toIrons;
            lastSpBonus = totalToSp;
        }
    }

    @Test
    void rawAttributeMathAppliesVanillaModifierOrderAndIgnoresBridgedIds() {
        ResourceLocation addId = ResourceLocation.fromNamespaceAndPath("test", "flat");
        ResourceLocation multBaseId = ResourceLocation.fromNamespaceAndPath("test", "mult_base");
        ResourceLocation multTotalId = ResourceLocation.fromNamespaceAndPath("test", "mult_total");
        ResourceLocation bridgedId = IronsRpgBridgeMod.id("from_spell_power/test");

        List<AttributeSyncHandler.ModifierEntry> entries = List.of(
                new AttributeSyncHandler.ModifierEntry(addId, 4.0, Operation.ADD_VALUE),
                new AttributeSyncHandler.ModifierEntry(bridgedId, 999.0, Operation.ADD_VALUE),
                new AttributeSyncHandler.ModifierEntry(multBaseId, 0.5, Operation.ADD_MULTIPLIED_BASE),
                new AttributeSyncHandler.ModifierEntry(bridgedId, 5.0, Operation.ADD_MULTIPLIED_BASE),
                new AttributeSyncHandler.ModifierEntry(multTotalId, 0.2, Operation.ADD_MULTIPLIED_TOTAL),
                new AttributeSyncHandler.ModifierEntry(bridgedId, 10.0, Operation.ADD_MULTIPLIED_TOTAL)
        );

        // (2.0 + 4.0) * (1.0 + 0.5) * (1.0 + 0.2) = 6.0 * 1.5 * 1.2 = 10.8
        double raw = AttributeSyncHandler.computeRawValue(2.0, entries, AttributeSyncHandler.IS_BRIDGED_MODIFIER);
        assertEquals(10.8, raw, EPS);
    }

    @Test
    void splitWeightAndCapsEnforceConfiguredBounds() {
        // Baseline 1.0 Spell Power yields 0 bonus
        assertEquals(0.0, AttributeSyncHandler.computeSpellPowerToIronsBonus(1.0, 1.0, 0.04, 1.0, 2.0), EPS);

        // Arcane -> Ender (0.5x) & Evocation (0.5x)
        double splitIrons = AttributeSyncHandler.computeSpellPowerToIronsBonus(10.0, 0.04, 0.5, 2.0);
        assertEquals(0.20, splitIrons, EPS);

        // Huge Spell Power capped at maxBridgedIronsBonus (2.0)
        double cappedIrons = AttributeSyncHandler.computeSpellPowerToIronsBonus(100.0, 0.04, 1.0, 2.0);
        assertEquals(2.0, cappedIrons, EPS);

        // Negative / sub-baseline Iron's multiplier yields 0 Spell Power
        assertEquals(0.0, AttributeSyncHandler.computeIronsToSpellPowerBonus(0.85, 15.0, 1.0), EPS);
    }

    @Test
    void hasteBridgingHandlesHundredBasedAndOneBasedScalesWithClamp() {
        // +50% haste on 100-based scale (150.0) -> 0.50 above base -> * 0.5 = 0.25 Iron's CDR/cast time reduction
        assertEquals(0.25, AttributeSyncHandler.computeHasteToIronsBonus(150.0, true, 0.5, 0.50), EPS);

        // +200% haste (300.0) -> clamped at 0.50 max bridged bonus
        assertEquals(0.50, AttributeSyncHandler.computeHasteToIronsBonus(300.0, true, 0.5, 0.50), EPS);

        // 1.0-based scale (1.40) -> 0.40 * 0.5 = 0.20
        assertEquals(0.20, AttributeSyncHandler.computeHasteToIronsBonus(1.40, false, 0.5, 0.50), EPS);

        // Iron's cast time 1.30 + CDR 1.50 -> average bonus 0.40 -> +40.0 on 100-based Spell Power haste
        assertEquals(40.0, AttributeSyncHandler.computeIronsToHasteBonus(1.30, 1.50, true), EPS);
        assertEquals(0.40, AttributeSyncHandler.computeIronsToHasteBonus(1.30, 1.50, false), EPS);
    }
}
