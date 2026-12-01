package com.fantasyfools.ironsrpgbridge.mixin;

import com.fantasyfools.ironsrpgbridge.bridge.mana.ManaCostCalculator;
import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge;
import com.fantasyfools.ironsrpgbridge.client.ClientManaAccess;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.internals.cost.Ammo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Bypasses Spell Engine's rune inventory check and rune consumption when Iron's Mana
 * pays the spell cost in {@code MANA_FIRST_WAIVE_RUNES} or {@code MANA_ONLY} mode.
 */
@Pseudo
@Mixin(value = Ammo.class, remap = false)
public abstract class SpellCostMixin {

    @Inject(method = "ammoForSpell", at = @At("HEAD"), cancellable = true)
    private static void ironsRpgBridge$waiveRunesWhenManaPays(
            Player player,
            Spell spell,
            ItemStack casterStack,
            CallbackInfoReturnable<Ammo.Result> cir
    ) {
        if (player == null || spell == null) {
            return;
        }
        BridgeConfig.ResourceMode mode = BridgeConfig.RESOURCE_MODE.get();
        if (mode != BridgeConfig.ResourceMode.MANA_FIRST_WAIVE_RUNES
                && mode != BridgeConfig.ResourceMode.MANA_ONLY) {
            return;
        }

        ResourceLocation schoolId = SpellEngineManaBridge.extractSchoolId(spell);
        if (!ManaCostCalculator.isBridgedMagicSchool(schoolId)) {
            return;
        }

        int runeCount = SpellEngineManaBridge.extractRuneCount(spell);
        float castDuration = SpellEngineManaBridge.extractCastDuration(spell);
        float manaCost = ManaCostCalculator.calculateCastCost(runeCount, castDuration, mode);

        float currentMana;
        if (player instanceof ServerPlayer serverPlayer) {
            currentMana = MagicData.getPlayerMagicData(serverPlayer).getMana();
        } else if (player.level().isClientSide()) {
            currentMana = ClientManaAccess.getPlayerMana();
        } else {
            return;
        }

        if (currentMana >= manaCost) {
            cir.setReturnValue(new Ammo.Result(true, null, 0, List.of()));
        }
    }
}
