package com.fantasyfools.ironsrpgbridge.client;

import com.fantasyfools.ironsrpgbridge.config.BridgeConfig;
import com.fantasyfools.ironsrpgbridge.diag.DiagLog;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Client-side tooltip overlay appending Iron's Mana cost guidance on Spell Engine
 * spellbooks, staves, and implements when Mana-for-Runes mode is active.
 */
public final class TooltipManaOverlay {

    private static final ResourceLocation SPELL_CONTAINER_COMPONENT_ID =
            ResourceLocation.fromNamespaceAndPath("spell_engine", "spell_container");

    private TooltipManaOverlay() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        BridgeConfig.ResourceMode mode = BridgeConfig.RESOURCE_MODE.get();
        if (mode == BridgeConfig.ResourceMode.DISABLED) {
            return;
        }

        ItemStack stack = event.getItemStack();
        if (!hasSpellEngineContainer(stack)) {
            return;
        }
        DiagLog.once("tooltip_overlay_active", "TOOLTIP",
                "TooltipManaOverlay ACTIVE on item={} (mode={})", stack.getItem(), mode);

        if (mode == BridgeConfig.ResourceMode.MANA_FIRST_WAIVE_RUNES) {
            event.getToolTip().add(
                    Component.translatable("tooltip.irons_rpg_bridge.mana_waives_runes")
                            .withStyle(ChatFormatting.DARK_AQUA)
            );
        } else if (mode == BridgeConfig.ResourceMode.MANA_ONLY) {
            event.getToolTip().add(
                    Component.translatable("tooltip.irons_rpg_bridge.mana_only")
                            .withStyle(ChatFormatting.DARK_AQUA)
            );
        }
    }

    private static boolean hasSpellEngineContainer(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        DataComponentType<?> componentType = BuiltInRegistries.DATA_COMPONENT_TYPE.get(SPELL_CONTAINER_COMPONENT_ID);
        return componentType != null && stack.has(componentType);
    }
}
