package com.fantasyfools.ironsrpgbridge.gametest;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

@Mod("irons_rpg_bridge_tests")
public final class BridgeGameTestsMod {

    public BridgeGameTestsMod(IEventBus modEventBus) {
        modEventBus.addListener((RegisterGameTestsEvent event) -> event.register(BridgeGameTests.class));
    }
}
