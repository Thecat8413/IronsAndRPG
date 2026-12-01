package com.fantasyfools.ironsrpgbridge.mixin;

import com.fantasyfools.ironsrpgbridge.bridge.mana.ManaCostCalculator;
import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.internals.SpellParameters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

/**
 * Client-side Mixin appending exact per-spell Iron's Mana costs directly inside
 * Spell Engine's spell detail tooltip block.
 */
@Pseudo
@Mixin(targets = "net.spell_engine.client.gui.SpellTooltip", remap = false)
public abstract class SpellTooltipMixin {

    @Inject(method = "addSpellDetails", at = @At("TAIL"), require = 0)
    private static void ironsRpgBridge$appendManaCost(
            Holder<Spell> spellEntry,
            Player player,
            ItemStack itemStack,
            int indentLevel,
            ArrayList<Component> lines,
            CallbackInfo ci
    ) {
        if (spellEntry == null || lines == null) {
            return;
        }
        DiagLog.once("mixin_spell_tooltip", "MIXIN", "SpellTooltipMixin is ACTIVE on SpellTooltip.addSpellDetails");

        BridgeConfig.ResourceMode mode = BridgeConfig.RESOURCE_MODE.get();
        if (mode == BridgeConfig.ResourceMode.DISABLED) {
            return;
        }

        Spell spell = spellEntry.value();
        ResourceLocation schoolId = SpellEngineManaBridge.extractSchoolId(spell);
        if (!ManaCostCalculator.isBridgedMagicSchool(schoolId)) {
            return;
        }

        String indent = " ".repeat(Math.max(0, indentLevel));
        int runeCount = SpellEngineManaBridge.extractRuneCount(spell);
        float castDuration = SpellEngineManaBridge.extractCastDuration(spell);
        float castCost = ManaCostCalculator.calculateCastCost(runeCount, castDuration, mode);

        lines.add(Component.literal(indent)
                .append(Component.translatable(
                        "tooltip.irons_rpg_bridge.mana_cost",
                        String.format("%.0f", Math.ceil(castCost))
                ))
                .withStyle(ChatFormatting.AQUA));

        if (SpellParameters.isChanneled(spell)) {
            float channelTickCost = ManaCostCalculator.calculateChannelTickCost(mode);
            if (channelTickCost > 0.0F) {
                lines.add(Component.literal(indent)
                        .append(Component.translatable(
                                "tooltip.irons_rpg_bridge.mana_cost_channel",
                                String.format("%.1f", channelTickCost)
                        ))
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
        }
    }
}
