package com.fantasyfools.ironsrpgbridge;

import com.fantasyfools.ironsrpgbridge.bridge.attributes.AttributeSyncHandler;
import com.fantasyfools.ironsrpgbridge.bridge.attributes.SchoolMappingRegistry;
import com.fantasyfools.ironsrpgbridge.bridge.combat.CritBridgeHandler;
import com.fantasyfools.ironsrpgbridge.bridge.combat.ResistBridgeHandler;
import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge;
import com.fantasyfools.ironsrpgbridge.bridge.triggers.CrossTriggerBridge;
import com.fantasyfools.ironsrpgbridge.client.TooltipManaOverlay;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(IronsRpgBridgeMod.MOD_ID)
public final class IronsRpgBridgeMod {
    public static final String MOD_ID = "irons_rpg_bridge";
    public static final Logger LOGGER = LogUtils.getLogger();

    public IronsRpgBridgeMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, BridgeConfig.SPEC);

        modEventBus.addListener(this::onCommonSetup);
        modEventBus.addListener(this::onConfigLoad);
        modEventBus.addListener(this::onConfigReload);

        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.register(AttributeSyncHandler.class);
        gameBus.register(CritBridgeHandler.class);
        gameBus.register(ResistBridgeHandler.class);
        gameBus.register(CrossTriggerBridge.class);
        gameBus.register(SpellEngineManaBridge.class);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            gameBus.register(TooltipManaOverlay.class);
        }

        LOGGER.info("Initialized {} (Tier 1 + Tier 2 compatibility bridge, dist={})", MOD_ID, FMLEnvironment.dist);
    }

    private void onConfigLoad(final ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == BridgeConfig.SPEC) {
            DiagLog.info("CONFIG", "Loaded {} ({})", event.getConfig().getFileName(), event.getConfig().getType());
        }
    }

    private void onConfigReload(final ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == BridgeConfig.SPEC) {
            DiagLog.info("CONFIG", "Reloaded {} ({})", event.getConfig().getFileName(), event.getConfig().getType());
        }
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            DiagLog.info("STARTUP", "CommonSetup starting (configLoaded={}, dist={})",
                    BridgeConfig.SPEC.isLoaded(), FMLEnvironment.dist);
            if (BridgeConfig.SPEC.isLoaded()) {
                DiagLog.info("CONFIG", "attributes: enabled={}, interval={}, spToIrons={}, ironsToSp={}, genWeight={}, hasteCdr={}, hasteCast={}, maxIrons={}, maxHaste={}, soundTarget='{}'",
                        BridgeConfig.ENABLE_ATTRIBUTE_BRIDGE.get(),
                        BridgeConfig.SYNC_INTERVAL_TICKS.get(),
                        BridgeConfig.SPELL_POWER_TO_IRONS_RATIO.get(),
                        BridgeConfig.IRONS_TO_SPELL_POWER_RATIO.get(),
                        BridgeConfig.GENERAL_SPELL_POWER_WEIGHT.get(),
                        BridgeConfig.HASTE_TO_IRONS_CDR_RATIO.get(),
                        BridgeConfig.HASTE_TO_IRONS_CAST_TIME_RATIO.get(),
                        BridgeConfig.MAX_BRIDGED_IRONS_BONUS.get(),
                        BridgeConfig.MAX_BRIDGED_HASTE_BONUS.get(),
                        BridgeConfig.SOUND_ATTRIBUTE_IRONS_TARGET.get());
                DiagLog.info("CONFIG", "combat: spellCrits={}, healCrits={}, resistParity={}, maxResist={}",
                        BridgeConfig.ENABLE_IRONS_SPELL_CRITS.get(),
                        BridgeConfig.ENABLE_IRONS_HEAL_CRITS.get(),
                        BridgeConfig.ENABLE_MAGIC_RESIST_PARITY.get(),
                        BridgeConfig.MAX_MAGIC_RESIST_REDUCTION.get());
                DiagLog.info("CONFIG", "mana: mode={}, base={}, perRune={}, perSec={}, perChannelTick={}, schools={}",
                        BridgeConfig.RESOURCE_MODE.get(),
                        BridgeConfig.BASE_MANA_PER_SPELL.get(),
                        BridgeConfig.MANA_PER_RUNE.get(),
                        BridgeConfig.MANA_PER_CAST_SECOND.get(),
                        BridgeConfig.MANA_PER_CHANNEL_TICK.get(),
                        BridgeConfig.BRIDGED_MAGIC_SCHOOLS.get());
                DiagLog.info("CONFIG", "triggers: ironsToSpellEngine={}, cooldownTicks={}",
                        BridgeConfig.ALLOW_IRONS_CASTS_TO_PROC_SPELL_ENGINE_PASSIVES.get(),
                        BridgeConfig.CROSS_TRIGGER_COOLDOWN_TICKS.get());
            }

            SchoolMappingRegistry.initialize();
            SpellEngineManaBridge.registerHooks();
            LOGGER.info("{} common setup complete: {} active school mappings, {} core SP attrs, {} resist attrs",
                    MOD_ID,
                    SchoolMappingRegistry.getMappings().size(),
                    SchoolMappingRegistry.getCoreSpellPowerAttrs().size(),
                    SchoolMappingRegistry.getSchoolResistCount());
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
