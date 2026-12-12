package com.vibeaddons.features.bodyshape;

import com.vibeaddons.core.JsonConfig;

public final class BodyShapeConfig {
   private static BodyShapeConfig instance;

   /** Sizes 0-15 (0 = flat). */
   public int chest = 6;
   public int hips = 10;
   public boolean showOthers = true;

   public static BodyShapeConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("bodyshape", BodyShapeConfig.class, BodyShapeConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("bodyshape", this);
   }
}
