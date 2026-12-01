package com.fantasyfools.ironsrpgbridge.bridge.combat;

import com.fantasyfools.ironsrpgbridge.bridge.attributes.SchoolMappingRegistry;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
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
        double roll = caster.getRandom().nextDouble();
        if (critChance <= 0.0 || roll >= critChance) {
            DiagLog.info("CRIT", "SpellDamage no-crit caster={} dmg={} critChance={} roll={}",
                    caster.getScoreboardName(), event.getAmount(), critChance, roll);
            return;
        }

        double critMultiplier = readCritDamageMultiplier(caster);
        if (critMultiplier <= 1.0) {
            DiagLog.info("CRIT", "SpellDamage crit skipped (mult<=1) caster={} critChance={} mult={}",
                    caster.getScoreboardName(), critChance, critMultiplier);
            return;
        }

        float before = event.getAmount();
        float after = calculateCritDamage(before, critMultiplier);
        event.setAmount(after);
        DiagLog.info("CRIT", "SpellDamage CRIT! caster={} target={} dmg {} -> {} (chance={}, mult={})",
                caster.getScoreboardName(), event.getEntity().getScoreboardName(), before, after, critChance, critMultiplier);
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
        double roll = caster.getRandom().nextDouble();
        if (critChance <= 0.0 || roll >= critChance) {
            DiagLog.info("CRIT", "SpellHeal no-crit caster={} heal={} critChance={} roll={}",
                    caster.getScoreboardName(), event.getHealAmount(), critChance, roll);
            return;
        }

        double critMultiplier = readCritDamageMultiplier(caster);
        if (critMultiplier <= 1.0) {
            return;
        }

        LivingEntity target = event.getTargetEntity() != null ? event.getTargetEntity() : caster;
        float bonusHeal = calculateBonusCritHeal(event.getHealAmount(), critMultiplier);
        if (bonusHeal > 0.0F) {
            target.heal(bonusHeal);
        }
        DiagLog.info("CRIT", "SpellHeal CRIT! caster={} target={} baseHeal={} bonusHeal={} (chance={}, mult={})",
                caster.getScoreboardName(), target.getScoreboardName(), event.getHealAmount(), bonusHeal, critChance, critMultiplier);
        spawnCritFeedback(target);
    }

    public static float calculateCritDamage(float baseDamage, double critMultiplier) {
        if (baseDamage <= 0.0F || critMultiplier <= 1.0) {
            return baseDamage;
        }
        return (float) (baseDamage * critMultiplier);
    }

    public static float calculateBonusCritHeal(float baseHeal, double critMultiplier) {
        if (baseHeal <= 0.0F || critMultiplier <= 1.0) {
            return 0.0F;
        }
        return (float) (baseHeal * (critMultiplier - 1.0));
    }

    private static double readCritChance(LivingEntity entity) {
        return SchoolMappingRegistry.getSpellPowerCritChance()
                .map(attr -> {
                    AttributeInstance inst = entity.getAttribute(attr);
                    if (inst == null) {
                        return 0.05;
                    }
                    return normalizeCritChance(inst.getValue(), attr.value().getDefaultValue());
                })
                .orElse(0.0);
    }

    private static double readCritDamageMultiplier(LivingEntity entity) {
        return SchoolMappingRegistry.getSpellPowerCritDamage()
                .map(attr -> {
                    AttributeInstance inst = entity.getAttribute(attr);
                    if (inst == null) {
                        return 1.5;
                    }
                    return normalizeCritDamageMultiplier(inst.getValue(), attr.value().getDefaultValue());
                })
                .orElse(1.5);
    }

    public static double normalizeCritChance(double attrValue, double defaultBaseValue) {
        // Spell Power critical_chance uses 100.0 baseline (e.g. 115.0 = 15% crit chance)
        if (defaultBaseValue >= 50.0) {
            return Math.max(0.0, (attrValue - 100.0) / 100.0);
        }
        return Math.max(0.0, attrValue);
    }

    public static double normalizeCritDamageMultiplier(double attrValue, double defaultBaseValue) {
        // Spell Power critical_damage uses 100-based percentage (e.g. 150.0 = 1.5x multiplier)
        if (defaultBaseValue >= 50.0) {
            return Math.max(1.0, attrValue / 100.0);
        }
        return Math.max(1.0, attrValue);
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
