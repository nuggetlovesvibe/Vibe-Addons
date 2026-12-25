package com.vibeaddons.core.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shared panel background choice for Storage Overlay and Custom Inventory: Dark, Gradient (two colours), Galaxy, the menu theme or Transparent. */
public final class PanelBackground {
   public static final String[] NAMES = {"Dark", "Gradient", "Galaxy", "Menu theme", "Transparent"};
   public static final int DARK = 0;
   public static final int GRADIENT = 1;
   public static final int GALAXY = 2;
   public static final int THEME = 3;
   public static final int TRANSPARENT = 4;

   private PanelBackground() {
   }

   public static int alpha(int argb, float a) {
      return Math.round(Math.max(0.0F, Math.min(1.0F, a)) * 255.0F) << 24 | argb & 0xFFFFFF;
   }

   /**
    * @param top    gradient top colour (Palette value)
    * @param bottom gradient bottom colour (Palette value)
    * @param opacity 0-100
    */
   public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int type, int top, int bottom, int opacity, int radius,
      boolean outline, boolean accentOutline) {
      float a = opacity / 100.0F;
      switch (type) {
         case GRADIENT -> Draw.roundGradient(g, x, y, w, h, radius, alpha(Palette.argb(top), a), alpha(Palette.argb(bottom), a));
         case GALAXY -> AnimatedBackground.drawIn(g, x, y, w, h, alpha(0, Math.min(0.92F, a * 0.85F)));
         case THEME -> {
            Theme.panel(g, x, y, w, h);
            return;
         }
         case TRANSPARENT -> {
         }
         default -> Draw.roundFill(g, x, y, w, h, radius, alpha(0xFF0E0E12, a));
      }
      if (outline) {
         Draw.roundOutline(g, x, y, w, h, radius, accentOutline ? Theme.accent() : 0x30FFFFFF);
      }
   }
}
