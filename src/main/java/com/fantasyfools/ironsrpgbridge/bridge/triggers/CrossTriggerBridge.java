package com.fantasyfools.ironsrpgbridge.bridge.triggers;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.spell_engine.internals.SpellTriggers;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridges Iron's Spells casts into Spell Engine's passive trigger system so RPG Series
 * Skill Tree passives (e.g. "On spell cast, gain X") can proc from Iron's Spells.
 */
public final class CrossTriggerBridge {

    private static final Map<UUID, Long> LAST_TRIGGER_GAME_TIME = new ConcurrentHashMap<>();

    private CrossTriggerBridge() {
    }

    @SubscribeEvent
    public static void onIronsSpellCast(SpellOnCastEvent event) {
        if (!BridgeConfig.ALLOW_IRONS_CASTS_TO_PROC_SPELL_ENGINE_PASSIVES.get()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        long now = player.level().getGameTime();
        long cooldown = BridgeConfig.CROSS_TRIGGER_COOLDOWN_TICKS.get();
        if (!shouldAllowTrigger(player.getUUID(), now, cooldown)) {
            DiagLog.info("TRIGGER", "SpellOnCastEvent cooldown-blocked player={} spell={} gameTime={} cd={}",
                    player.getScoreboardName(), event.getSpellId(), now, cooldown);
            return;
        }

        DiagLog.info("TRIGGER", "SpellOnCastEvent -> SpellTriggers.onSpellCast player={} spell={}",
                player.getScoreboardName(), event.getSpellId());
        dispatchSpellEngineCastTrigger(player, event);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearPlayer(event.getEntity().getUUID());
    }

    public static boolean shouldAllowTrigger(UUID playerId, long gameTime, long cooldownTicks) {
        Long last = LAST_TRIGGER_GAME_TIME.get(playerId);
        if (last != null && (gameTime - last) < cooldownTicks) {
            return false;
        }
        LAST_TRIGGER_GAME_TIME.put(playerId, gameTime);
        return true;
    }

    public static void clearPlayer(UUID playerId) {
        LAST_TRIGGER_GAME_TIME.remove(playerId);
    }

    private static void dispatchSpellEngineCastTrigger(ServerPlayer player, SpellOnCastEvent event) {
        if (player == null) {
            return;
        }
        IronsRpgBridgeMod.LOGGER.trace(
                "Cross-triggering Spell Engine SPELL_CAST passives for {} (Iron's spell={})",
                player.getGameProfile().getName(),
                event.getSpellId()
        );
        SpellTriggers.onSpellCast(player, null, List.of());
    }
}
