package com.fantasyfools.ironsrpgbridge.bridge.attributes;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Non-recursive, dirty-checked attribute synchronization between Spell Power and Iron's Spells.
 * Every bridged modifier uses the {@code irons_rpg_bridge:} namespace and is excluded when
 * computing raw source attribute values so values never compound across sync ticks.
 */
public final class AttributeSyncHandler {

    public record ModifierEntry(ResourceLocation id, double amount, AttributeModifier.Operation operation) {
    }

    private static final ResourceLocation HASTE_TO_IRONS_CAST_TIME_ID =
            IronsRpgBridgeMod.id("haste_to_irons_cast_time");
    private static final ResourceLocation HASTE_TO_IRONS_CDR_ID =
            IronsRpgBridgeMod.id("haste_to_irons_cdr");
    private static final ResourceLocation IRONS_TO_SPELL_HASTE_ID =
            IronsRpgBridgeMod.id("irons_to_spell_haste");

    public static final Predicate<ResourceLocation> IS_BRIDGED_MODIFIER =
            id -> IronsRpgBridgeMod.MOD_ID.equals(id.getNamespace());

    private static final Map<UUID, Integer> LAST_RAW_HASH = new ConcurrentHashMap<>();

    private AttributeSyncHandler() {
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide()) {
            DiagLog.info("ATTR-SYNC", "Equipment changed on {} (slot={}), forcing sync",
                    player.getScoreboardName(), event.getSlot().getName());
            syncEntity(player, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            DiagLog.info("ATTR-SYNC", "Player login: {}, forcing sync", event.getEntity().getScoreboardName());
            syncEntity(event.getEntity(), true);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            DiagLog.info("ATTR-SYNC", "Player respawn: {}, forcing sync", event.getEntity().getScoreboardName());
            syncEntity(event.getEntity(), true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_RAW_HASH.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        int interval = BridgeConfig.SYNC_INTERVAL_TICKS.get();
        if (player.tickCount % interval != 0) {
            return;
        }
        syncEntity(player, false);
    }

    public static void syncEntity(LivingEntity entity, boolean force) {
        if (!BridgeConfig.ENABLE_ATTRIBUTE_BRIDGE.get()) {
            DiagLog.once("attr_bridge_disabled", "ATTR-SYNC", "Attribute bridge is disabled via config; clearing modifiers");
            clearAllBridgedModifiers(entity);
            return;
        }

        int rawHash = computeRawAttributeHash(entity);
        Integer previousHash = LAST_RAW_HASH.get(entity.getUUID());
        if (!force && Integer.valueOf(rawHash).equals(previousHash)) {
            if (DiagLog.isVerboseTickEnabled()) {
                DiagLog.info("ATTR-SYNC", "Tick skip (unchanged hash={}) for {}", rawHash, entity.getScoreboardName());
            }
            return;
        }
        LAST_RAW_HASH.put(entity.getUUID(), rawHash);
        DiagLog.info("ATTR-SYNC", "Syncing {} (force={}, hash {} -> {}, mappings={})",
                entity.getScoreboardName(), force, previousHash, rawHash, SchoolMappingRegistry.getMappings().size());

        syncSchoolPowerAttributes(entity);
        syncHasteAttributes(entity);
    }

    private static void syncSchoolPowerAttributes(LivingEntity entity) {
        double spToIronsRatio = BridgeConfig.SPELL_POWER_TO_IRONS_RATIO.get();
        double ironsToSpRatio = BridgeConfig.IRONS_TO_SPELL_POWER_RATIO.get();
        double generalWeight = BridgeConfig.GENERAL_SPELL_POWER_WEIGHT.get();
        double maxIronsBonus = BridgeConfig.MAX_BRIDGED_IRONS_BONUS.get();

        // Aggregate per target attribute so multiple mappings targeting the same attribute combine cleanly
        Map<Holder<Attribute>, Double> ironsBonuses = new LinkedHashMap<>();
        Map<Holder<Attribute>, Double> spellPowerBonuses = new LinkedHashMap<>();

        for (SchoolMappingRegistry.SchoolMapping mapping : SchoolMappingRegistry.getMappings()) {
            double rawSp = getRawAttributeValue(entity, mapping.spellPowerAttr(), IS_BRIDGED_MODIFIER);
            double rawIrons = getRawAttributeValue(entity, mapping.ironsAttr(), IS_BRIDGED_MODIFIER);
            double spBaseline = mapping.spellPowerAttr().value().getDefaultValue();

            double toIrons = computeSpellPowerToIronsBonus(rawSp, spBaseline, spToIronsRatio, mapping.weight(), Double.MAX_VALUE);
            double toSp = computeIronsToSpellPowerBonus(rawIrons, ironsToSpRatio, mapping.weight());

            if (Math.abs(rawSp - spBaseline) > 1.0e-5 || Math.abs(rawIrons - 1.0) > 1.0e-5) {
                DiagLog.info("ATTR-SYNC", "  school '{}': rawSp={} (base={}) -> toIrons={}, rawIrons={} -> toSp={} (weight={})",
                        mapping.key(), rawSp, spBaseline, toIrons, rawIrons, toSp, mapping.weight());
            }

            ironsBonuses.merge(mapping.ironsAttr(), toIrons, Double::sum);
            spellPowerBonuses.merge(mapping.spellPowerAttr(), toSp, Double::sum);
        }

        // Distribute generic irons_spellbooks:spell_power across core Spell Power schools
        if (generalWeight > 0.0) {
            SchoolMappingRegistry.getIronsGeneralSpellPower().ifPresent(generalAttr -> {
                double rawGeneral = getRawAttributeValue(entity, generalAttr, IS_BRIDGED_MODIFIER);
                double generalToSp = computeIronsToSpellPowerBonus(rawGeneral, ironsToSpRatio, generalWeight);
                if (generalToSp > 0.0) {
                    for (Holder<Attribute> spAttr : SchoolMappingRegistry.getCoreSpellPowerAttrs()) {
                        spellPowerBonuses.merge(spAttr, generalToSp, Double::sum);
                    }
                }
            });
        }

        // Apply Spell Power -> Iron's modifiers (clamped)
        for (Map.Entry<Holder<Attribute>, Double> entry : ironsBonuses.entrySet()) {
            Holder<Attribute> targetAttr = entry.getKey();
            double clampedBonus = Math.min(maxIronsBonus, Math.max(0.0, entry.getValue()));
            ResourceLocation modId = IronsRpgBridgeMod.id("from_spell_power/" + sanitizeAttrKey(targetAttr));
            applyTransientModifier(entity, targetAttr, modId, clampedBonus, AttributeModifier.Operation.ADD_VALUE);
        }

        // Apply Iron's -> Spell Power modifiers
        for (Map.Entry<Holder<Attribute>, Double> entry : spellPowerBonuses.entrySet()) {
            Holder<Attribute> targetAttr = entry.getKey();
            double bonus = Math.max(0.0, entry.getValue());
            ResourceLocation modId = IronsRpgBridgeMod.id("from_irons/" + sanitizeAttrKey(targetAttr));
            applyTransientModifier(entity, targetAttr, modId, bonus, AttributeModifier.Operation.ADD_VALUE);
        }
    }

    private static void syncHasteAttributes(LivingEntity entity) {
        var hasteOpt = SchoolMappingRegistry.getSpellPowerHaste();
        var castTimeOpt = SchoolMappingRegistry.getIronsCastTimeReduction();
        var cdrOpt = SchoolMappingRegistry.getIronsCooldownReduction();
        if (hasteOpt.isEmpty()) {
            return;
        }

        Holder<Attribute> hasteAttr = hasteOpt.get();
        double rawHasteAttr = getRawAttributeValue(entity, hasteAttr, IS_BRIDGED_MODIFIER);
        // Spell Power haste uses 100.0 as 1.0x baseline (e.g., 150.0 = 1.5x haste)
        boolean hundredBased = hasteAttr.value().getDefaultValue() >= 50.0;
        double maxHasteBonus = BridgeConfig.MAX_BRIDGED_HASTE_BONUS.get();

        // Haste -> Iron's cast_time_reduction & cooldown_reduction
        if (castTimeOpt.isPresent()) {
            double castBonus = computeHasteToIronsBonus(
                    rawHasteAttr, hundredBased, BridgeConfig.HASTE_TO_IRONS_CAST_TIME_RATIO.get(), maxHasteBonus);
            applyTransientModifier(entity, castTimeOpt.get(), HASTE_TO_IRONS_CAST_TIME_ID,
                    castBonus, AttributeModifier.Operation.ADD_VALUE);
        }
        if (cdrOpt.isPresent()) {
            double cdrBonus = computeHasteToIronsBonus(
                    rawHasteAttr, hundredBased, BridgeConfig.HASTE_TO_IRONS_CDR_RATIO.get(), maxHasteBonus);
            applyTransientModifier(entity, cdrOpt.get(), HASTE_TO_IRONS_CDR_ID,
                    cdrBonus, AttributeModifier.Operation.ADD_VALUE);
        }

        // Iron's cast_time_reduction & cooldown_reduction -> Spell Power haste
        double rawCastTimeRed = castTimeOpt
                .map(attr -> getRawAttributeValue(entity, attr, IS_BRIDGED_MODIFIER))
                .orElse(1.0);
        double rawCdr = cdrOpt
                .map(attr -> getRawAttributeValue(entity, attr, IS_BRIDGED_MODIFIER))
                .orElse(1.0);

        double hasteBonus = computeIronsToHasteBonus(rawCastTimeRed, rawCdr, hundredBased);
        applyTransientModifier(entity, hasteAttr, IRONS_TO_SPELL_HASTE_ID,
                hasteBonus, AttributeModifier.Operation.ADD_VALUE);
    }

    public static double computeSpellPowerToIronsBonus(double rawSp, double ratio, double weight, double maxCap) {
        return computeSpellPowerToIronsBonus(rawSp, 0.0, ratio, weight, maxCap);
    }

    public static double computeSpellPowerToIronsBonus(
            double rawSp,
            double spBaseline,
            double ratio,
            double weight,
            double maxCap
    ) {
        double raw = Math.max(0.0, rawSp - spBaseline) * ratio * weight;
        return Math.min(maxCap, Math.max(0.0, raw));
    }

    public static double computeIronsToSpellPowerBonus(double rawIrons, double ratio, double weight) {
        return Math.max(0.0, rawIrons - 1.0) * ratio * weight;
    }

    public static double computeHasteToIronsBonus(double rawHasteAttr, boolean hundredBased, double ratio, double maxCap) {
        double rawHasteMultiplier = hundredBased ? (rawHasteAttr / 100.0) : rawHasteAttr;
        double hasteAboveBase = Math.max(0.0, rawHasteMultiplier - 1.0);
        return Math.min(maxCap, hasteAboveBase * ratio);
    }

    public static double computeIronsToHasteBonus(double rawCastTimeRed, double rawCdr, boolean hundredBased) {
        double combinedIronsSpeed = (Math.max(0.0, rawCastTimeRed - 1.0) + Math.max(0.0, rawCdr - 1.0)) * 0.5;
        return hundredBased ? (combinedIronsSpeed * 100.0) : combinedIronsSpeed;
    }

    /**
     * Pure modifier evaluator skipping any modifier whose ID matches {@code ignorePredicate}.
     * Follows Minecraft's modifier order:
     * {@code (base + sum(ADD_VALUE)) * (1 + sum(ADD_MULTIPLIED_BASE)) * product(1 + ADD_MULTIPLIED_TOTAL)}.
     */
    public static double computeRawValue(
            double baseValue,
            Iterable<ModifierEntry> modifiers,
            Predicate<ResourceLocation> ignorePredicate
    ) {
        double addSum = 0.0;
        double multBaseSum = 0.0;
        double multTotalProduct = 1.0;

        for (ModifierEntry modifier : modifiers) {
            if (ignorePredicate.test(modifier.id())) {
                continue;
            }
            switch (modifier.operation()) {
                case ADD_VALUE -> addSum += modifier.amount();
                case ADD_MULTIPLIED_BASE -> multBaseSum += modifier.amount();
                case ADD_MULTIPLIED_TOTAL -> multTotalProduct *= (1.0 + modifier.amount());
            }
        }

        return (baseValue + addSum) * (1.0 + multBaseSum) * multTotalProduct;
    }

    /**
     * Computes the effective value of an entity's attribute while skipping any modifiers whose ID
     * matches {@code ignorePredicate}.
     */
    public static double getRawAttributeValue(
            LivingEntity entity,
            Holder<Attribute> attr,
            Predicate<ResourceLocation> ignorePredicate
    ) {
        AttributeInstance instance = entity.getAttribute(attr);
        if (instance == null) {
            return attr.value().getDefaultValue();
        }

        List<ModifierEntry> entries = new ArrayList<>();
        for (AttributeModifier modifier : instance.getModifiers()) {
            entries.add(new ModifierEntry(modifier.id(), modifier.amount(), modifier.operation()));
        }

        double value = computeRawValue(instance.getBaseValue(), entries, ignorePredicate);
        return attr.value().sanitizeValue(value);
    }

    private static void applyTransientModifier(
            LivingEntity entity,
            Holder<Attribute> attr,
            ResourceLocation modId,
            double amount,
            AttributeModifier.Operation operation
    ) {
        AttributeInstance instance = entity.getAttribute(attr);
        if (instance == null) {
            DiagLog.warn("ATTR-SYNC", "  MISSING AttributeInstance on {} for {} (modId={}, amount={})",
                    entity.getScoreboardName(), sanitizeAttrKey(attr), modId, amount);
            return;
        }
        AttributeModifier existing = instance.getModifier(modId);
        if (Math.abs(amount) < 1.0e-5) {
            if (existing != null) {
                instance.removeModifier(modId);
                DiagLog.info("ATTR-SYNC", "  REMOVED {} on {} (was {})", modId, sanitizeAttrKey(attr), existing.amount());
            }
            return;
        }
        if (existing != null && Math.abs(existing.amount() - amount) < 1.0e-5 && existing.operation() == operation) {
            return;
        }
        instance.addOrUpdateTransientModifier(new AttributeModifier(modId, amount, operation));
        DiagLog.info("ATTR-SYNC", "  APPLIED {} = {} ({}) on {} (newValue={})",
                modId, amount, operation, sanitizeAttrKey(attr), instance.getValue());
    }

    private static void clearAllBridgedModifiers(LivingEntity entity) {
        for (AttributeInstance instance : entity.getAttributes().getSyncableAttributes()) {
            instance.getModifiers().stream()
                    .map(AttributeModifier::id)
                    .filter(IS_BRIDGED_MODIFIER)
                    .toList()
                    .forEach(instance::removeModifier);
        }
        LAST_RAW_HASH.remove(entity.getUUID());
    }

    private static int computeRawAttributeHash(LivingEntity entity) {
        int hash = 1;
        for (SchoolMappingRegistry.SchoolMapping mapping : SchoolMappingRegistry.getMappings()) {
            hash = 31 * hash + quantize(getRawAttributeValue(entity, mapping.spellPowerAttr(), IS_BRIDGED_MODIFIER));
            hash = 31 * hash + quantize(getRawAttributeValue(entity, mapping.ironsAttr(), IS_BRIDGED_MODIFIER));
        }
        hash = 31 * hash + SchoolMappingRegistry.getIronsGeneralSpellPower()
                .map(a -> quantize(getRawAttributeValue(entity, a, IS_BRIDGED_MODIFIER))).orElse(0);
        hash = 31 * hash + SchoolMappingRegistry.getSpellPowerHaste()
                .map(a -> quantize(getRawAttributeValue(entity, a, IS_BRIDGED_MODIFIER))).orElse(0);
        hash = 31 * hash + SchoolMappingRegistry.getIronsCastTimeReduction()
                .map(a -> quantize(getRawAttributeValue(entity, a, IS_BRIDGED_MODIFIER))).orElse(0);
        hash = 31 * hash + SchoolMappingRegistry.getIronsCooldownReduction()
                .map(a -> quantize(getRawAttributeValue(entity, a, IS_BRIDGED_MODIFIER))).orElse(0);
        return hash;
    }

    private static int quantize(double value) {
        return (int) Math.round(value * 1000.0);
    }

    private static String sanitizeAttrKey(Holder<Attribute> attr) {
        return attr.unwrapKey()
                .map(key -> key.location().getNamespace() + "_" + key.location().getPath())
                .orElse("unknown");
    }
}
