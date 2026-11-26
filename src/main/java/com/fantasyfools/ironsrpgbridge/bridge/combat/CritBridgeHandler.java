package com.fantasyfools.ironsrpgbridge.bridge.combat;

import com.fantasyfools.ironsrpgbridge.bridge.attributes.SchoolMappingRegistry;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import io.redspace.ironsspellbooks.api.events.SpellHealEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * Applies Spell Power critical chance and critical damage scaling to Iron's Spells
 * damage and healing events.
 */
public final class CritBridgeHandler {

    private CritBridgeHandler() {
    }

    @SubscribeEvent
    public static void onIronsSpellDamage(SpellDamageEvent event) {
        if (!BridgeConfig.ENABLE_IRONS_SPELL_CRITS.get()) {
            return;
        }
        if (!(event.getSpellDamageSource().getEntity() instanceof LivingEntity caster)) {
            return;
        }
        if (caster.level().isClientSide() || event.getAmount() <= 0.0F) {
            return;
        }

        double critChance = readCritChance(caster);
        if (critChance <= 0.0 || caster.getRandom().nextDouble() >= critChance) {
            return;
        }

        double critMultiplier = readCritDamageMultiplier(caster);
        if (critMultiplier <= 1.0) {
            return;
        }

        event.setAmount((float) (event.getAmount() * critMultiplier));
        spawnCritFeedback(event.getEntity());
    }

    @SubscribeEvent
    public static void onIronsSpellHeal(SpellHealEvent event) {
        if (!BridgeConfig.ENABLE_IRONS_HEAL_CRITS.get()) {
            return;
        }
        LivingEntity caster = event.getEntity();
        if (caster == null || caster.level().isClientSide() || event.getHealAmount() <= 0.0F) {
            return;
        }

        double critChance = readCritChance(caster);
        if (critChance <= 0.0 || caster.getRandom().nextDouble() >= critChance) {
            return;
        }

        double critMultiplier = readCritDamageMultiplier(caster);
        if (critMultiplier <= 1.0) {
            return;
        }

        event.setHealAmount((float) (event.getHealAmount() * critMultiplier));
        spawnCritFeedback(event.getTargetEntity() != null ? event.getTargetEntity() : caster);
    }

    private static double readCritChance(LivingEntity entity) {
        return SchoolMappingRegistry.getSpellPowerCritChance()
                .map(attr -> normalizePercentageAttribute(entity, attr, 0.05))
                .orElse(0.0);
    }

    private static double readCritDamageMultiplier(LivingEntity entity) {
        return SchoolMappingRegistry.getSpellPowerCritDamage()
                .map(attr -> {
                    AttributeInstance inst = entity.getAttribute(attr);
                    if (inst == null) {
                        return 1.5;
                    }
                    double value = inst.getValue();
                    // Spell Power stores critical_damage on a 100-based scale (e.g. 150.0 = 1.5x)
                    return attr.value().getDefaultValue() >= 50.0 ? (value / 100.0) : value;
                })
                .orElse(1.5);
    }

    private static double normalizePercentageAttribute(
            LivingEntity entity,
            Holder<Attribute> attr,
            double fallbackBaseChance
    ) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) {
            return fallbackBaseChance;
        }
        double value = inst.getValue();
        // Spell Power critical_chance has base 100.0 (meaning 0% bonus above 100, plus 5% innate or 105.0)
        if (attr.value().getDefaultValue() >= 50.0) {
            return Math.max(0.0, (value - 100.0) / 100.0);
        }
        return Math.max(0.0, value);
    }

    private static void spawnCritFeedback(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        serverLevel.sendParticles(
                ParticleTypes.CRIT,
                target.getX(),
                target.getY() + target.getBbHeight() * 0.5,
                target.getZ(),
                8,
                0.3,
                0.3,
                0.3,
                0.15
        );
        serverLevel.playSound(
                null,
                target.blockPosition(),
                SoundEvents.PLAYER_ATTACK_CRIT,
                SoundSource.PLAYERS,
                0.7F,
                1.15F
        );
    }
}
