package com.fantasyfools.ironsrpgbridge.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Optional client-side Mixin scaffold to display exact per-spell Iron's Mana costs directly
 * inside Spell Engine's spell detail tooltip block.
 *
 * <p>Marked {@link Pseudo} until the exact Spell Engine 1.10.9+1.21.1 {@code SpellTooltip}
 * method signatures are verified against the resolved Modrinth jar.
 */
@Pseudo
@Mixin(targets = "net.spell_engine.client.gui.SpellTooltip", remap = false)
public abstract class SpellTooltipMixin {
    // TODO: Inject into SpellTooltip.spellInfo(...) to append exact ManaCostCalculator.calculateCastCost(...)
    // and ManaCostCalculator.calculateChannelTickCost(...) lines per spell entry.
}
