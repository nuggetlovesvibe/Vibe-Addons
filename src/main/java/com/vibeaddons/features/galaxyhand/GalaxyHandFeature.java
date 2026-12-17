package com.vibeaddons.features.galaxyhand;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/**
 * Galaxy Hand: renders your first-person hand and held items (and your own held item in third person)
 * with an animated galaxy shader. Ported from the standalone Galaxy Hand 2.5.3 mod.
 */
public final class GalaxyHandFeature extends Feature {
   public static final GalaxyHandFeature INSTANCE = new GalaxyHandFeature();

   private KeyMapping whitelistKey;
   private KeyMapping menuKey;

   private GalaxyHandFeature() {
      super("galaxyhand", "Galaxy", "Animated galaxy texture on your hand, held items and (optionally) your whole character", Category.COSMETICS, true);
   }

   @Override
   public void init() {
      GalaxySettings.get();
      GalaxySync.init();
      this.whitelistKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.vibeaddons.galaxyhand.whitelist", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), VibeAddons.KEY_CATEGORY));
      this.menuKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.vibeaddons.galaxyhand.menu", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), VibeAddons.KEY_CATEGORY));

      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         while (this.whitelistKey.consumeClick()) {
            GalaxyWhitelist.toggleHeldItem();
         }
         while (this.menuKey.consumeClick()) {
            GalaxyData.requestOpenMenu();
         }
      });

      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
         ClientCommands.literal("galaxy").executes(ctx -> {
            GalaxyData.requestOpenMenu();
            return 1;
         })));
   }

   @Override
   protected void onToggle(boolean enabled) {
      GalaxySync.share();
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return 0xFFC9A0FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new GalaxyScreen(parent);
   }
}
