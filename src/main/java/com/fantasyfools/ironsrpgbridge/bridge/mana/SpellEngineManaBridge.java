package com.fantasyfools.ironsrpgbridge.bridge.mana;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Coordinates Tier 2 Mana-for-Runes execution between Spell Engine cast attempts / cost consumption
 * and Iron's Spells {@link MagicData}.
 *
 * <p>Spell Engine cooldowns remain active so spells cannot be spammed when Mana waives runes.
 */
public final class SpellEngineManaBridge {

    public enum ManaPaymentResult {
        /** Mana paid the spell cost; suppress Spell Engine rune item consumption. */
        PAID_BY_MANA_WAIVE_RUNES,
        /** Mana paid a discounted share in HYBRID_DISCOUNT mode; normal rune consumption still applies. */
        PAID_BY_MANA_HYBRID,
        /** Mana was insufficient, but MANA_FIRST_WAIVE_RUNES allows falling back to runes. */
        FALLBACK_TO_RUNES,
        /** Cast must be cancelled because Mana was insufficient (and no rune fallback is permitted). */
        DENIED_INSUFFICIENT_MANA,
        /** Spell school is not in the bridged magic allowlist (e.g. Archer/Rogue/Warrior). */
        BYPASSED_NON_MAGIC,
        /** Bridge is disabled via config. */
        DISABLED
    }

    private SpellEngineManaBridge() {
    }

    /**
     * Registers Spell Engine event callbacks during {@code FMLCommonSetupEvent}.
     *
     * <p>TODO: Wire directly to {@code net.spell_engine.api.event.SpellEvents.CASTING_ATTEMPT}
     * and {@code COST_CONSUME} (or the exact 1.10.9+1.21.1 event names) once Spell Engine's jar
     * is resolved by Gradle, delegating to {@link #evaluateCastAttempt} and {@link #consumeManaForCast}.
     */
    public static void registerHooks() {
        IronsRpgBridgeMod.LOGGER.debug("SpellEngineManaBridge hooks initialized (mode={})",
                BridgeConfig.RESOURCE_MODE.get());
    }

    /**
     * Pre-cast check used by Spell Engine's casting attempt hook and {@code SpellCostMixin}.
     */
    public static ManaPaymentResult evaluateCastAttempt(
            ServerPlayer player,
            ResourceLocation schoolId,
            int runeCount,
            float castDurationSeconds,
            boolean playerHasRunes
    ) {
        BridgeConfig.ResourceMode mode = BridgeConfig.RESOURCE_MODE.get();
        if (mode == BridgeConfig.ResourceMode.DISABLED) {
            return ManaPaymentResult.DISABLED;
        }
        if (!ManaCostCalculator.isBridgedMagicSchool(schoolId)) {
            return ManaPaymentResult.BYPASSED_NON_MAGIC;
        }

        float manaCost = ManaCostCalculator.calculateCastCost(runeCount, castDurationSeconds, mode);
        float currentMana = MagicData.getPlayerMagicData(player).getMana();

        if (currentMana >= manaCost) {
            return mode == BridgeConfig.ResourceMode.HYBRID_DISCOUNT
                    ? ManaPaymentResult.PAID_BY_MANA_HYBRID
                    : ManaPaymentResult.PAID_BY_MANA_WAIVE_RUNES;
        }

        if (mode == BridgeConfig.ResourceMode.MANA_FIRST_WAIVE_RUNES && playerHasRunes) {
            return ManaPaymentResult.FALLBACK_TO_RUNES;
        }

        sendNotEnoughManaMessage(player, manaCost);
        return ManaPaymentResult.DENIED_INSUFFICIENT_MANA;
    }

    /**
     * Deducts Iron's Mana on the server and syncs the updated mana pool to the client HUD.
     *
     * @return true if Mana paid the cost and rune consumption should be waived.
     */
    public static boolean consumeManaForCast(
            ServerPlayer player,
            ResourceLocation schoolId,
            int runeCount,
            float castDurationSeconds
    ) {
        BridgeConfig.ResourceMode mode = BridgeConfig.RESOURCE_MODE.get();
        if (mode == BridgeConfig.ResourceMode.DISABLED || !ManaCostCalculator.isBridgedMagicSchool(schoolId)) {
            return false;
        }

        float manaCost = ManaCostCalculator.calculateCastCost(runeCount, castDurationSeconds, mode);
        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData.getMana() < manaCost) {
            return false;
        }

        magicData.addMana(-manaCost);
        syncMana(player, magicData);

        return mode == BridgeConfig.ResourceMode.MANA_FIRST_WAIVE_RUNES
                || mode == BridgeConfig.ResourceMode.MANA_ONLY;
    }

    /**
     * Drains per-tick Mana for channeled Spell Engine spells (e.g. Arcane Beam / Ray of Frost).
     *
     * @return true if the channel can continue, false if Mana is depleted and the channel should stop.
     */
    public static boolean tryDrainChannelMana(ServerPlayer player, ResourceLocation schoolId) {
        BridgeConfig.ResourceMode mode = BridgeConfig.RESOURCE_MODE.get();
        if (mode == BridgeConfig.ResourceMode.DISABLED || !ManaCostCalculator.isBridgedMagicSchool(schoolId)) {
            return true;
        }

        float tickCost = ManaCostCalculator.calculateChannelTickCost(mode);
        if (tickCost <= 0.0F) {
            return true;
        }

        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData.getMana() < tickCost) {
            sendNotEnoughManaMessage(player, tickCost);
            return false;
        }

        magicData.addMana(-tickCost);
        // Sync every 4 ticks during channels to keep HUD smooth without packet spam
        if (player.tickCount % 4 == 0) {
            syncMana(player, magicData);
        }
        return true;
    }

    private static void syncMana(ServerPlayer player, MagicData magicData) {
        PacketDistributor.sendToPlayer(player, new SyncManaPacket(magicData));
    }

    private static void sendNotEnoughManaMessage(ServerPlayer player, float requiredMana) {
        Component message = Component.translatable(
                "message.irons_rpg_bridge.not_enough_mana",
                String.format("%.0f", Math.ceil(requiredMana))
        ).withStyle(ChatFormatting.AQUA);
        player.displayClientMessage(message, true);
    }
}
