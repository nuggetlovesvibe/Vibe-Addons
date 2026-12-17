package com.vibeaddons.features.customfov;

import com.vibeaddons.core.JsonConfig;

public final class CustomFovConfig {
   private static CustomFovConfig instance;

   /** Field of view in degrees. */
   public float fov = 120.0F;
   /** Keep vanilla's dynamic FOV (sprinting, speed, bows, underwater) on top of the custom FOV. */
   public boolean dynamic = true;

   public static CustomFovConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("custom_fov", CustomFovConfig.class, CustomFovConfig::new);
      }
      return instance;
   }

   public void save() {
      this.fov = Math.max(CustomFov.MIN, Math.min(CustomFov.MAX, this.fov));
      JsonConfig.save("custom_fov", this);
   }
}
