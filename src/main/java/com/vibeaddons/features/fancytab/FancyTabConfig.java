package com.vibeaddons.features.fancytab;

import com.vibeaddons.core.JsonConfig;

public final class FancyTabConfig {
   private static FancyTabConfig instance;

   /** Wide, short strip across the top of the screen instead of a roughly square block, keeps the middle clear. */
   public boolean horizontal = false;

   public static FancyTabConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("fancytab", FancyTabConfig.class, FancyTabConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("fancytab", this);
   }
}
