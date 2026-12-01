package com.fantasyfools.ironsrpgbridge.gametest;

import com.fantasyfools.ironsrpgbridge.IronsRpgBridgeMod;
import com.fantasyfools.ironsrpgbridge.bridge.attributes.AttributeSyncHandler;
import com.fantasyfools.ironsrpgbridge.bridge.attributes.SchoolMappingRegistry;
import com.fantasyfools.ironsrpgbridge.bridge.mana.ManaCostCalculator;
import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge;
import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge.ManaPaymentResult;
import com.fantasyfools.ironsrpgbridge.bridge.triggers.CrossTriggerBridge;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig.ResourceMode;
import com.mojang.authlib.GameProfile;
import io.redspace.ironsspellbooks.api.events.SpellDamageEvent;
import io.redspace.ironsspellbooks.api.events.SpellHealEvent;
import io.redspace.ironsspellbooks.api.events.SpellOnCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.spell_engine.api.spell.ExternalSpellSchools;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.internals.cost.Ammo;
import net.spell_power.api.SpellSchool;
import net.spell_power.api.SpellSchools;

import java.util.List;
import java.util.UUID;

@GameTestHolder("irons_rpg_bridge_tests")
@PrefixGameTestTemplate(false)
public final class BridgeGameTests {

    private static final double EPS = 1.0e-4;
    private static final ResourceLocation TEST_SP_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_sp");
    private static final ResourceLocation TEST_IRONS_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_irons");
    private static final ResourceLocation TEST_HASTE_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_haste");
    private static final ResourceLocation TEST_CAST_RED_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_cast_red");
    private static final ResourceLocation TEST_CRIT_CHANCE_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_crit_chance");
    private static final ResourceLocation TEST_CRIT_DMG_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_crit_dmg");
    private static final ResourceLocation TEST_RESIST_GEN_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_resist_gen");
    private static final ResourceLocation TEST_RESIST_SCHOOL_MOD = ResourceLocation.fromNamespaceAndPath("irons_rpg_bridge_tests", "test_resist_school");

