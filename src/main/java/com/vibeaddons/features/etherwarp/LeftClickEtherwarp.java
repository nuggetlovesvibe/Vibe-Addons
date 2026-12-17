package com.vibeaddons.features.etherwarp;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;

/** Left Click Etherwarp: left-click with an etherwarp item sneaks and right-clicks for you. */
public final class LeftClickEtherwarp extends Feature {
   public static final LeftClickEtherwarp INSTANCE = new LeftClickEtherwarp();
   /** 0 idle, 1 sneak sent, waiting a tick before using, 2 used, release sneak. */
   private int stage;

   private LeftClickEtherwarp() {
      super("left_click_etherwarp", "Left Click Etherwarp", "Left-click with an etherwarp item to etherwarp (sneaks and right-clicks for you)", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "➶";
   }

   @Override
   public void init() {
      ClientTickEvents.START_CLIENT_TICK.register(this::tick);
   }

   private void tick(Minecraft mc) {
      LocalPlayer p = mc.player;
      if (p == null || mc.gameMode == null) { stage = 0; return; }
      if (stage == 2) {
         mc.options.keyShift.setDown(isPhysicallyDown(mc));
         stage = 0;
         return;
      }
      if (stage == 1) {
         use(mc, p);
         return;
      }
      if (!isEnabled() || mc.gui.screen() != null) return;
      if (EtherwarpOverlay.etherwarpData(p.getMainHandItem()) == null) return;
      boolean clicked = false;
      while (mc.options.keyAttack.consumeClick()) clicked = true;
      if (!clicked) return;
      if (p.isShiftKeyDown()) {
         use(mc, p);
      } else {
         mc.options.keyShift.setDown(true);
         stage = 1;
      }
   }

   private void use(Minecraft mc, LocalPlayer p) {
      mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
      stage = 2;
   }

   private static boolean isPhysicallyDown(Minecraft mc) {
      return com.mojang.blaze3d.platform.InputConstants.isKeyDown(KeyMappingHelper.getBoundKeyOf(mc.options.keyShift).getValue());
   }
}
