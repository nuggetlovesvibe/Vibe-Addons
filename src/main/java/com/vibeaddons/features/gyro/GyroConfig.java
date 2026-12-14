package com.vibeaddons.features.gyro;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Colors;

public final class GyroConfig {
   private static GyroConfig instance;

   public int color = 5;
   public int opacity = 80;
   public boolean showCooldown = true;
   public int cooldownColor = Colors.RED;
   public boolean cooldownText = true;
   public float height = 0.3F;
   public float lineWidth = 3.0F;
   public boolean throughWalls = false;

   public static GyroConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("gyro", GyroConfig.class, GyroConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("gyro", this);
   }
}
