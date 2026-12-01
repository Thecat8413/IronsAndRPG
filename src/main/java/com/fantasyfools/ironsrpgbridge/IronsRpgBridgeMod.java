package com.fantasyfools.ironsrpgbridge;

import com.fantasyfools.ironsrpgbridge.bridge.attributes.AttributeSyncHandler;
import com.fantasyfools.ironsrpgbridge.bridge.attributes.SchoolMappingRegistry;
import com.fantasyfools.ironsrpgbridge.bridge.combat.CritBridgeHandler;
import com.fantasyfools.ironsrpgbridge.bridge.combat.ResistBridgeHandler;
import com.fantasyfools.ironsrpgbridge.bridge.mana.SpellEngineManaBridge;
import com.fantasyfools.ironsrpgbridge.bridge.triggers.CrossTriggerBridge;
import com.fantasyfools.ironsrpgbridge.client.TooltipManaOverlay;
import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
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

        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.register(AttributeSyncHandler.class);
        gameBus.register(CritBridgeHandler.class);
        gameBus.register(ResistBridgeHandler.class);
        gameBus.register(CrossTriggerBridge.class);
        gameBus.register(SpellEngineManaBridge.class);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            gameBus.register(TooltipManaOverlay.class);
        }

        LOGGER.info("Initialized {} (Tier 1 + Tier 2 compatibility bridge)", MOD_ID);
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            SchoolMappingRegistry.initialize();
            SpellEngineManaBridge.registerHooks();
            LOGGER.info("{} common setup complete: {} active school mappings",
                    MOD_ID, SchoolMappingRegistry.getMappings().size());
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
