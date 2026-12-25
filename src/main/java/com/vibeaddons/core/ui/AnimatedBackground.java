package com.vibeaddons.core.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.features.galaxyhand.GalaxyPreview;
import com.vibeaddons.features.galaxyhand.GalaxySettings;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Animated backdrop for Vibe Addons screens: a drifting galaxy (Galaxy Hand's renderer) with a randomly
 * picked colour style, star drift and vapour direction. A new look is rolled each time the menu is opened.
 * Rendered at low resolution on a background thread, like the Galaxy Hand preview.
 */
public final class AnimatedBackground {
   private static final int W = 256;
   private static final int H = 144;
   private static final Identifier ID = VibeAddons.id("dynamic/menu_background");
   private static DynamicTexture tex;
   private static Worker worker;
   private static volatile int users;
   /** When it was last drawn, so panels outside our own screens (HUDs, storage, inventory) keep it running too. */
   private static volatile long lastDrawn;
   private static final long IDLE_NANOS = 2_000_000_000L;
   private static boolean haveFrame;

   private AnimatedBackground() {
   }

   /** Picks a new random look. Called when the menu is opened fresh (not when moving between Vibe screens). */
   public static void reroll() {
      GalaxySettings s = new GalaxySettings();
      ThreadLocalRandom r = ThreadLocalRandom.current();
      s.style = r.nextInt(GalaxySettings.STYLE_NAMES.length);
      s.vaporDirection = r.nextInt(8);
      s.starDrift = r.nextInt(8);
      s.starDensity = 0.08F + r.nextFloat() * 0.2F;
      s.twinkle = true;
      s.twinkleBrightness = 0.5F + r.nextFloat() * 0.5F;
      s.vaporOpacity = 0.25F + r.nextFloat() * 0.35F;
      s.vaporSpeed = 0.5F + r.nextFloat();
      s.brightness = 0.8F + r.nextFloat() * 0.5F;
      s.clamp();
      settings = s;
      Worker w = worker;
      if (w != null) {
         w.settings = s;
      }
   }

   /** The current look. */
   private static GalaxySettings settings;

   static void acquire() {
      users++;
      start();
   }

   /** The worker stops by itself once nothing has drawn it for a moment. */
   static void release() {
      if (users > 0) {
         users--;
      }
   }

   private static void start() {
      lastDrawn = System.nanoTime();
      if (worker != null && worker.running) {
         return;
      }
      if (tex == null) {
         tex = new DynamicTexture(() -> "vibeaddons menu background", W, H, false);
         Minecraft.getInstance().getTextureManager().register(ID, tex);
      }
      if (settings == null) {
         reroll();
      }
      worker = new Worker(settings);
      Thread th = new Thread(worker, "Vibe Addons background");
      th.setDaemon(true);
      th.setPriority(Thread.MIN_PRIORITY + 1);
      th.start();
   }

   /** Draws the animated galaxy stretched over a rounded rectangle, then a darkening overlay on top. {@code alpha} fades all of it. */
   public static void drawIn(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int overlay, float alpha) {
      if (w <= 0 || h <= 0) {
         return;
      }
      start();
      worker.upload();
      r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
      if (!haveFrame) {
         Draw.roundFill(g, x, y, w, h, r, VibeScreen.alpha(0xF0050A0C, alpha));
         return;
      }
      int tint = PanelBackground.alpha(0xFFFFFF, alpha);
      // Corner rows are pulled in one by one; the texture is treated as w x h so each row picks its own strip.
      // Rows pulled in by the same amount are drawn as one piece.
      for (int i = 0; i < r; ) {
         int in = Draw.inset(r, i);
         int n = 1;
         while (i + n < r && Draw.inset(r, i + n) == in) {
            n++;
         }
         strip(g, x, y, w, h, in, i, n, tint);
         strip(g, x, y, w, h, in, h - i - n, n, tint);
         i += n;
      }
      strip(g, x, y, w, h, 0, r, h - 2 * r, tint);
      Draw.roundFill(g, x, y, w, h, r, VibeScreen.alpha(overlay, alpha));
   }

   private static void strip(GuiGraphicsExtractor g, int x, int y, int w, int h, int inset, int row, int rows, int tint) {
      int sw = w - 2 * inset;
      if (sw > 0 && rows > 0) {
         g.blit(RenderPipelines.GUI_TEXTURED, ID, x + inset, y + row, (float)inset, (float)row, sw, rows, sw, rows, w, h, tint);
      }
   }

   private static final class Worker implements Runnable {
      volatile GalaxySettings settings;
      volatile boolean running = true;
      private final long start = System.nanoTime();
      private int[] back = new int[W * H];
      private int[] front = new int[W * H];
      private boolean fresh;

      Worker(GalaxySettings s) {
         this.settings = s;
      }

      @Override
      public void run() {
         while (this.running) {
            long begin = System.nanoTime();
            if (users == 0 && begin - lastDrawn > IDLE_NANOS) {
               this.running = false;
               return;
            }
            GalaxySettings s = this.settings;
            double t = (begin - this.start) / 1.0E9;
            try {
               GalaxyPreview.renderBackground(this.back, W, H, s, t, t * s.vaporSpeed % 600.0, s.vaporDirection / 8.0, t * 0.01 % 1.0, 0.5);
            } catch (Throwable ignored) {
            }
            synchronized (this) {
               int[] a = this.front;
               this.front = this.back;
               this.back = a;
               this.fresh = true;
            }
            // Behind HUDs and overlays it drifts slowly enough that half the rate looks the same.
            long sleep = (users > 0 ? 33_333_333L : 66_666_667L) - (System.nanoTime() - begin);
            if (sleep > 0L) {
               try {
                  Thread.sleep(sleep / 1_000_000L, (int)(sleep % 1_000_000L));
               } catch (InterruptedException e) {
                  return;
               }
            }
         }
      }

      synchronized void upload() {
         if (!this.fresh) {
            return;
         }
         this.fresh = false;
         NativeImage img = tex.getPixels();
         if (img == null) {
            return;
         }
         for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
               img.setPixelABGR(x, y, this.front[y * W + x]);
            }
         }
         tex.upload();
         haveFrame = true;
      }
   }
}
