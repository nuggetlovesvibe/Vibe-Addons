package com.vibeaddons.features.itemanimations;

import com.vibeaddons.core.JsonConfig;

public final class ItemAnimationsConfig {
   private static ItemAnimationsConfig instance;

   public float x = 0.0F;
   public float y = 0.0F;
   public float z = 0.0F;
   public float yaw = 0.0F;
   public float pitch = 0.0F;
   public float roll = 0.0F;
   /** Power of two: 0 = normal size, 1 = double, -1 = half. */
   public float scale = 0.0F;
   /** Power of two: 0 = normal speed, 1 = twice as fast, -1 = half. */
   public float swingSpeed = 0.0F;
   public boolean ignoreEffects = false;
   public boolean thirdPerson = false;
   public boolean otherPlayers = false;
   public boolean noReequipReset = false;
   public boolean swingInPlace = false;
   public boolean noSwing = false;
   public boolean noHandMovement = false;
   /** 1.8-style sword block pose while right-click is held with a sword. */
   public boolean swordBlock = true;
   public boolean swordBlockThirdPerson = true;

   public static ItemAnimationsConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("itemanimations", ItemAnimationsConfig.class, ItemAnimationsConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("itemanimations", this);
   }
}
