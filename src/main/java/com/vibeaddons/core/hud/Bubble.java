package com.vibeaddons.core.hud;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.SafeEvents;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Bubble notification: a fully rounded pill with a round icon and one or two
 * lines, that slides in, waits and swipes out. Each feature makes one, registers it, and calls {@link #show}.
 */
public final class Bubble {
   public static final String[] SLIDES = {"Right", "Left", "Top", "Bottom"};
   public static final int ICON = 16;
   private static final float SLIDE = 0.35F;

   /** Look and timing; embed one in a feature's config. */
   public static final class Style {
      public int slideFrom = 0;
      public float seconds = 3.0F;
      public boolean icon = true;
      public boolean accent = true;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public int opacity = 60;
      public int titleColor = 6;
      public int subColor = 15;
   }

   private final String icon;
   private final Supplier<Style> style;
   private final Supplier<HudPos> pos;
   private volatile String top = "";
   private volatile String sub = "";
   private volatile long at = -1L;

   public Bubble(String icon, Supplier<Style> style, Supplier<HudPos> pos) {
      this.icon = icon;
      this.style = style;
      this.pos = pos;
   }

   public void show(String top, String sub) {
      this.top = top;
      this.sub = sub == null ? "" : sub;
      this.at = System.nanoTime();
   }

   /** Adds the Edit GUI entry and the HUD layer. */
   public void register(String name, String id, BooleanSupplier enabled, Runnable save, String sampleTop, String sampleSub, HudPos defaults) {
      HudLayout.register(new PosElement(name, this.pos, defaults, () -> size(this.style.get(), sampleTop, sampleSub)[0],
         () -> size(this.style.get(), sampleTop, sampleSub)[1], g -> draw(g, this.style.get(), this.icon, sampleTop, sampleSub, 1.0F), save, enabled));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id(id), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.at < 0L || !enabled.getAsBoolean() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         Style s = this.style.get();
         float age = (System.nanoTime() - this.at) / 1.0E9F;
         float hold = Math.max(0.5F, s.seconds);
         if (age > hold + SLIDE * 2) {
            this.at = -1L;
            return;
         }
         float k = age < SLIDE ? ease(age / SLIDE) : age > hold + SLIDE ? 1.0F - easeIn((age - hold - SLIDE) / SLIDE) : 1.0F;
         int sw = mc.getWindow().getGuiScaledWidth();
         int sh = mc.getWindow().getGuiScaledHeight();
         int[] sz = size(s, this.top, this.sub);
         HudPos p = this.pos.get();
         float sc = p.scale;
         float bx = p.x(sw);
         float by = p.y(sh);
         float off = 1.0F - k;
         switch (s.slideFrom) {
            case 1 -> bx -= off * (bx + sz[0] * sc + 4);
            case 2 -> by -= off * (by + sz[1] * sc + 4);
            case 3 -> by += off * (sh - by + 4);
            default -> bx += off * (sw - bx + 4);
         }
         g.pose().pushMatrix();
         g.pose().translate(bx, by);
         g.pose().scale(sc, sc);
         draw(g, s, this.icon, this.top, this.sub, Math.max(0.05F, k));
         g.pose().popMatrix();
      });
   }

   public static int[] size(Style s, String top, String sub) {
      Font f = Minecraft.getInstance().font;
      int text = Math.max(textWidth(f, top), sub.isEmpty() ? 0 : textWidth(f, sub));
      int h = sub.isEmpty() ? 20 : 30;
      int pad = Math.max(HudStyle.padX() + 2, h / 2 - 2);
      int iconW = s.icon ? ICON + 6 : 0;
      return new int[]{pad + iconW + text + pad, h};
   }

   /** Widest of the custom-font and vanilla measurements, so names with unusual glyphs never spill out. */
   private static int textWidth(Font f, String s) {
      return Math.max(Fonts.width(f, s), f.width(s)) + 2;
   }

   /** Draws the bubble at 0,0. Also used for always-on HUDs that want the bubble look. */
   public static void draw(GuiGraphicsExtractor g, Style s, String icon, String top, String sub, float alpha) {
      Font f = Minecraft.getInstance().font;
      int[] sz = size(s, top, sub);
      int w = sz[0];
      int h = sz[1];
      int a = Math.round(alpha * 255.0F);
      // One fully rounded pill, the same at both ends.
      float op = Math.max(0, Math.min(100, Math.round(HudStyle.opacity(s.opacity) * alpha))) / 100.0F;
      int st = HudStyle.style();
      if (HudStyle.clear(s.transparent)) {
         // Text and icon only.
      } else if (HudStyle.menuLook() && s.opacity > 0) {
         HudStyle.menuBox(g, w, h, alpha);
      } else if (st == HudStyle.NA) {
         g.fill(0, 0, w, h, Math.round(Math.min(1.0F, 0.35F + op * 0.6F) * a) << 24 | 0x0B0B0F);
         g.fill(0, 0, w, 1, withAlpha(Theme.accent() | 0xFF000000, a));
      } else if (st == HudStyle.SKYHANNI) {
         if (op > 0.0F) {
            g.fill(0, 0, w, h, Math.round(op * 0.55F * 255.0F) << 24);
         }
      } else {
         Draw.roundFill(g, 0, 0, w, h, h / 2, Math.round(op * 200.0F) << 24 | 0x101014);
         if (s.outline) {
            Draw.roundOutline(g, 0, 0, w, h, h / 2, withAlpha(0xFFFFFF, Math.round(a * 0.35F)));
         }
      }
      int accent = Theme.accent();
      int x = Math.max(HudStyle.padX() + 2, h / 2 - 2);
      if (s.icon) {
         int iy = (h - ICON) / 2;
         Draw.roundFill(g, x, iy, ICON, ICON, ICON / 2, withAlpha(accent, Math.round(a * 0.35F)));
         text(g, f, icon, x + (ICON - Fonts.width(f, icon)) / 2 + 1, iy + 4, withAlpha(Colors.argb(s.titleColor), a), s.textShadow);
         x += ICON + 6;
      }
      // Text is centred in the space right of the icon, both ways.
      int right = w - Math.max(HudStyle.padX() + 2, h / 2 - 2);
      int area = right - x;
      boolean two = !sub.isEmpty();
      int ty = two ? (h - 19) / 2 + 1 : (h - 7) / 2;
      text(g, f, top, x + (area - Fonts.width(f, top)) / 2, ty, withAlpha(Colors.argb(s.titleColor), a), s.textShadow);
      if (two) {
         text(g, f, sub, x + (area - Fonts.width(f, sub)) / 2, ty + 11, withAlpha(Colors.argb(s.subColor), a), s.textShadow);
      }
   }

   /** Settings rows for a Style, to drop into a VibeScreen. */
   public static void rows(VibeScreen screen, List<VibeScreen.Row> rows, Style s) {
      rows.add(screen.new Dropdown("Slide in from", SLIDES, () -> s.slideFrom, v -> s.slideFrom = v));
      rows.add(screen.new Slider("Bubble time", 1.0, 10.0, 0.5, () -> s.seconds, v -> s.seconds = (float)v, v -> String.format("%.1fs", v)));
      rows.add(screen.new Toggle("Bubble icon", () -> s.icon, v -> s.icon = v));
      rows.add(screen.new ColorPicker("Bubble title colour", () -> s.titleColor, v -> s.titleColor = v));
      rows.add(screen.new ColorPicker("Bubble text colour", () -> s.subColor, v -> s.subColor = v));
      rows.add(screen.new Toggle("Bubble transparent", () -> s.transparent, v -> s.transparent = v));
      rows.add(screen.new Slider("Bubble opacity", 0.0, 100.0, 5.0, () -> s.opacity, v -> s.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
      rows.add(screen.new Toggle("Bubble outline", () -> s.outline, v -> s.outline = v));
      rows.add(screen.new Toggle("Bubble text shadow", () -> s.textShadow, v -> s.textShadow = v));
   }

   private static float ease(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      float u = 1.0F - t;
      return 1.0F - u * u * u;
   }

   private static float easeIn(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      return t * t * t;
   }

   static int withAlpha(int argb, int a) {
      int base = argb >>> 24;
      if (base == 0) {
         base = 255;
      }
      return (Math.max(4, a * base / 255) << 24) | (argb & 0xFFFFFF);
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }
}