    private BridgeGameTests() {
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void configAndRegistryLoaded(GameTestHelper helper) {
        helper.assertTrue(BridgeConfig.SPEC.isLoaded(), "BridgeConfig.SPEC must be loaded");
        helper.assertTrue(SchoolMappingRegistry.getIronsGeneralSpellPower().isPresent(), "Missing irons_spellbooks:spell_power");
        helper.assertTrue(SchoolMappingRegistry.getIronsCastTimeReduction().isPresent(), "Missing irons_spellbooks:cast_time_reduction");
        helper.assertTrue(SchoolMappingRegistry.getIronsCooldownReduction().isPresent(), "Missing irons_spellbooks:cooldown_reduction");
        helper.assertTrue(SchoolMappingRegistry.getIronsSpellResist().isPresent(), "Missing irons_spellbooks:spell_resist");
        helper.assertTrue(SchoolMappingRegistry.getSpellPowerHaste().isPresent(), "Missing spell_power:haste");
        helper.assertTrue(SchoolMappingRegistry.getSpellPowerCritChance().isPresent(), "Missing spell_power:critical_chance");
        helper.assertTrue(SchoolMappingRegistry.getSpellPowerCritDamage().isPresent(), "Missing spell_power:critical_damage");

        helper.assertTrue(SchoolMappingRegistry.getCoreSpellPowerAttrs().size() == 6,
                "Expected 6 core Spell Power attrs, got " + SchoolMappingRegistry.getCoreSpellPowerAttrs().size());
        helper.assertTrue(SchoolMappingRegistry.getSchoolResistCount() >= 10,
                "Expected >= 10 resist attrs, got " + SchoolMappingRegistry.getSchoolResistCount());

        List<String> keys = SchoolMappingRegistry.getMappings().stream()
                .map(SchoolMappingRegistry.SchoolMapping::key)
                .toList();
        helper.assertTrue(keys.size() >= 10, "Expected >= 10 mappings, got " + keys.size());
        for (String expected : List.of("fire", "frost", "lightning", "healing", "blood", "nature", "sound")) {
            helper.assertTrue(keys.contains(expected), "Missing mapping key: " + expected);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void attributeSyncBaselineHasNoFreeBonus(GameTestHelper helper) {
        ServerPlayer player = createTestPlayer(helper, "baseline");
        AttributeSyncHandler.syncEntity(player, true);

        Holder<Attribute> ironsFire = requireAttr(helper, "irons_spellbooks:fire_spell_power");
        AttributeInstance inst = player.getAttribute(ironsFire);
        helper.assertTrue(inst != null, "Missing irons_spellbooks:fire_spell_power instance");
        helper.assertTrue(inst.getValue() <= 1.0 + EPS,
                "Expected no free Iron's bonus at baseline, got " + inst.getValue());
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void attributeSyncBidirectionalAndNonCompounding(GameTestHelper helper) {
        ServerPlayer player = createTestPlayer(helper, "bidir");
        Holder<Attribute> spFire = requireAttr(helper, "spell_power:fire");
        Holder<Attribute> ironsFire = requireAttr(helper, "irons_spellbooks:fire_spell_power");

        AttributeInstance spInst = player.getAttribute(spFire);
        AttributeInstance ironsInst = player.getAttribute(ironsFire);
        helper.assertTrue(spInst != null && ironsInst != null, "Missing fire attribute instances");

        spInst.addTransientModifier(new AttributeModifier(TEST_SP_MOD, 10.0, AttributeModifier.Operation.ADD_VALUE));
        ironsInst.addTransientModifier(new AttributeModifier(TEST_IRONS_MOD, 0.40, AttributeModifier.Operation.ADD_VALUE));

        AttributeSyncHandler.syncEntity(player, true);

        ResourceLocation toIronsId = IronsRpgBridgeMod.id("from_spell_power/irons_spellbooks_fire_spell_power");
        ResourceLocation toSpId = IronsRpgBridgeMod.id("from_irons/spell_power_fire");
        AttributeModifier firstToIrons = ironsInst.getModifier(toIronsId);
        AttributeModifier firstToSp = spInst.getModifier(toSpId);
        helper.assertTrue(firstToIrons != null && firstToIrons.amount() > 0.0, "Expected bridged from_spell_power modifier");
        helper.assertTrue(firstToSp != null && Math.abs(firstToSp.amount() - 6.0) < EPS,
                "Expected +6.0 SP from +0.40 Iron's, got " + (firstToSp != null ? firstToSp.amount() : null));

        for (int i = 0; i < 9; i++) {
            AttributeSyncHandler.syncEntity(player, true);
        }
        AttributeModifier tenthToIrons = ironsInst.getModifier(toIronsId);
        AttributeModifier tenthToSp = spInst.getModifier(toSpId);
        helper.assertTrue(tenthToIrons != null && Math.abs(tenthToIrons.amount() - firstToIrons.amount()) < EPS,
                "from_spell_power compounded across syncs");
        helper.assertTrue(tenthToSp != null && Math.abs(tenthToSp.amount() - firstToSp.amount()) < EPS,
                "from_irons compounded across syncs");

        spInst.removeModifier(TEST_SP_MOD);
        ironsInst.removeModifier(TEST_IRONS_MOD);
        AttributeSyncHandler.syncEntity(player, true);
        helper.assertTrue(spInst.getModifier(toSpId) == null, "Expected from_irons/spell_power_fire to be removed");
        helper.assertTrue(ironsInst.getModifier(toIronsId) == null, "Expected from_spell_power/irons_spellbooks_fire_spell_power to be removed");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void attributeSyncHasteBidirectional(GameTestHelper helper) {
        ServerPlayer player = createTestPlayer(helper, "haste");
        Holder<Attribute> spHaste = SchoolMappingRegistry.getSpellPowerHaste().orElseThrow();
        Holder<Attribute> ironsCast = SchoolMappingRegistry.getIronsCastTimeReduction().orElseThrow();
        Holder<Attribute> ironsCdr = SchoolMappingRegistry.getIronsCooldownReduction().orElseThrow();

        AttributeInstance hasteInst = player.getAttribute(spHaste);
        AttributeInstance castInst = player.getAttribute(ironsCast);
        AttributeInstance cdrInst = player.getAttribute(ironsCdr);
        helper.assertTrue(hasteInst != null && castInst != null && cdrInst != null, "Missing haste attribute instances");

        hasteInst.addTransientModifier(new AttributeModifier(TEST_HASTE_MOD, 50.0, AttributeModifier.Operation.ADD_VALUE));
        castInst.addTransientModifier(new AttributeModifier(TEST_CAST_RED_MOD, 0.40, AttributeModifier.Operation.ADD_VALUE));

        AttributeSyncHandler.syncEntity(player, true);

        AttributeModifier castMod = castInst.getModifier(IronsRpgBridgeMod.id("haste_to_irons_cast_time"));
        AttributeModifier cdrMod = cdrInst.getModifier(IronsRpgBridgeMod.id("haste_to_irons_cdr"));
        AttributeModifier hasteMod = hasteInst.getModifier(IronsRpgBridgeMod.id("irons_to_spell_haste"));

        helper.assertTrue(castMod != null && Math.abs(castMod.amount() - 0.25) < EPS,
                "Expected +0.25 cast time reduction, got " + (castMod != null ? castMod.amount() : null));
        helper.assertTrue(cdrMod != null && Math.abs(cdrMod.amount() - 0.25) < EPS,
                "Expected +0.25 cooldown reduction, got " + (cdrMod != null ? cdrMod.amount() : null));
        helper.assertTrue(hasteMod != null && Math.abs(hasteMod.amount() - 20.0) < EPS,
                "Expected +20.0 haste, got " + (hasteMod != null ? hasteMod.amount() : null));
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void manaBridgeWaivesRunesAndDeductsMana(GameTestHelper helper) {
        ServerPlayer player = createTestPlayer(helper, "mana_waive");
        ResourceMode prevMode = BridgeConfig.RESOURCE_MODE.get();
        BridgeConfig.RESOURCE_MODE.set(ResourceMode.MANA_FIRST_WAIVE_RUNES);
        try {
            Spell spell = makeTestSpell(SpellSchools.FIRE, "runes:fire_stone", 1, 1.0F);
            MagicData magicData = MagicData.getPlayerMagicData(player);
            magicData.setMana(100.0F);
            float startMana = magicData.getMana();

            Ammo.Result ammo = Ammo.ammoForSpell(player, spell, ItemStack.EMPTY);
            helper.assertTrue(ammo.satisfied(), "Expected SpellCostMixin to waive runes when Mana >= cost");
            helper.assertTrue(ammo.consume() == 0, "Expected 0 runes consumed when waived, got " + ammo.consume());

            float expectedCost = ManaCostCalculator.calculateCastCost(1, 1.0F, ResourceMode.MANA_FIRST_WAIVE_RUNES);
            boolean waived = SpellEngineManaBridge.consumeManaForCast(player, SpellSchools.FIRE.id, 1, 1.0F);
            helper.assertTrue(waived, "Expected consumeManaForCast to return true");
            helper.assertTrue(Math.abs(magicData.getMana() - (startMana - expectedCost)) < 0.01F,
                    "Expected Mana " + (startMana - expectedCost) + ", got " + magicData.getMana());
            helper.succeed();
        } finally {
            BridgeConfig.RESOURCE_MODE.set(prevMode);
        }
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void manaBridgeModesFallbackDenialAndPhysicalBypass(GameTestHelper helper) {
        ServerPlayer player = createTestPlayer(helper, "mana_modes");
        ResourceMode prevMode = BridgeConfig.RESOURCE_MODE.get();
        try {
            MagicData magicData = MagicData.getPlayerMagicData(player);
            magicData.setMana(5.0F);

            BridgeConfig.RESOURCE_MODE.set(ResourceMode.MANA_FIRST_WAIVE_RUNES);
            helper.assertTrue(SpellEngineManaBridge.evaluateCastAttempt(
                    player, SpellSchools.FIRE.id, 1, 1.0F, false) == ManaPaymentResult.DENIED_INSUFFICIENT_MANA,
                    "Expected denial with low mana & 0 runes");
            helper.assertTrue(SpellEngineManaBridge.evaluateCastAttempt(
                    player, SpellSchools.FIRE.id, 1, 1.0F, true) == ManaPaymentResult.FALLBACK_TO_RUNES,
                    "Expected fallback to runes in MANA_FIRST_WAIVE_RUNES");

            BridgeConfig.RESOURCE_MODE.set(ResourceMode.MANA_ONLY);
            helper.assertTrue(SpellEngineManaBridge.evaluateCastAttempt(
                    player, SpellSchools.FIRE.id, 1, 1.0F, true) == ManaPaymentResult.DENIED_INSUFFICIENT_MANA,
                    "Expected denial in MANA_ONLY even when player has runes");

            Spell physicalSpell = makeTestSpell(ExternalSpellSchools.PHYSICAL_MELEE, "minecraft:arrow", 1, 0.5F);
            magicData.setMana(200.0F);
            helper.assertTrue(SpellEngineManaBridge.evaluateCastAttempt(
                    player, ExternalSpellSchools.PHYSICAL_MELEE.id, 1, 0.5F, false) == ManaPaymentResult.BYPASSED_NON_MAGIC,
                    "Expected physical melee to bypass mana bridge");
            Ammo.Result physicalAmmo = Ammo.ammoForSpell(player, physicalSpell, ItemStack.EMPTY);
            helper.assertTrue(!physicalAmmo.satisfied(),
                    "Expected physical melee with 0 arrows NOT to be waived by SpellCostMixin");

            helper.succeed();
        } finally {
            BridgeConfig.RESOURCE_MODE.set(prevMode);
        }
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void manaBridgeChanneledDrainStopsWhenDepleted(GameTestHelper helper) {
        ServerPlayer player = createTestPlayer(helper, "mana_channel");
        ResourceMode prevMode = BridgeConfig.RESOURCE_MODE.get();
        double prevTickCost = BridgeConfig.MANA_PER_CHANNEL_TICK.get();
        BridgeConfig.RESOURCE_MODE.set(ResourceMode.MANA_FIRST_WAIVE_RUNES);
        BridgeConfig.MANA_PER_CHANNEL_TICK.set(1.5);
        try {
            MagicData magicData = MagicData.getPlayerMagicData(player);
            magicData.setMana(4.0F);

            helper.assertTrue(SpellEngineManaBridge.tryDrainChannelMana(player, SpellSchools.FIRE.id),
                    "Tick 1 should succeed");
            helper.assertTrue(Math.abs(magicData.getMana() - 2.5F) < 0.01F,
                    "Expected 2.5 mana after tick 1, got " + magicData.getMana());

            helper.assertTrue(SpellEngineManaBridge.tryDrainChannelMana(player, SpellSchools.FIRE.id),
                    "Tick 2 should succeed");
            helper.assertTrue(Math.abs(magicData.getMana() - 1.0F) < 0.01F,
                    "Expected 1.0 mana after tick 2, got " + magicData.getMana());

            helper.assertTrue(!SpellEngineManaBridge.tryDrainChannelMana(player, SpellSchools.FIRE.id),
                    "Tick 3 should stop when mana < tickCost");
            helper.assertTrue(Math.abs(magicData.getMana() - 1.0F) < 0.01F,
                    "Mana must stay non-negative (1.0), got " + magicData.getMana());
            helper.succeed();
        } finally {
            BridgeConfig.RESOURCE_MODE.set(prevMode);
            BridgeConfig.MANA_PER_CHANNEL_TICK.set(prevTickCost);
        }
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void critBridgeScalesIronsSpellDamageAndHeal(GameTestHelper helper) {
        ServerPlayer caster = createTestPlayer(helper, "crit_caster");
        ServerPlayer target = createTestPlayer(helper, "crit_target");

        Holder<Attribute> critChanceAttr = SchoolMappingRegistry.getSpellPowerCritChance().orElseThrow();
        Holder<Attribute> critDmgAttr = SchoolMappingRegistry.getSpellPowerCritDamage().orElseThrow();
        AttributeInstance ccInst = caster.getAttribute(critChanceAttr);
        AttributeInstance cdInst = caster.getAttribute(critDmgAttr);
        helper.assertTrue(ccInst != null && cdInst != null, "Missing crit attribute instances");

        // Spell Power critical_chance & critical_damage use 100.0 baseline; +100 puts both at 200+ (100% crit, >=2.0x)
        ccInst.addTransientModifier(new AttributeModifier(TEST_CRIT_CHANCE_MOD, 100.0, AttributeModifier.Operation.ADD_VALUE));
        cdInst.addTransientModifier(new AttributeModifier(TEST_CRIT_DMG_MOD, 100.0, AttributeModifier.Operation.ADD_VALUE));

        double expectedMult = cdInst.getValue() / 100.0;
        SpellDamageEvent dmgEvent = new SpellDamageEvent(
                target, 10.0F, SpellDamageSource.source(caster, SpellRegistry.FIREBALL_SPELL.get()));
        NeoForge.EVENT_BUS.post(dmgEvent);
        helper.assertTrue(Math.abs(dmgEvent.getAmount() - (float) (10.0F * expectedMult)) < 0.05F,
                "Expected crit damage " + (10.0F * expectedMult) + ", got " + dmgEvent.getAmount());

        target.setHealth(10.0F);
        SpellHealEvent healEvent = new SpellHealEvent(caster, target, 4.0F, SchoolRegistry.HOLY.get());
        NeoForge.EVENT_BUS.post(healEvent);
        float expectedHealth = 10.0F + (float) (4.0F * (expectedMult - 1.0));
        helper.assertTrue(Math.abs(target.getHealth() - expectedHealth) < 0.05F,
                "Expected target health " + expectedHealth + " after bonus crit heal, got " + target.getHealth());
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void resistBridgeReducesSpellEngineMagicDamage(GameTestHelper helper) {
        ServerPlayer target = createTestPlayer(helper, "resist_target");
        Holder<Attribute> genResist = SchoolMappingRegistry.getIronsSpellResist().orElseThrow();
        Holder<Attribute> fireResist = SchoolMappingRegistry.getSchoolResistAttr("fire").orElseThrow();

        AttributeInstance genInst = target.getAttribute(genResist);
        AttributeInstance fireInst = target.getAttribute(fireResist);
        helper.assertTrue(genInst != null && fireInst != null, "Missing resist attribute instances");

        genInst.addTransientModifier(new AttributeModifier(TEST_RESIST_GEN_MOD, 0.20, AttributeModifier.Operation.ADD_VALUE));
        fireInst.addTransientModifier(new AttributeModifier(TEST_RESIST_SCHOOL_MOD, 0.25, AttributeModifier.Operation.ADD_VALUE));

        Holder<DamageType> fireDamageType = helper.getLevel().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, SpellSchools.FIRE.id));

        LivingIncomingDamageEvent event = new LivingIncomingDamageEvent(
                target, new DamageContainer(new DamageSource(fireDamageType), 20.0F));
        NeoForge.EVENT_BUS.post(event);
        helper.assertTrue(Math.abs(event.getAmount() - 11.0F) < 0.05F,
                "Expected 45% resisted damage (11.0), got " + event.getAmount());

        genInst.removeModifier(TEST_RESIST_GEN_MOD);
        fireInst.removeModifier(TEST_RESIST_SCHOOL_MOD);
        genInst.addTransientModifier(new AttributeModifier(TEST_RESIST_GEN_MOD, 1.0, AttributeModifier.Operation.ADD_VALUE));
        fireInst.addTransientModifier(new AttributeModifier(TEST_RESIST_SCHOOL_MOD, 1.0, AttributeModifier.Operation.ADD_VALUE));

        LivingIncomingDamageEvent clampedEvent = new LivingIncomingDamageEvent(
                target, new DamageContainer(new DamageSource(fireDamageType), 20.0F));
        NeoForge.EVENT_BUS.post(clampedEvent);
        helper.assertTrue(Math.abs(clampedEvent.getAmount() - 3.0F) < 0.05F,
                "Expected clamped 85% reduction (3.0), got " + clampedEvent.getAmount());
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "irons_rpg_bridge_tests")
    public static void crossTriggerBridgeFiresAndRespectsCooldown(GameTestHelper helper) {
        ServerPlayer player = createTestPlayer(helper, "cross_trigger");
        CrossTriggerBridge.clearPlayer(player.getUUID());
        try {
            SpellOnCastEvent event = new SpellOnCastEvent(
                    player, "irons_spellbooks:fireball", 1, 10, SchoolRegistry.FIRE.get(), CastSource.SPELLBOOK);
            NeoForge.EVENT_BUS.post(event);

            long gameTime = helper.getLevel().getGameTime();
            long cooldown = BridgeConfig.CROSS_TRIGGER_COOLDOWN_TICKS.get();
            helper.assertTrue(!CrossTriggerBridge.shouldAllowTrigger(player.getUUID(), gameTime, cooldown),
                    "Expected CrossTriggerBridge to have recorded trigger timestamp and enforce cooldown");
            helper.succeed();
        } finally {
            CrossTriggerBridge.clearPlayer(player.getUUID());
        }
    }

    private static ServerPlayer createTestPlayer(GameTestHelper helper, String suffix) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "IrbTest_" + suffix));
        for (AttributeInstance inst : player.getAttributes().getSyncableAttributes()) {
            inst.getModifiers().stream()
                    .map(AttributeModifier::id)
                    .filter(id -> id.getNamespace().equals(IronsRpgBridgeMod.MOD_ID)
                            || id.getNamespace().equals("irons_rpg_bridge_tests"))
                    .toList()
                    .forEach(inst::removeModifier);
        }
        MagicData.getPlayerMagicData(player).setMana(0.0F);
        player.setHealth(player.getMaxHealth());
        return player;
    }

    private static Holder<Attribute> requireAttr(GameTestHelper helper, String id) {
        return SchoolMappingRegistry.lookup(id).orElseGet(() -> {
            helper.fail("Missing attribute in registry: " + id);
            return null;
        });
    }

    private static Spell makeTestSpell(SpellSchool school, String ammoItemId, int amount, float castDuration) {
        Spell spell = new Spell();
        spell.school = school;
        spell.active = new Spell.Active();
        spell.active.cast = new Spell.Active.Cast();
        spell.active.cast.duration = castDuration;
        spell.cost = new Spell.Cost();
        spell.cost.item = new Spell.Cost.Item();
        spell.cost.item.id = ammoItemId;
        spell.cost.item.amount = amount;
        spell.cost.item.consume = true;
        return spell;
    }
}
