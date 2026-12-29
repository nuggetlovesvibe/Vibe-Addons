package com.vibeaddons.features.galaxyhand;

import com.vibeaddons.mixin.galaxyhand.OverlayTextureAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;

public final class GalaxyData {
   private static long lastNanos = -1L;
   /** Clocks start over after an hour: the pattern jumps once then, but never moves in visible steps. */
   private static final double WRAP = 3600.0;
   /** How far the clouds have flowed: seconds times the flow speed. */
   private static double vaporPhase = 0.0;
   /** Our own clock. The world's time stutters or stands still on some servers. */
   private static double seconds = 0.0;
   private static final double[] slotPhase = new double[GalaxySync.ROWS.length];
   private static final int MARKER = 43981;
   private static boolean openMenu;

   private GalaxyData() {
   }

   public static double vaporPhase() {
      return vaporPhase;
   }

   public static double vaporAngle01(GalaxySettings s) {
      return s.vaporDirection >= 8 ? 1.0 : s.vaporDirection / 8.0;
   }

   public static void requestOpenMenu() {
      openMenu = true;
   }

   public static void update() {
      Minecraft mc = Minecraft.getInstance();
      GalaxySettings s = GalaxySettings.get();
      if (openMenu && mc.gui.screen() == null) {
         openMenu = false;
         mc.gui.setScreen(new GalaxyScreen(null));
      }

      if (!GalaxyHandFeature.INSTANCE.isEnabled() && !GalaxySync.anyOthers()) {
         return;
      }

      long now = System.nanoTime();
      double dt = lastNanos < 0L ? 0.0 : Math.min(0.25, (now - lastNanos) / 1.0E9);
      lastNanos = now;
      vaporPhase = (vaporPhase + dt * s.vaporSpeed) % WRAP;
      seconds = (seconds + dt) % WRAP;
      float yaw = 0.0F;
      float pitch = 0.0F;
      if (mc.player != null) {
         yaw = mc.player.getYRot();
         pitch = mc.player.getXRot();
      }

      double yaw01 = (yaw / 360.0 % 1.0 + 1.0) % 1.0;
      double pitch01 = (pitch + 90.0) / 180.0;

      try {
         DynamicTexture tex = ((OverlayTextureAccessor)mc.gameRenderer.overlayTexture()).galaxyhand$getTexture();
         NativeImage img = tex.getPixels();
         if (img == null) {
            return;
         }

         writeRow(img, 0, s, s.outline && !HandOutline.active(), vaporPhase, yaw01, pitch01);
         GalaxySettings[] others = GalaxySync.slotSettings();
         for (int i = 0; i < GalaxySync.ROWS.length; i++) {
            GalaxySettings o = others[i];
            if (o != null) {
               slotPhase[i] = (slotPhase[i] + dt * o.vaporSpeed) % WRAP;
               writeRow(img, GalaxySync.ROWS[i], o, o.outline, slotPhase[i], yaw01, pitch01);
            }
         }
         tex.upload();
      } catch (Throwable var14) {
      }
   }

   /** Writes one set of galaxy settings into texels 0..11 of a row of the overlay texture. outline: line on the item model. */
   private static void writeRow(NativeImage img, int y, GalaxySettings s, boolean outline, double phase, double yaw01, double pitch01) {
      write(img, 0, y, 0.0, s.brightness / 3.0);
      write(img, 1, y, 0.0, s.vaporOpacity);
      write(img, 2, y, 0.0, yaw01);
      writeRaw(img, 3, y, u16(pitch01), MARKER);
      write(img, 4, y, s.starDensity / 0.5, vaporAngle01(s));
      write(img, 5, y, outline ? 1.0 : 0.0, s.backgroundMode == 0 ? 1.0 : 0.0);
      write(img, 6, y, s.twinkleBrightness, s.twinkle ? 1.0 : 0.0);
      write(img, 7, y, s.starDrift / 15.0, s.bodyOutline ? 1.0 : 0.0);
      writeRaw(img, 8, y, u16(s.outlineBrightness / 2.0), Math.round(s.transparency * 100.0F) + 128 * s.lineStyle);
      writePrecise(img, 9, y, seconds);
      writePrecise(img, 10, y, phase);
      writeRaw(img, 11, y, s.styleOf(false) + 32 * s.lookOf(false), s.styleOf(true) + 32 * s.lookOf(true));
   }

   /** One number up to 4294 in a whole texel, in millionths (galaxy_u32 in the shader). */
   private static void writePrecise(NativeImage img, int x, int y, double v) {
      long n = Math.round(v * 1.0E6);
      writeRaw(img, x, y, (int)(n >> 16), (int)(n & 0xFFFF));
   }

   private static int u16(double v) {
      return (int)Math.round(Math.max(0.0, Math.min(1.0, v)) * 65535.0);
   }

   private static void write(NativeImage img, int x, int y, double a, double b) {
      writeRaw(img, x, y, u16(a), u16(b));
   }

   private static void writeRaw(NativeImage img, int x, int y, int a, int b) {
      int r = a >> 8 & 0xFF;
      int g = a & 0xFF;
      int bl = b >> 8 & 0xFF;
      int al = b & 0xFF;
      img.setPixel(x, y, al << 24 | r << 16 | g << 8 | bl);
   }
}
