# Iron's RPG Bridge (`irons_rpg_bridge`)

Minecraft **1.21.1 (NeoForge 21.1.266, Java 21)** compatibility bridge unifying **Iron's Spells 'n Spellbooks** and the **RPG Series (Spell Engine + Spell Power)** into a cohesive magic system for *Fantasy and Fools*.

## Architecture Overview

### Tier 1: Attributes, Haste, Crits & Resistances
- **`SchoolMappingRegistry`**: Soft-lookup mapping table (`BuiltInRegistries.ATTRIBUTE`) linking Spell Power schools (`fire`, `frost`, `lightning`, `healing`, `arcane`, `soul`) and optional addons (`more_spell_attributes`, `wind_spellbooks`, `cataclysm_spellbooks`) to Iron's Spells school attributes without hard-requiring optional mods.
- **`AttributeSyncHandler`**: Non-recursive, dirty-checked bidirectional attribute sync. Every bridged modifier is tagged under the `irons_rpg_bridge:` namespace and skipped when computing raw source values so stats never compound across ticks. Also bridges Spell Power Haste ↔ Iron's Cast Time Reduction & Cooldown Reduction with configurable caps.
- **`CritBridgeHandler`**: Applies `spell_power:critical_chance` and `spell_power:critical_damage` to Iron's `SpellDamageEvent` and `SpellHealEvent` with crit particle/sound feedback.
- **`ResistBridgeHandler`**: Applies Iron's `spell_resist` and school `*_magic_resist` to incoming Spell Engine / Spell Power magic damage on `LivingIncomingDamageEvent`, clamped to prevent immunity exploits.

### Tier 2: Mana-for-Runes, Cross-Triggers & Client UX
- **`ManaCostCalculator`**: Filters casts by `bridgedMagicSchools` (leaving Archer/Rogue/Warrior/Berserker physical skills untouched) and converts rune/cast/channel costs into Iron's Mana.
- **`SpellEngineManaBridge`**: Coordinates `MANA_FIRST_WAIVE_RUNES`, `MANA_ONLY`, `HYBRID_DISCOUNT`, and `DISABLED` modes with Iron's `MagicData` and client HUD mana sync, plus smooth per-tick channel drain.
- **`CrossTriggerBridge`**: Cooldown-guarded `SpellOnCastEvent` hook to trigger Spell Engine `SPELL_CAST` passive nodes from Iron's Spells casts.
- **`TooltipManaOverlay`**: Client-only `ItemTooltipEvent` overlay displaying aqua Mana cost guidance on Spell Engine items.
- **`SpellCostMixin` / `SpellTooltipMixin`**: `@Pseudo` Mixin scaffolds targeting Spell Engine's `SpellHelper` and `SpellTooltip` for wiring exact 1.10.9+1.21.1 method hooks.

### Companion OpenLoader Layer (`companion_openloader/`)
Starter pack templates for:
- `config/spell_engine/weapon_fallbacks.json` (Iron's staves as Spell Engine implements)
- `config/openloader/data/irons_rpg_bridge_compat/` (`spell_engine:evadable` damage type tag for Iron's magic)

## Setup & First Build

1. Verify the exact Maven coordinates / Modrinth version IDs in `gradle.properties`:
   - `irons_spells_version` & `irons_lib_version` (from `https://code.redspace.io/releases` / `iron.wiki/developers`)
   - `spell_power_version` (Modrinth `8ooWzSQP`)
   - `spell_engine_version` (Modrinth `XvoWJaA2`)
   - `more_spell_attributes_version` (Modrinth `z7YR5Db9`)
2. Generate the Gradle wrapper (if not yet present) and build:
   ```bash
   gradle wrapper --gradle-version 8.11.1
   ./gradlew compileJava build
   ```
3. Wire the three marked `TODO` integration points against the resolved Spell Engine 1.10.9+1.21.1 jar:
   - `SpellEngineManaBridge.registerHooks()` (`SpellEvents` callbacks)
   - `SpellCostMixin` & `SpellTooltipMixin` (`SpellHelper` / `SpellTooltip` injectors)
   - `CrossTriggerBridge.dispatchSpellEngineCastTrigger(...)` (Spell Engine passive trigger helper)

## In-Pack Verification Checklist

Test the built `.jar` directly inside Fantasy and Fools (NeoForge 21.1.266 + Sinytra Connector):
1. **Loop Check**: Equip a Spell Power ring + Iron's armor, wait 5 seconds, run `/attribute @s irons_spellbooks:fire_spell_power get` and `/attribute @s spell_power:fire get` — verify values stabilize.
2. **Crit & Resist Check**: Cast Iron's Firebolt at a target dummy with high `spell_power:critical_chance` — verify crit multipliers apply.
3. **Mana-for-Runes Check**: Remove all runes, cast a Wizard Fireball — verify Iron's Mana deducts, HUD updates, and spell fires; retest at 0 Mana to verify fallback/cancel behavior.
4. **Channeled Spell Check**: Hold a channeled Spell Engine beam — verify smooth per-tick Mana drain and clean stop at 0 Mana.
5. **Physical Class Check**: Fire an Archer / Rogue / Berserker Spell Engine skill — verify 0 Iron's Mana consumed.
