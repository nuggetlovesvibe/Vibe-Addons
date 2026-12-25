package com.vibeaddons.features.noconfirm;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Skyblock;

/** Skip Command Confirm: clicking a command in Hypixel's chat runs it without Minecraft's "are you sure" screen. */
public final class SkipConfirm extends Feature {
   public static final SkipConfirm INSTANCE = new SkipConfirm();

   private SkipConfirm() {
      super("skipconfirm", "Skip Command Confirm", "Clicking a command in chat runs it right away on Hypixel, without Minecraft's confirm screen", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "»";
   }

   @Override
   public int iconColor() {
      return 0xFFFFA8A8;
   }

   @Override
   public void init() {
   }

   /** Only on Hypixel: elsewhere the question protects you from commands a server hides in its chat. */
   public static boolean skip() {
      return INSTANCE.isEnabled() && Skyblock.onHypixel();
   }
}
