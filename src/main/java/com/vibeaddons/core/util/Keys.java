package com.vibeaddons.core.util;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.MouseButtonEvent;

/** Matches a key mapping's bound key against raw key or mouse button codes (works inside screens). */
public final class Keys {
   private Keys() {
   }

   public static boolean matches(KeyMapping m, int code, boolean mouse) {
      InputConstants.Key k = m.key;
      if (k == null || k.getValue() == InputConstants.UNKNOWN.getValue()) {
         return false;
      }
      return k.getType() == (mouse ? InputConstants.Type.MOUSE : InputConstants.Type.KEYSYM) && k.getValue() == code;
   }

   /**
    * The clicked mouse button numbered the classic way: 0 left, 1 right, 2 middle, 3+ side buttons.
    * Minecraft 26.3 switched to SDL, which numbers them 1 left, 2 middle, 3 right, 4+ side.
    */
   public static int button(MouseButtonEvent e) {
      int b = e.button();
      //#if MC >= 26.3
      //$$ return switch (b) {
      //$$    case 1 -> 0;
      //$$    case 2 -> 2;
      //$$    case 3 -> 1;
      //$$    default -> b - 1;
      //$$ };
      //#else
      return b;
      //#endif
   }
}
