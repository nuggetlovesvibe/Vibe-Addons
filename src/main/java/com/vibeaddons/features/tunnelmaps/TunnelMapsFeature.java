package com.vibeaddons.features.tunnelmaps;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tunnel Maps: Glacite Tunnels navigation. Open your inventory to pick a destination and follow the path.
 * Port of SkyHanni's Tunnel Maps (Thunderblade73 and the SkyHanni contributors, LGPL-2.1); see LICENSE-LGPL-2.1.txt.
 */
public final class TunnelMapsFeature extends Feature {
   public static final TunnelMapsFeature INSTANCE = new TunnelMapsFeature();
   public static final Logger LOGGER = LoggerFactory.getLogger("Vibe Addons/Tunnel Maps");

   private KeyMapping campfireKey;
   private KeyMapping nextSpotKey;
   private KeyMapping menuKey;
   private boolean attackWasDown;
   private boolean openMenu;

   private TunnelMapsFeature() {
      super("tunnelmaps", "Tunnel Maps", "Glacite Tunnels paths: pick a destination in your inventory", Category.MINING, true);
   }

   @Override
   public void init() {
      TunnelMapsConfig.get();
      TunnelMaps.loadGraph();
      InventoryOverlay.register();
      com.vibeaddons.core.hud.HudLayout.register(new InventoryOverlay.ListElement());
      this.campfireKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.vibeaddons.tunnelmaps.campfire", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), VibeAddons.KEY_CATEGORY));
      this.nextSpotKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.vibeaddons.tunnelmaps.next_spot", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), VibeAddons.KEY_CATEGORY));
      this.menuKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.vibeaddons.tunnelmaps.menu", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), VibeAddons.KEY_CATEGORY));

      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         TunnelMaps.tick();
         boolean enabled = TunnelMaps.isEnabled();
         while (this.campfireKey.consumeClick()) {
            if (enabled && mc.gui.screen() == null) {
               TunnelMaps.campfireKey();
            }
         }
         while (this.nextSpotKey.consumeClick()) {
            if (enabled && mc.gui.screen() == null) {
               TunnelMaps.nextSpot();
            }
         }
         while (this.menuKey.consumeClick()) {
            this.openMenu = true;
         }
         boolean attack = mc.options.keyAttack.isDown();
         if (attack && !this.attackWasDown && enabled && mc.gui.screen() == null
            && TunnelMapsConfig.get().leftClickPigeon && "ROYAL_PIGEON".equals(skyblockId(mc))) {
            TunnelMaps.nextSpot();
         }
         this.attackWasDown = attack;
         if (this.openMenu && mc.gui.screen() == null) {
            this.openMenu = false;
            mc.gui.setScreen(new TunnelMapsScreen(null));
         }
      });

      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            WorldRender.render(ctx);
         } catch (Throwable t) {
            LOGGER.error("Tunnel Maps render failed", t);
         }
      });

      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (this.isEnabled()) {
            InventoryOverlay.addTooltip(stack, lines);
         }
      });

      ClientCommandRegistrationCallback.EVENT.register((d, ctx) -> d.register(ClientCommands.literal("tunnelmaps").executes(c -> {
         this.openMenu = true;
         return 1;
      })));
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public int iconColor() {
      return 0xFF7FE3F0;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new TunnelMapsScreen(parent);
   }

   private static String skyblockId(Minecraft mc) {
      if (mc.player == null) {
         return "";
      }
      CustomData data = mc.player.getMainHandItem().get(DataComponents.CUSTOM_DATA);
      return data == null ? "" : data.tag.getStringOr("id", "");
   }
}
