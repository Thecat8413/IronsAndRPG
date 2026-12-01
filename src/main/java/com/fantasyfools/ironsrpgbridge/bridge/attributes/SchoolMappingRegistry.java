package com.fantasyfools.ironsrpgbridge.bridge.attributes;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Soft-lookup registry mapping Spell Power school attributes to Iron's Spells school attributes.
 * Missing optional addons (e.g. more_spell_attributes, wind_spellbooks, cataclysm_spellbooks)
 * are gracefully skipped without crashing.
 */
public final class SchoolMappingRegistry {

    public record SchoolMapping(
            String key,
            Holder<Attribute> spellPowerAttr,
            Holder<Attribute> ironsAttr,
            double weight
    ) {
    }

    private static final List<SchoolMapping> MAPPINGS = new ArrayList<>();
    private static final List<Holder<Attribute>> CORE_SPELL_POWER_ATTRS = new ArrayList<>();
    private static final Map<String, Holder<Attribute>> SCHOOL_RESIST_ATTRS = new LinkedHashMap<>();

    private static Holder<Attribute> ironsGeneralSpellPower;
    private static Holder<Attribute> ironsCastTimeReduction;
    private static Holder<Attribute> ironsCooldownReduction;
    private static Holder<Attribute> ironsSpellResist;

    private static Holder<Attribute> spellPowerHaste;
    private static Holder<Attribute> spellPowerCritChance;
    private static Holder<Attribute> spellPowerCritDamage;

    private SchoolMappingRegistry() {
    }

    public static void initialize() {
        MAPPINGS.clear();
        CORE_SPELL_POWER_ATTRS.clear();
        SCHOOL_RESIST_ATTRS.clear();

        // Utility attributes
        ironsGeneralSpellPower = lookupAndLog("utility", "irons_spellbooks:spell_power").orElse(null);
        ironsCastTimeReduction = lookupAndLog("utility", "irons_spellbooks:cast_time_reduction").orElse(null);
        ironsCooldownReduction = lookupAndLog("utility", "irons_spellbooks:cooldown_reduction").orElse(null);
        ironsSpellResist = lookupAndLog("utility", "irons_spellbooks:spell_resist").orElse(null);

        spellPowerHaste = lookupAndLog("utility", "spell_power:haste").orElse(null);
        spellPowerCritChance = lookupAndLog("utility", "spell_power:critical_chance").orElse(null);
        spellPowerCritDamage = lookupAndLog("utility", "spell_power:critical_damage").orElse(null);

        // Core Spell Power schools (receive distributed general irons_spellbooks:spell_power)
        registerCoreSpellPower("spell_power:fire");
        registerCoreSpellPower("spell_power:frost");
        registerCoreSpellPower("spell_power:lightning");
        registerCoreSpellPower("spell_power:healing");
        registerCoreSpellPower("spell_power:arcane");
        registerCoreSpellPower("spell_power:soul");

        // Core bidirectional mappings
        registerMapping("fire", "spell_power:fire", "irons_spellbooks:fire_spell_power", 1.0);
        registerMapping("frost", "spell_power:frost", "irons_spellbooks:ice_spell_power", 1.0);
        registerMapping("lightning", "spell_power:lightning", "irons_spellbooks:lightning_spell_power", 1.0);
        registerMapping("healing", "spell_power:healing", "irons_spellbooks:holy_spell_power", 1.0);

        // Split mappings (0.5x each)
        registerMapping("arcane_ender", "spell_power:arcane", "irons_spellbooks:ender_spell_power", 0.5);
        registerMapping("arcane_evocation", "spell_power:arcane", "irons_spellbooks:evocation_spell_power", 0.5);
        registerMapping("soul_eldritch", "spell_power:soul", "irons_spellbooks:eldritch_spell_power", 0.5);
        registerMapping("soul_blood", "spell_power:soul", "irons_spellbooks:blood_spell_power", 0.5);

        // Optional / soft-supported addon mappings (More Spell Attributes + Elemental Wizards / Druids)
        registerMapping("blood", "spell_power:blood_element", "irons_spellbooks:blood_spell_power", 1.0);
        registerMapping("nature", "spell_power:nature_element", "irons_spellbooks:nature_spell_power", 1.0);
        registerMapping("nature_rpg", "spell_power:nature", "irons_spellbooks:nature_spell_power", 1.0);
        registerMapping("earth", "spell_power:earth", "irons_spellbooks:nature_spell_power", 0.75);
        registerMapping("wind", "spell_power:wind_element", "wind_spellbooks:wind_spell_power", 1.0);
        registerMapping("air", "spell_power:air", "wind_spellbooks:wind_spell_power", 1.0);
        registerMapping("water_element", "spell_power:water_element", "cataclysm_spellbooks:abyssal_spell_power", 0.75);
        registerMapping("water", "spell_power:water", "cataclysm_spellbooks:abyssal_spell_power", 0.75);

        String soundTarget = BridgeConfig.SOUND_ATTRIBUTE_IRONS_TARGET.get();
        if (soundTarget != null && !soundTarget.isBlank()) {
            registerMapping("sound", "spell_power:sound_element", soundTarget.trim(), 0.75);
        }

        // School-specific magic resistances for Tier 1 resist parity
        registerResist("fire", "irons_spellbooks:fire_magic_resist");
        registerResist("frost", "irons_spellbooks:ice_magic_resist");
        registerResist("ice", "irons_spellbooks:ice_magic_resist");
        registerResist("lightning", "irons_spellbooks:lightning_magic_resist");
        registerResist("healing", "irons_spellbooks:holy_magic_resist");
        registerResist("holy", "irons_spellbooks:holy_magic_resist");
        registerResist("arcane", "irons_spellbooks:ender_magic_resist");
        registerResist("soul", "irons_spellbooks:eldritch_magic_resist");
        registerResist("blood", "irons_spellbooks:blood_magic_resist");
        registerResist("nature", "irons_spellbooks:nature_magic_resist");
        registerResist("earth", "irons_spellbooks:nature_magic_resist");
        registerResist("air", "wind_spellbooks:wind_magic_resist");
        registerResist("wind", "wind_spellbooks:wind_magic_resist");
        registerResist("water", "cataclysm_spellbooks:abyssal_magic_resist");

        // Dump all relevant magic attributes in registry so missing/renamed IDs are immediately obvious
        dumpMagicRegistryAttributes();
    }

