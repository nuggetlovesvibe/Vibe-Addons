package com.vibeaddons.features.catcosmetics;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.core.Feature;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

public final class CatTail extends Feature {
   public static final CatTail INSTANCE = new CatTail();

   private CatTail() {
      super("cat_tail", "Cat Tail", "A soft cat tail that sways and flows behind you as you move. Other Vibe Addons users see it too.", Category.COSMETICS, false);
   }

   @Override
   public void init() {
      CosmeticFlags.init();
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
         if (renderer instanceof AvatarRenderer r) {
            helper.register(new CatTailLayer(r));
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      CosmeticFlags.share();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CatScreen(parent, false);
   }

   @Override
   public String icon() {
      return "~";
   }

   @Override
   public int iconColor() {
      return 0xFFF6D6FA;
   }
}
