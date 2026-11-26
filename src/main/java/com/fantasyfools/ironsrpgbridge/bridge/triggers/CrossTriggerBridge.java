package com.fantasyfools.ironsrpgbridge.bridge.triggers;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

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
        Long last = LAST_TRIGGER_GAME_TIME.get(player.getUUID());
        if (last != null && (now - last) < cooldown) {
            return;
        }
        LAST_TRIGGER_GAME_TIME.put(player.getUUID(), now);

        dispatchSpellEngineCastTrigger(player, event);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_TRIGGER_GAME_TIME.remove(event.getEntity().getUUID());
    }

    /**
     * Evaluates Spell Engine {@code SPELL_CAST} passive triggers for the casting player.
     *
     * <p>TODO: Invoke Spell Engine's {@code TriggerHelper.processTriggers(...)} (or equivalent
     * 1.10.9+1.21.1 trigger API) once the Spell Engine dependency jar is resolved in Gradle.
     */
    private static void dispatchSpellEngineCastTrigger(ServerPlayer player, SpellOnCastEvent event) {
        IronsRpgBridgeMod.LOGGER.trace(
                "Cross-triggering Spell Engine SPELL_CAST passives for {} (Iron's spell={})",
                player.getGameProfile().getName(),
                event.getSpellId()
        );
    }
}
