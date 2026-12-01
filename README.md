# Iron's RPG Bridge (`irons_rpg_bridge`)

A small compatibility bridge between **Iron's Spells 'n Spellbooks** and the **RPG Series (Spell Engine + Spell Power)** for Minecraft **1.21.1 (NeoForge)**.

> **Heads up:** I made this for myself and my friends. It is provided **as-is**—I'm not actively maintaining it for general use, taking feature requests, or providing support.
>
> This project is **MIT licensed**. If you want changes, fixes, or support for another setup, feel free to **fork it and make your own**.

## What It Does
- **Attribute Sync:** Syncs school spell power and haste/cast-speed stats between Iron's Spells and Spell Power without infinite stat-looping.
- **Crits & Resistances:** Applies Spell Power crit chance/damage to Iron's spells, and Iron's spell/school resistances to Spell Engine magic damage.
- **Mana for Runes:** Converts Spell Engine magic spell rune/cast/channel costs to use Iron's Mana (configurable modes), while leaving physical classes (Archer, Rogue, Warrior, Berserker) alone.
- **Cross-Triggers & Tooltips:** Bridges Iron's spell casts to Spell Engine cast triggers and adds Mana cost info to Spell Engine tooltips.
- **Companion Data/Config (`companion_openloader/`):** Starter configs for Spell Engine weapon fallbacks and damage type tags.

## Requirements
- **Minecraft:** 1.21.1
- **NeoForge:** 21.1.266+ (Java 21)
- **Required Mods:**
  - Iron's Spells 'n Spellbooks
  - Spell Engine
  - Spell Power
- **Optional:** More Spell Attributes

## Forking & Building
```bash
./gradlew build
```
The compiled `.jar` will be in `build/libs/`.

## License
[MIT](https://opensource.org/licenses/MIT) — do whatever you want with it.
