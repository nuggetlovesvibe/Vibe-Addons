package com.vibeaddons.core.hud;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Shared look for overlay HUD boxes, picked in Menu Settings ("HUD style").
 * <ul>
 *   <li>Vibe: dark translucent box with a soft light outline, rounded by the menu's Corner roundness.</li>
 *   <li>Wabi: matches wabisabi's default HUD panel (BSD-3, (c) 2026 mrailouis): black fill, radius 10
 *   capped at half the height, soft 0x50 drop shadow (blur 10), no outline, 0xEBEBEB text with no shadow.</li>
 *   <li>NA: in the spirit of NoammAddons' HUDs (own look, nothing copied): a near-solid dark slab with square corners,
 *   an accent bar across the top, shadowed text.</li>
 *   <li>SkyHanni: in the spirit of SkyHanni's HUDs (own look, nothing copied): bare shadowed text in the Minecraft
 *   look, no box unless the HUD's own background is on, then a flat square one.</li>
 * </ul>
 */
public final class HudStyle {
   public static final String[] NAMES = {"Vibe", "Wabi", "NA", "SkyHanni"};
   public static final int VIBE = 0;
   public static final int WABI = 1;
   public static final int NA = 2;
   public static final int SKYHANNI = 3;
   public static final int PAD_X = 6;
   public static final int PAD_Y = 5;
   public static final int RADIUS = 4;
   private static final int WABI_TEXT = 0xFFEBEBEB;

   private HudStyle() {
   }

   public static int style() {
      return Math.max(0, Math.min(NAMES.length - 1, Theme.get().hudStyle));
   }

   public static boolean wabi() {
      return style() == WABI;
   }

   /** True for every preset that draws HUD boxes and text itself (all but Vibe, which uses each HUD's own options). */
   public static boolean themed() {
      return style() != VIBE;
   }

   public static int padX() {
      return switch (style()) {
         case WABI -> 8;
         case NA -> 6;
         case SKYHANNI -> 3;
         default -> PAD_X;
      };
   }

   public static int padY() {
      return switch (style()) {
         case WABI -> 6;
         case NA -> 5;
         case SKYHANNI -> 2;
         default -> PAD_Y;
      };
   }

   /** Height of a one-line box. */
   public static int lineBoxH() {
      return 8 + padY() * 2;
   }

   /** Top y that vertically centres one line of text (7px cap height + 1 baseline row) in a box of height h. */
   public static int textY(int h) {
      return (h - 8 + 1) / 2;
   }

   /** Draws the box. {@code opacity} is 0-100 for the fill; the outline fades with it. */
   public static void box(GuiGraphicsExtractor g, int w, int h, int opacity, boolean outline) {
      box(g, 0, 0, w, h, opacity, outline);
   }

   /** A HUD's own opacity, or the global one from Menu Settings when that's switched on. */
   public static int opacity(int own) {
      Theme.Config c = Theme.get();
      return c.globalHudOpacity ? c.hudOpacity : own;
   }

   /** Same box for a HUD with its own Transparent setting. */
   public static void box(GuiGraphicsExtractor g, int w, int h, int opacity, boolean outline, boolean transparent) {
      if (!transparent) {
         box(g, 0, 0, w, h, opacity, outline);
      }
   }

   /** True when a HUD draws no box: its own Transparent setting, or the one for every HUD in Menu Settings. */
   public static boolean clear(boolean own) {
      return own || Theme.get().transparentHuds;
   }

   /** True when HUD boxes use the menu's background instead of their own (Menu Settings). */
   public static boolean menuLook() {
      return Theme.syncs(Theme.Sync.HUDS);
   }

   /** The menu's background as a HUD box. Follows the menu's opacity, or the all-HUDs opacity when that's on. */
   public static void menuBox(GuiGraphicsExtractor g, int w, int h, float fade) {
      menuBox(g, 0, 0, w, h, fade);
   }

   private static void menuBox(GuiGraphicsExtractor g, int x, int y, int w, int h, float fade) {
      if (!clear(false)) {
         Theme.hudPanel(g, x, y, w, h, opacity(Theme.get().opacity), Math.max(0.0F, Math.min(1.0F, fade)));
      }
   }

