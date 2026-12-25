package com.vibeaddons.features.instantsneak;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;

/** Instant Sneak: the camera drops and rises at once when you sneak, without the smooth slide. */
public final class InstantSneak extends Feature {
   public static final InstantSneak INSTANCE = new InstantSneak();

   private InstantSneak() {
      super("instantsneak", "Instant Sneak", "Removes the camera slide when you sneak, like in older versions", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "↓";
   }

   @Override
   public int iconColor() {
      return 0xFF94D82D;
   }

   @Override
   public void init() {
   }
}
