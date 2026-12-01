package com.fantasyfools.ironsrpgbridge.bridge.mana;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.event.SpellEvents;
import net.spell_engine.internals.SpellParameters;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.cost.Ammo;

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
     */
    public static void registerHooks() {
        SpellEvents.CASTING_ATTEMPT.POST.register(args -> {
            if (!(args.caster() instanceof ServerPlayer serverPlayer)) {
                if (DiagLog.isVerboseTickEnabled()) {
                    DiagLog.info("MANA", "CASTING_ATTEMPT.POST ignored non-ServerPlayer caster={}",
                            args.caster() != null ? args.caster().getClass().getSimpleName() : "null");
                }
                return null;
            }
            Spell spell = args.spell().value();
            ResourceLocation spellId = args.spell().unwrapKey().map(k -> k.location()).orElse(null);
            ResourceLocation schoolId = extractSchoolId(spell);
            int runeCount = extractRuneCount(spell);
            float castDuration = extractCastDuration(spell);

            boolean playerHasRunes = Ammo.ammoForSpell(serverPlayer, spell, args.itemStack()).satisfied();
            ManaPaymentResult result = evaluateCastAttempt(
                    serverPlayer, schoolId, runeCount, castDuration, playerHasRunes);
            DiagLog.info("MANA", "CASTING_ATTEMPT.POST player={} spell={} school={} runes={} dur={}s hasRunes={} -> {}",
                    serverPlayer.getScoreboardName(), spellId, schoolId, runeCount, castDuration, playerHasRunes, result);
            if (result == ManaPaymentResult.DENIED_INSUFFICIENT_MANA) {
                return SpellCast.Attempt.none();
            }
            return null;
        });

        SpellEvents.COST_CONSUME.register(args -> {
            if (!(args.caster() instanceof ServerPlayer serverPlayer)) {
                return;
            }
            Spell spell = args.spell().value();
            ResourceLocation spellId = args.spell().unwrapKey().map(k -> k.location()).orElse(null);
            ResourceLocation schoolId = extractSchoolId(spell);
            int runeCount = extractRuneCount(spell);
            float castDuration = extractCastDuration(spell);
            boolean waived = consumeManaForCast(serverPlayer, schoolId, runeCount, castDuration);
            DiagLog.info("MANA", "COST_CONSUME player={} spell={} school={} runes={} dur={}s -> waivedRunes={}",
                    serverPlayer.getScoreboardName(), spellId, schoolId, runeCount, castDuration, waived);
        });

        DiagLog.info("MANA", "SpellEngineManaBridge hooks registered (CASTING_ATTEMPT.POST + COST_CONSUME, mode={})",
                BridgeConfig.RESOURCE_MODE.get());
    }

    public static ResourceLocation extractSchoolId(Spell spell) {
        return spell != null && spell.school != null ? spell.school.id : null;
    }

    public static int extractRuneCount(Spell spell) {
        return spell != null && spell.cost != null && spell.cost.item != null
                ? Math.max(0, spell.cost.item.amount)
                : 0;
    }

    public static float extractCastDuration(Spell spell) {
        return spell != null && spell.active != null && spell.active.cast != null
                ? Math.max(0.0F, spell.active.cast.duration)
                : 0.0F;
    }

    /**
     * Pure state-machine evaluator for Mana payment decisions (directly unit-testable).
     */
    public static ManaPaymentResult evaluateCastAttempt(
            BridgeConfig.ResourceMode mode,
            boolean isMagicSchool,
            float currentMana,
            float manaCost,
            boolean playerHasRunes
    ) {
        if (mode == BridgeConfig.ResourceMode.DISABLED) {
            return ManaPaymentResult.DISABLED;
        }
        if (!isMagicSchool) {
            return ManaPaymentResult.BYPASSED_NON_MAGIC;
        }
        if (currentMana >= manaCost) {
            return mode == BridgeConfig.ResourceMode.HYBRID_DISCOUNT
                    ? ManaPaymentResult.PAID_BY_MANA_HYBRID
                    : ManaPaymentResult.PAID_BY_MANA_WAIVE_RUNES;
        }
        if (mode == BridgeConfig.ResourceMode.MANA_FIRST_WAIVE_RUNES && playerHasRunes) {
            return ManaPaymentResult.FALLBACK_TO_RUNES;
        }
        return ManaPaymentResult.DENIED_INSUFFICIENT_MANA;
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
        boolean isMagic = ManaCostCalculator.isBridgedMagicSchool(schoolId);
        float manaCost = ManaCostCalculator.calculateCastCost(runeCount, castDurationSeconds, mode);
        float currentMana = MagicData.getPlayerMagicData(player).getMana();

        ManaPaymentResult result = evaluateCastAttempt(mode, isMagic, currentMana, manaCost, playerHasRunes);
        if (result == ManaPaymentResult.DENIED_INSUFFICIENT_MANA) {
            sendNotEnoughManaMessage(player, manaCost);
        }
        return result;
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
            DiagLog.info("MANA", "consumeManaForCast skipped player={} school={} mode={} bridged={}",
                    player.getScoreboardName(), schoolId, mode, ManaCostCalculator.isBridgedMagicSchool(schoolId));
            return false;
        }

        float manaCost = ManaCostCalculator.calculateCastCost(runeCount, castDurationSeconds, mode);
        MagicData magicData = MagicData.getPlayerMagicData(player);
        float currentMana = magicData.getMana();
        if (currentMana < manaCost) {
            DiagLog.info("MANA", "consumeManaForCast insufficient mana player={} school={} mana={} cost={} mode={}",
                    player.getScoreboardName(), schoolId, currentMana, manaCost, mode);
            if ((mode == BridgeConfig.ResourceMode.MANA_ONLY || mode == BridgeConfig.ResourceMode.HYBRID_DISCOUNT)
                    && currentMana > 0.0F) {
                magicData.addMana(-currentMana);
                syncMana(player, magicData);
            }
            return false;
        }

        magicData.addMana(-manaCost);
        syncMana(player, magicData);
        DiagLog.info("MANA", "consumeManaForCast DEDUCTED player={} school={} cost={} mana {} -> {}",
                player.getScoreboardName(), schoolId, manaCost, currentMana, magicData.getMana());

        return mode == BridgeConfig.ResourceMode.MANA_FIRST_WAIVE_RUNES
                || mode == BridgeConfig.ResourceMode.MANA_ONLY;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!(serverPlayer instanceof SpellCaster.Player caster)) {
            DiagLog.once("not_spell_caster_player", "MANA",
                    "ServerPlayer does NOT implement SpellCaster.Player ({}); channeling drain inactive!",
                    serverPlayer.getClass().getName());
            return;
        }
        SpellCast.Process process = caster.getSpellCastProcess();
        if (process == null) {
            return;
        }
        Spell spell = process.spell().value();
        if (!SpellParameters.isChanneled(spell)) {
            return;
        }
        ResourceLocation schoolId = extractSchoolId(spell);
        if (!tryDrainChannelMana(serverPlayer, schoolId)) {
            DiagLog.info("MANA", "Channel depleted -> requestClear() for player={} school={}",
                    serverPlayer.getScoreboardName(), schoolId);
            caster.getInteractor().requestClear();
        }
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
            syncMana(player, magicData);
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
