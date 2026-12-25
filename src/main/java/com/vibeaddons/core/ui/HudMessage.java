package com.vibeaddons.core.ui;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.hud.HudConfig;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.Movable;
import com.vibeaddons.core.util.SafeEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Short on-screen message drawn just above the action bar, so Hypixel's health/defense/mana line
 * (which constantly overwrites the action bar) can't replace it. Use instead of sendOverlayMessage.
 * Its position and size can be changed in Edit GUI.
 */
public final class HudMessage {
   private static final long FADE_MS = 400L;
   private static final String SAMPLE = "§dGalaxy Hand: §fAdded §rItem §fTo The Whitelist (Galaxy Off)";
   private static volatile String text;
   private static volatile long shownAt;
   private static volatile long duration;

   private HudMessage() {
   }

   public static void show(String message) {
      show(message, 4000L);
   }

   public static void show(String message, long durationMs) {
      text = message;
      duration = durationMs;
      shownAt = System.currentTimeMillis();
   }

   private static Font font() {
      return Minecraft.getInstance().font;
   }

   /** Width of the box around a message before scaling. */
   private static int boxW(String t) {
      return com.vibeaddons.core.ui.Fonts.width(font(), t) + 10;
   }

   private static int defaultX(int w, int boxW, float s) {
      return Math.round((w - boxW * s) / 2.0F);
   }

   private static int defaultY(int h) {
      // Vanilla's action bar sits at h - 68; one line above it, clear of Hypixel's stats line.
      return h - 68 - 17;
   }

   private static void drawBox(GuiGraphicsExtractor g, String t, float a) {
      int tw = com.vibeaddons.core.ui.Fonts.width(font(), t);
      if (com.vibeaddons.core.hud.HudStyle.menuLook()) {
         com.vibeaddons.core.hud.HudStyle.menuBox(g, tw + 10, 14, a);
      } else {
         com.vibeaddons.core.hud.HudStyle.box(g, tw + 10, 14, Math.round(a * 56.0F), false);
      }
      com.vibeaddons.core.hud.HudStyle.centered(g, font(), t, tw + 10, 14, Math.max(8, Math.round(a * 255.0F)) << 24 | 0xFFFFFF);
   }

   public static void register() {
      HudLayout.register(new Element());
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("hud_message"), (g, delta) -> {
         String t = text;
         if (t == null) {
            return;
         }
         long age = System.currentTimeMillis() - shownAt;
         if (age > duration) {
            text = null;
            return;
         }
         float a = Math.min(1.0F, Math.min(age, duration - age) / (float)FADE_MS);
         Minecraft mc = Minecraft.getInstance();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         HudConfig c = HudConfig.get();
         float s = c.messageScale;
         int x = defaultX(w, boxW(t), s) + c.messageOffsetX;
         int y = defaultY(h) + c.messageOffsetY;
         g.pose().pushMatrix();
         g.pose().translate(x, y);
         g.pose().scale(s, s);
         drawBox(g, t, a);
         g.pose().popMatrix();
      });
   }

   private static final class Element implements Movable {
      @Override
      public String name() {
         return "Messages";
      }

      @Override
      public int x(int w, int h) {
         return defaultX(w, this.baseWidth(), this.scale()) + HudConfig.get().messageOffsetX;
      }

      @Override
      public int y(int w, int h) {
         return defaultY(h) + HudConfig.get().messageOffsetY;
      }

      @Override
      public float scale() {
         return HudConfig.get().messageScale;
      }

      @Override
      public int baseWidth() {
         return boxW(SAMPLE);
      }

      @Override
      public int baseHeight() {
         return 14;
      }

      @Override
      public void set(int x, int y, float scale, int w, int h) {
         HudConfig c = HudConfig.get();
         c.messageScale = scale;
         c.messageOffsetX = x - defaultX(w, this.baseWidth(), scale);
         c.messageOffsetY = y - defaultY(h);
      }

      @Override
      public void drawPreview(GuiGraphicsExtractor g) {
         drawBox(g, SAMPLE, 1.0F);
      }

      @Override
      public void reset() {
         HudConfig d = new HudConfig();
         HudConfig c = HudConfig.get();
         c.messageOffsetX = d.messageOffsetX;
         c.messageOffsetY = d.messageOffsetY;
         c.messageScale = d.messageScale;
      }

      @Override
      public void save() {
         HudConfig.get().save();
      }
   }
}
