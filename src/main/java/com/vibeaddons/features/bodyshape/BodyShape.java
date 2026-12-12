package com.vibeaddons.features.bodyshape;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.core.Feature;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

/** Curvier, fully clothed body shape built from the skin's own shirt pixels. Synced through cosmetic flags. */
public final class BodyShape extends Feature {
   public static final BodyShape INSTANCE = new BodyShape();
   public static final int MAX = 15;

   private BodyShape() {
      super("bodyshape", "Body Shape", "Gives your model a curvier shape (chest and hips), always covered by your skin's shirt. Other Vibe Addons users see it too.", Category.COSMETICS, false);
   }

   @Override
   public void init() {
      CosmeticFlags.init();
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
         if (renderer instanceof AvatarRenderer r) {
            helper.register(new BodyShapeLayer(r));
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      CosmeticFlags.share();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new BodyShapeScreen(parent);
   }

   @Override
   public String icon() {
      return "♀";
   }

   @Override
   public int iconColor() {
      return 0xFFFF9CC8;
   }

   private static int clamp(int v) {
      return Math.max(0, Math.min(MAX, v));
   }

   /** Your bits for the shared cosmetic flags (0 when off). */
   public int flags() {
      if (!this.isEnabled()) {
         return 0;
      }
      BodyShapeConfig c = BodyShapeConfig.get();
      return CosmeticFlags.BODY_SHAPE | clamp(c.chest) << 2 | clamp(c.hips) << 6;
   }

   /** {chest, hips} sizes 0-15 for a rendered player, or null for none. */
   int[] sizesFor(int entityId) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return null;
      }
      int f;
      if (entityId == mc.player.getId()) {
         f = this.flags();
      } else if (BodyShapeConfig.get().showOthers) {
         f = CosmeticFlags.of(entityId);
      } else {
         return null;
      }
      if ((f & CosmeticFlags.BODY_SHAPE) == 0) {
         return null;
      }
      int chest = f >> 2 & 15;
      int hips = f >> 6 & 15;
      return chest == 0 && hips == 0 ? null : new int[]{chest, hips};
   }
}
