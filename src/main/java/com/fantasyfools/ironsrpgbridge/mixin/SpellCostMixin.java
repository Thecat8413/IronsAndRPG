package com.fantasyfools.ironsrpgbridge.mixin;

import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Mixin scaffold for bypassing Spell Engine's rune inventory check and rune consumption
 * when Iron's Mana pays the spell cost in {@code MANA_FIRST_WAIVE_RUNES} or {@code MANA_ONLY} mode.
 *
 * <p>Marked {@link Pseudo} until the exact Spell Engine 1.10.9+1.21.1 {@code SpellHelper} method
 * signatures (e.g. {@code attemptCasting} / {@code ammoForSpell} / {@code consumeSpellCost}) are
 * verified against the resolved Modrinth jar.
 *
 * @see SpellEngineManaBridge
 */
@Pseudo
@Mixin(targets = "net.spell_engine.internals.SpellHelper", remap = false)
public abstract class SpellCostMixin {
    // TODO: Inject into SpellHelper's rune/ammo check and cost consumption methods to delegate to
    // SpellEngineManaBridge.evaluateCastAttempt(...) and SpellEngineManaBridge.consumeManaForCast(...).
}