   public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int opacity, boolean outline) {
      box(g, x, y, w, h, opacity, outline, -1);
   }

   /** {@code radius}: corner radius for the rounded styles (Wabi, Vibe), -1 for the style's default; e.g. a HUD's own Corner Roundness setting. */
   public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int opacity, boolean outline, int radius) {
      box(g, x, y, w, h, opacity, outline, radius, 1.0F);
   }

   /** {@code fade}: 0-1 on top of the opacity, for the whole box including its outline (popups fading out). */
   public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int opacity, boolean outline, int radius, float fade) {
      if (clear(false)) {
         return;
      }
      // Opacity 0 = this HUD's background is off, so it stays off.
      if (menuLook() && opacity > 0) {
         menuBox(g, x, y, w, h, fade);
         return;
      }
      opacity = opacity(opacity);
      float a = Math.max(0, Math.min(100, opacity)) / 100.0F;
      if (wabi()) {
         int r = Math.max(0, Math.min(radius < 0 ? 10 : radius, Math.min(w, h) / 2));
         // Soft shadow: stacked rings fading outwards (~10px blur, peak alpha 0x50 scaled by opacity).
         for (int i = 5; i >= 1; i--) {
            int s = i * 2;
            int sa = Math.round(0x50 * a * fade * (6 - i) / 15.0F);
            if (sa > 0) {
               Draw.roundFill(g, x - s / 2, y - s / 2 + 1, w + s, h + s, r + s / 2, sa << 24);
            }
         }
         Draw.roundFill(g, x, y, w, h, r, Math.round(a * fade * 255.0F) << 24);
         if (outline) {
            // wabisabi's optional border: text colour at 40% alpha.
            Draw.roundOutline(g, x, y, w, h, r, faded(0x66EBEBEB, fade));
         }
         return;
      }
      if (style() == NA) {
         // Near-solid slab, square corners, accent bar on top.
         if (a > 0.0F) {
            g.fill(x, y, x + w, y + h, Math.round(Math.min(1.0F, 0.35F + a * 0.6F) * fade * 255.0F) << 24 | 0x0B0B0F);
         }
         g.fill(x, y, x + w, y + 1, faded(Theme.accent() | 0xFF000000, fade));
         if (outline) {
            g.fill(x, y + h - 1, x + w, y + h, faded(0x40FFFFFF, fade));
            g.fill(x, y + 1, x + 1, y + h - 1, faded(0x40FFFFFF, fade));
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, faded(0x40FFFFFF, fade));
         }
         return;
      }
      if (style() == SKYHANNI) {
         // Bare text; a flat square box only when the HUD's own background is on.
         if (a > 0.0F) {
            g.fill(x, y, x + w, y + h, Math.round(a * fade * 0.55F * 255.0F) << 24);
         }
         if (outline && a > 0.0F) {
            Draw.roundOutline(g, x, y, w, h, 0, faded(0x30FFFFFF, fade));
         }
         return;
      }
      int rr = radius < 0 ? Theme.radius() : radius;
      Draw.roundFill(g, x, y, w, h, rr, Math.round(a * fade * 200.0F) << 24 | 0x101014);
      if (outline) {
         Draw.roundOutline(g, x, y, w, h, rr, Math.round((40 + a * 100 * 0.6F) * fade) << 24 | 0xE6E6EE);
      }
   }

   private static int faded(int argb, float fade) {
      return Math.round((argb >>> 24) * fade) << 24 | argb & 0xFFFFFF;
   }

   /** HUD text in the current style: Wabi uses off-white without a shadow; NA and SkyHanni always use a shadow. */
   public static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
      boolean w = wabi();
      Fonts.text(g, f, s, x, y, w && (color & 0xFFFFFF) == 0xFFFFFF ? (color & 0xFF000000) | (WABI_TEXT & 0xFFFFFF) : color, !w);
   }

   /** Whether HUD text should have a shadow in this style (own setting for Vibe). */
   public static boolean shadow(boolean own) {
      return switch (style()) {
         case WABI -> false;
         case NA, SKYHANNI -> true;
         default -> own;
      };
   }

   /** One line of text centred in a box of size w x h at the origin. */
   public static void centered(GuiGraphicsExtractor g, Font f, String s, int w, int h, int color) {
      text(g, f, s, (w - Fonts.width(f, s)) / 2, textY(h), color);
   }
}
