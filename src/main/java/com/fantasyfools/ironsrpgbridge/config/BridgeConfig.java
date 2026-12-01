package com.fantasyfools.ironsrpgbridge.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class BridgeConfig {
    public static final ModConfigSpec SPEC;

    // [attributes]
    public static final ModConfigSpec.BooleanValue ENABLE_ATTRIBUTE_BRIDGE;
    public static final ModConfigSpec.IntValue SYNC_INTERVAL_TICKS;
    public static final ModConfigSpec.DoubleValue SPELL_POWER_TO_IRONS_RATIO;
    public static final ModConfigSpec.DoubleValue IRONS_TO_SPELL_POWER_RATIO;
    public static final ModConfigSpec.DoubleValue GENERAL_SPELL_POWER_WEIGHT;
    public static final ModConfigSpec.DoubleValue HASTE_TO_IRONS_CDR_RATIO;
    public static final ModConfigSpec.DoubleValue HASTE_TO_IRONS_CAST_TIME_RATIO;
    public static final ModConfigSpec.DoubleValue MAX_BRIDGED_IRONS_BONUS;
    public static final ModConfigSpec.DoubleValue MAX_BRIDGED_HASTE_BONUS;
    public static final ModConfigSpec.ConfigValue<String> SOUND_ATTRIBUTE_IRONS_TARGET;

    // [combat]
    public static final ModConfigSpec.BooleanValue ENABLE_IRONS_SPELL_CRITS;
    public static final ModConfigSpec.BooleanValue ENABLE_IRONS_HEAL_CRITS;
    public static final ModConfigSpec.BooleanValue ENABLE_MAGIC_RESIST_PARITY;
    public static final ModConfigSpec.DoubleValue MAX_MAGIC_RESIST_REDUCTION;

    // [mana]
    public static final ModConfigSpec.EnumValue<ResourceMode> RESOURCE_MODE;
    public static final ModConfigSpec.DoubleValue BASE_MANA_PER_SPELL;
    public static final ModConfigSpec.DoubleValue MANA_PER_RUNE;
    public static final ModConfigSpec.DoubleValue MANA_PER_CAST_SECOND;
    public static final ModConfigSpec.DoubleValue MANA_PER_CHANNEL_TICK;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BRIDGED_MAGIC_SCHOOLS;

    // [triggers]
    public static final ModConfigSpec.BooleanValue ALLOW_IRONS_CASTS_TO_PROC_SPELL_ENGINE_PASSIVES;
    public static final ModConfigSpec.IntValue CROSS_TRIGGER_COOLDOWN_TICKS;

    // [diagnostics]
    public static final ModConfigSpec.BooleanValue ENABLE_DIAGNOSTIC_LOGGING;
    public static final ModConfigSpec.BooleanValue LOG_VERBOSE_TICKS;

    public enum ResourceMode {
        MANA_FIRST_WAIVE_RUNES,
        MANA_ONLY,
        HYBRID_DISCOUNT,
        DISABLED
    }

    private static final List<String> DEFAULT_BRIDGED_SCHOOLS = List.of(
            "spell_power:fire",
            "spell_power:frost",
            "spell_power:arcane",
            "spell_power:healing",
            "spell_power:lightning",
            "spell_power:soul",
            "spell_power:air",
            "spell_power:earth",
            "spell_power:generic",
            "spell_power:nature",
            "spell_power:water",
            "spell_power:blood_element",
            "spell_power:corruption_element",
            "spell_power:nature_element",
            "spell_power:sound_element",
            "spell_power:water_element",
            "spell_power:wind_element"
    );

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("attributes");
        ENABLE_ATTRIBUTE_BRIDGE = builder
                .comment("Master toggle for Tier 1 bidirectional attribute and haste synchronization.")
                .define("enableAttributeBridge", true);
        SYNC_INTERVAL_TICKS = builder
                .comment("How often (in ticks) to run dirty-checked attribute sync during player ticks.")
                .defineInRange("syncIntervalTicks", 10, 1, 200);
        SPELL_POWER_TO_IRONS_RATIO = builder
                .comment("Multiplier converting raw Spell Power into Iron's Spells school multiplier bonus (0.04 => +10 SP = +40%).")
                .defineInRange("spellPowerToIronsRatio", 0.04, 0.0, 2.0);
        IRONS_TO_SPELL_POWER_RATIO = builder
                .comment("Multiplier converting Iron's Spells bonus above 1.0 into flat Spell Power (15.0 => +0.40 Iron's = +6.0 SP).")
                .defineInRange("ironsToSpellPowerRatio", 15.0, 0.0, 200.0);
        GENERAL_SPELL_POWER_WEIGHT = builder
                .comment("Weight used to distribute generic irons_spellbooks:spell_power across core Spell Power schools.")
                .defineInRange("generalSpellPowerWeight", 0.5, 0.0, 2.0);
        HASTE_TO_IRONS_CDR_RATIO = builder
                .comment("Ratio converting Spell Power Haste above 1.0 into Iron's cooldown_reduction.")
                .defineInRange("hasteToIronsCdrRatio", 0.5, 0.0, 2.0);
        HASTE_TO_IRONS_CAST_TIME_RATIO = builder
                .comment("Ratio converting Spell Power Haste above 1.0 into Iron's cast_time_reduction.")
                .defineInRange("hasteToIronsCastTimeRatio", 0.5, 0.0, 2.0);
        MAX_BRIDGED_IRONS_BONUS = builder
                .comment("Maximum bridged bonus applied to any single Iron's Spells school attribute.")
                .defineInRange("maxBridgedIronsBonus", 2.0, 0.0, 20.0);
        MAX_BRIDGED_HASTE_BONUS = builder
                .comment("Maximum bridged bonus applied to Iron's cast_time_reduction and cooldown_reduction from Spell Haste.")
                .defineInRange("maxBridgedHasteBonus", 0.50, 0.0, 0.95);
        SOUND_ATTRIBUTE_IRONS_TARGET = builder
                .comment("Optional Iron's attribute mapped to more_spell_attributes:sound (empty string disables).")
                .define("soundAttributeIronsTarget", "irons_spellbooks:evocation_spell_power");
        builder.pop();

        builder.push("combat");
        ENABLE_IRONS_SPELL_CRITS = builder
                .comment("Allow Spell Power critical_chance and critical_damage to roll crits on Iron's SpellDamageEvent.")
                .define("enableIronsSpellCrits", true);
        ENABLE_IRONS_HEAL_CRITS = builder
                .comment("Allow Spell Power critical_chance and critical_damage to roll crits on Iron's SpellHealEvent.")
                .define("enableIronsHealCrits", true);
        ENABLE_MAGIC_RESIST_PARITY = builder
                .comment("Apply Iron's spell_resist and school magic resist to incoming Spell Engine magic damage.")
                .define("enableMagicResistParity", true);
        MAX_MAGIC_RESIST_REDUCTION = builder
                .comment("Clamp on fractional damage reduction from Iron's magic resistance parity (prevents 100% immunity exploits).")
                .defineInRange("maxMagicResistReduction", 0.85, 0.0, 1.0);
        builder.pop();

        builder.push("mana");
        RESOURCE_MODE = builder
                .comment("How Iron's Mana interacts with Spell Engine magic spell casts: MANA_FIRST_WAIVE_RUNES, MANA_ONLY, HYBRID_DISCOUNT, DISABLED.")
                .defineEnum("resourceMode", ResourceMode.MANA_FIRST_WAIVE_RUNES);
        BASE_MANA_PER_SPELL = builder
                .comment("Flat base Iron's Mana cost added to every bridged Spell Engine magic spell.")
                .defineInRange("baseManaPerSpell", 15.0, 0.0, 1000.0);
        MANA_PER_RUNE = builder
                .comment("Additional Iron's Mana cost per rune item normally required by the Spell Engine spell.")
                .defineInRange("manaPerRune", 20.0, 0.0, 1000.0);
        MANA_PER_CAST_SECOND = builder
                .comment("Additional Iron's Mana cost per second of Spell Engine cast duration.")
                .defineInRange("manaPerCastSecond", 10.0, 0.0, 1000.0);
        MANA_PER_CHANNEL_TICK = builder
                .comment("Iron's Mana drained per tick while holding a channeled Spell Engine spell.")
                .defineInRange("manaPerChannelTick", 1.5, 0.0, 100.0);
        BRIDGED_MAGIC_SCHOOLS = builder
                .comment("Allowlist of Spell Engine school IDs that consume Iron's Mana. Physical schools are excluded.")
                .defineListAllowEmpty(
                        "bridgedMagicSchools",
                        DEFAULT_BRIDGED_SCHOOLS,
                        () -> "",
                        obj -> obj instanceof String s && !s.isBlank()
                );
        builder.pop();

        builder.push("triggers");
        ALLOW_IRONS_CASTS_TO_PROC_SPELL_ENGINE_PASSIVES = builder
                .comment("Allow casting an Iron's Spells spell to evaluate Spell Engine SPELL_CAST passive triggers.")
                .define("allowIronsCastsToProcSpellEnginePassives", true);
        CROSS_TRIGGER_COOLDOWN_TICKS = builder
                .comment("Minimum tick cooldown per player between cross-triggered Spell Engine passive evaluations.")
                .defineInRange("crossTriggerCooldownTicks", 5, 0, 200);
        builder.pop();

        builder.push("diagnostics");
        ENABLE_DIAGNOSTIC_LOGGING = builder
                .comment("Emit detailed [IRB-DIAG] diagnostic logs at INFO level into latest.log for troubleshooting.")
                .define("enableDiagnosticLogging", false);
        LOG_VERBOSE_TICKS = builder
                .comment("Also log no-op player tick checks and every client tooltip/ammo poll (very noisy).")
                .define("logVerboseTicks", false);
        builder.pop();

        SPEC = builder.build();
    }

    private BridgeConfig() {
    }
}