    private static Optional<Holder<Attribute>> lookupAndLog(String kind, String attrId) {
        Optional<Holder<Attribute>> found = lookup(attrId);
        if (found.isPresent()) {
            DiagLog.info("REGISTRY", "{} attr FOUND: {} (default={})", kind, attrId, found.get().value().getDefaultValue());
        } else {
            DiagLog.warn("REGISTRY", "{} attr MISSING: {}", kind, attrId);
        }
        return found;
    }

    private static void dumpMagicRegistryAttributes() {
        Set<String> namespaces = Set.of(
                "spell_power",
                "spell_engine",
                "irons_spellbooks",
                "more_spell_attributes",
                "wind_spellbooks",
                "cataclysm_spellbooks"
        );
        List<String> discovered = BuiltInRegistries.ATTRIBUTE.keySet().stream()
                .filter(id -> namespaces.contains(id.getNamespace()))
                .map(ResourceLocation::toString)
                .sorted()
                .toList();
        DiagLog.info("REGISTRY", "Discovered {} magic attributes in BuiltInRegistries.ATTRIBUTE: {}",
                discovered.size(), discovered);
    }

    private static void registerCoreSpellPower(String attrId) {
        Optional<Holder<Attribute>> found = lookup(attrId);
        if (found.isPresent()) {
            CORE_SPELL_POWER_ATTRS.add(found.get());
        } else {
            DiagLog.warn("REGISTRY", "Core Spell Power attr MISSING: {}", attrId);
        }
    }

    private static void registerMapping(String key, String spellPowerId, String ironsId, double weight) {
        Optional<Holder<Attribute>> sp = lookup(spellPowerId);
        Optional<Holder<Attribute>> irons = lookup(ironsId);
        if (sp.isPresent() && irons.isPresent()) {
            MAPPINGS.add(new SchoolMapping(key, sp.get(), irons.get(), weight));
            DiagLog.info("REGISTRY", "Mapping REGISTERED '{}': {} (default={}) <-> {} (default={}), weight={}",
                    key, spellPowerId, sp.get().value().getDefaultValue(),
                    ironsId, irons.get().value().getDefaultValue(), weight);
        } else {
            DiagLog.warn("REGISTRY", "Mapping SKIPPED '{}': {} (present={}) <-> {} (present={})",
                    key, spellPowerId, sp.isPresent(), ironsId, irons.isPresent());
        }
    }

    private static void registerResist(String schoolKey, String resistAttrId) {
        Optional<Holder<Attribute>> found = lookup(resistAttrId);
        if (found.isPresent()) {
            SCHOOL_RESIST_ATTRS.put(schoolKey, found.get());
        } else {
            DiagLog.warn("REGISTRY", "School resist attr MISSING for '{}': {}", schoolKey, resistAttrId);
        }
    }

    public static Optional<Holder<Attribute>> lookup(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return Optional.empty();
        }
        return BuiltInRegistries.ATTRIBUTE.getHolder(rl).map(h -> h);
    }

    public static List<SchoolMapping> getMappings() {
        return Collections.unmodifiableList(MAPPINGS);
    }

    public static List<Holder<Attribute>> getCoreSpellPowerAttrs() {
        return Collections.unmodifiableList(CORE_SPELL_POWER_ATTRS);
    }

    public static Optional<Holder<Attribute>> getSchoolResistAttr(String schoolKey) {
        return Optional.ofNullable(SCHOOL_RESIST_ATTRS.get(schoolKey));
    }

    public static int getSchoolResistCount() {
        return SCHOOL_RESIST_ATTRS.size();
    }

    public static Optional<Holder<Attribute>> getIronsGeneralSpellPower() {
        return Optional.ofNullable(ironsGeneralSpellPower);
    }

    public static Optional<Holder<Attribute>> getIronsCastTimeReduction() {
        return Optional.ofNullable(ironsCastTimeReduction);
    }

    public static Optional<Holder<Attribute>> getIronsCooldownReduction() {
        return Optional.ofNullable(ironsCooldownReduction);
    }

    public static Optional<Holder<Attribute>> getIronsSpellResist() {
        return Optional.ofNullable(ironsSpellResist);
    }

    public static Optional<Holder<Attribute>> getSpellPowerHaste() {
        return Optional.ofNullable(spellPowerHaste);
    }

    public static Optional<Holder<Attribute>> getSpellPowerCritChance() {
        return Optional.ofNullable(spellPowerCritChance);
    }

    public static Optional<Holder<Attribute>> getSpellPowerCritDamage() {
        return Optional.ofNullable(spellPowerCritDamage);
    }
}
