package com.vibeaddons.features.customfov;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Custom FOV: overrides the world field of view with a slider that goes past vanilla's 30-110 range. */
public final class CustomFov extends Feature {
   public static final CustomFov INSTANCE = new CustomFov();
   public static final float MIN = 10.0F;
   public static final float MAX = 170.0F;

   private CustomFov() {
      super("custom_fov", "Custom FOV", "Set your field of view beyond vanilla's 30-110 range", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "◎";
   }

   @Override
   public int iconColor() {
      return 0xFF8AD7FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CustomFovScreen(parent);
   }

   @Override
   public void init() {
      CustomFovConfig.get();
   }

   /** Replaces the base FOV option in the camera's FOV, keeping speed/underwater effects (scaled). */
   public static float fov(float fov) {
      if (!INSTANCE.isEnabled()) {
         return fov;
      }
      try {
         Minecraft mc = Minecraft.getInstance();
         float base = mc.options.fov().get().floatValue();
         if (base <= 0.0F) {
            return fov;
         }
         float custom = Math.max(MIN, Math.min(MAX, CustomFovConfig.get().fov));
         if (!CustomFovConfig.get().dynamic) {
            return custom;
         }
         return Math.max(1.0F, Math.min(179.0F, fov * custom / base));
      } catch (Throwable t) {
         return fov;
      }
   }
}
