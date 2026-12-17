package com.vibeaddons.features.catcosmetics;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.core.Feature;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

public final class CatEars extends Feature {
   public static final CatEars INSTANCE = new CatEars();

   private CatEars() {
      super("cat_ears", "Cat Ears", "Vibe cat ears that bounce and flop as you move, turn and jump. Other Vibe Addons users see them too.", Category.COSMETICS, false);
   }

   @Override
   public void init() {
      CosmeticFlags.init();
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
         if (renderer instanceof AvatarRenderer r) {
            helper.register(new CatEarsLayer(r));
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      CosmeticFlags.share();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CatScreen(parent, true);
   }

   @Override
   public String icon() {
      return "▲";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAFCB;
   }
}
