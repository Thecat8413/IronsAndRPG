package com.fantasyfools.ironsrpgbridge.bridge.combat;

import com.fantasyfools.ironsrpgbridge.bridge.attributes.SchoolMappingRegistry;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Locale;

/**
 * Applies Iron's Spells magic resistance (general {@code spell_resist} and matching school
 * {@code *_magic_resist}) to incoming Spell Engine / Spell Power magic damage.
 */
public final class ResistBridgeHandler {

    private static final TagKey<DamageType> SPELL_ENGINE_MAGIC_TAG = TagKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath("spell_engine", "magic")
    );

    private ResistBridgeHandler() {
    }

    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!BridgeConfig.ENABLE_MAGIC_RESIST_PARITY.get()) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || event.getAmount() <= 0.0F) {
            return;
        }

        DamageSource source = event.getSource();
        if (!isSpellEngineMagicDamage(source)) {
            return;
        }

        double generalResist = readAttributeOrDefault(target, SchoolMappingRegistry.getIronsSpellResist().orElse(null), 1.0);
        double schoolResist = resolveSchoolResist(target, source);

        // Iron's resistance baseline is 1.0 (0% reduction). Values above 1.0 reduce damage; below 1.0 increase it.
        double combinedResistAboveBase = (generalResist - 1.0) + (schoolResist - 1.0);
        if (Math.abs(combinedResistAboveBase) < 1.0e-4) {
            return;
        }

        double maxReduction = BridgeConfig.MAX_MAGIC_RESIST_REDUCTION.get();
        double reduction = Math.min(maxReduction, combinedResistAboveBase);
        double damageMultiplier = Math.max(1.0 - maxReduction, 1.0 - reduction);

        event.setAmount((float) (event.getAmount() * damageMultiplier));
    }

    private static boolean isSpellEngineMagicDamage(DamageSource source) {
        if (source.is(SPELL_ENGINE_MAGIC_TAG)) {
            return true;
        }
        return source.typeHolder().unwrapKey()
                .map(key -> {
                    String ns = key.location().getNamespace();
                    return "spell_power".equals(ns) || "spell_engine".equals(ns) || "more_spell_attributes".equals(ns);
                })
                .orElse(false);
    }

    private static double resolveSchoolResist(LivingEntity target, DamageSource source) {
        String path = source.typeHolder().unwrapKey()
                .map(key -> key.location().getPath().toLowerCase(Locale.ROOT))
                .orElse("");

        for (String school : new String[]{"fire", "frost", "ice", "lightning", "healing", "holy", "arcane", "soul", "blood", "nature"}) {
            if (path.contains(school)) {
                return SchoolMappingRegistry.getSchoolResistAttr(school)
                        .map(attr -> readAttributeOrDefault(target, attr, 1.0))
                        .orElse(1.0);
            }
        }
        return 1.0;
    }

    private static double readAttributeOrDefault(
            LivingEntity entity,
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
            double fallback
    ) {
        if (attr == null) {
            return fallback;
        }
        AttributeInstance inst = entity.getAttribute(attr);
        return inst != null ? inst.getValue() : fallback;
    }
}
