package com.vibeaddons.features.hats;

import com.mojang.blaze3d.platform.NativeImage;
import com.vibeaddons.VibeAddons;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/**
 * Pictures of every hat for the settings grid. All of them are drawn once into a single image on a background thread, at
 * the exact size they show at, so an open menu only draws flat pictures. Redrawn only when the colour or GUI scale changes.
 */
final class HatIcons {
   private static final Identifier TEXTURE = VibeAddons.id("hat_icons");
   static final int COLS = 5;
   private static final int ROWS = (HatModels.NAMES.length + COLS - 1) / COLS;
   /** Samples per pixel each way, for smooth edges. */
   private static final int AA = 3;
   /** Largest picture side in real pixels. */
   private static final int MAX = 256;

   private record Sheet(int key, int tile, int[] pixels) {
   }

   private static CompletableFuture<Sheet> pending;
   private static DynamicTexture texture;
   /** What the uploaded and the last requested pictures show; 0 = nothing yet. */
   private static int shownKey;
   private static int askedKey;
   private static int shownTile;

   private HatIcons() {
   }

   /** Draws every hat's picture; see VibeScreen.CellPainter. */
   static void draw(GuiGraphicsExtractor g, int x, int y, int cols, int stepX, int stepY, int size) {
      int tile = Math.min(MAX, size * Math.max(1, (int)Minecraft.getInstance().getWindow().getGuiScale()));
      update(tile, Hats.Config.get().color);
      if (shownKey == 0) {
         return;
      }
      int t = shownTile;
      for (int i = 0; i < HatModels.NAMES.length; i++) {
         g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x + i % cols * stepX, y + i / cols * stepY, i % COLS * t, i / COLS * t, size, size, t, t, t * COLS, t * ROWS);
      }
   }

   private static void update(int tile, int color) {
      int key = tile << 8 | color;
      if (pending != null && pending.isDone()) {
         CompletableFuture<Sheet> done = pending;
         pending = null;
         try {
            upload(done.join());
         } catch (Throwable t) {
            LoggerFactory.getLogger("vibeaddons").error("Could not draw the hat pictures", t);
         }
      }
      // One at a time: a colour picked meanwhile is drawn next.
      if (key != askedKey && pending == null) {
         askedKey = key;
         for (int i = 0; i < HatModels.NAMES.length; i++) {
            HatModels.get(i);
         }
         pending = CompletableFuture.supplyAsync(() -> new Sheet(key, tile, render(tile, color)), Util.backgroundExecutor());
      }
   }

   private static void upload(Sheet s) {
      int w = s.tile * COLS;
      int h = s.tile * ROWS;
      if (texture == null || s.tile != shownTile) {
         shownKey = 0;
         texture = new DynamicTexture(() -> "vibeaddons hat icons", w, h, false);
         // Closes the old one.
         Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
      }
      NativeImage img = texture.getPixels();
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            img.setPixel(x, y, s.pixels[y * w + x]);
         }
      }
      texture.upload();
      shownTile = s.tile;
      shownKey = s.key;
   }

   /** The whole sheet as ARGB pixels, COLS pictures wide. */
   static int[] render(int tile, int color) {
      int[] out = new int[tile * COLS * tile * ROWS];
      int side = tile * AA;
      int[] rgb = new int[side * side];
      float[] depth = new float[side * side];
      for (int hat = 0; hat < HatModels.NAMES.length; hat++) {
         Arrays.fill(rgb, 0);
         Arrays.fill(depth, Float.NEGATIVE_INFINITY);
         hat(HatModels.get(hat), Hats.rgb(hat, color), rgb, depth, side);
         shrink(rgb, side, out, hat / COLS * tile * tile * COLS + hat % COLS * tile, tile);
      }
      return out;
   }

   private static void hat(HatModels.Part[] parts, int main, int[] rgb, float[] depth, int side) {
      // Seen from the front, a little from the side and above. After this x is right, y up and z towards you.
      Quaternionf view = new Quaternionf().rotateX((float)Math.toRadians(24)).rotateY((float)Math.toRadians(180 + 32));
      Vector3f[][] corners = new Vector3f[parts.length][8];
      float x0 = Float.MAX_VALUE;
      float y0 = Float.MAX_VALUE;
      float x1 = -Float.MAX_VALUE;
      float y1 = -Float.MAX_VALUE;
      for (int p = 0; p < parts.length; p++) {
         HatModels.Part b = parts[p];
         for (int i = 0; i < 8; i++) {
            Vector3f v = new Vector3f((i & 1) == 0 ? b.x0() : b.x1(), (i & 2) == 0 ? b.y0() : b.y1(), (i & 4) == 0 ? b.z0() : b.z1());
            if (b.rot() != null) {
               v.sub(b.pivot()).rotate(b.rot()).add(b.pivot());
            }
            corners[p][i] = v.rotate(view);
            x0 = Math.min(x0, v.x);
            x1 = Math.max(x1, v.x);
            y0 = Math.min(y0, v.y);
            y1 = Math.max(y1, v.y);
         }
      }
      float scale = side * 0.92F / Math.max(x1 - x0, y1 - y0);
      float ox = side / 2.0F - (x0 + x1) / 2.0F * scale;
      float oy = side / 2.0F + (y0 + y1) / 2.0F * scale;
      Vector3f n = new Vector3f();
      for (int p = 0; p < parts.length; p++) {
         HatModels.Part b = parts[p];
         for (int f = 0; f < 6; f++) {
            n.set(HatLayer.NORMALS[f][0], HatLayer.NORMALS[f][1], HatLayer.NORMALS[f][2]);
            if (b.rot() != null) {
               n.rotate(b.rot());
            }
            float light = b.glow() ? 1.0F : 0.78F + 0.22F * n.y - 0.08F * n.x;
            if (n.rotate(view).z <= 0.0F) {
               continue;
            }
            int[] face = HatLayer.FACES[f];
            face(corners[p][face[0]], corners[p][face[1]], corners[p][face[3]], scale, ox, oy,
               0xFF000000 | HatLayer.scale(HatLayer.shade(b.color(), main), light), rgb, depth, side);
         }
      }
   }

   /** Fills the parallelogram with corner a and neighbours b and c. */
   private static void face(Vector3f a, Vector3f b, Vector3f c, float scale, float ox, float oy, int color, int[] rgb, float[] depth, int side) {
      float ax = ox + a.x * scale;
      float ay = oy - a.y * scale;
      float ux = (b.x - a.x) * scale;
      float uy = (a.y - b.y) * scale;
      float vx = (c.x - a.x) * scale;
      float vy = (a.y - c.y) * scale;
      float det = ux * vy - uy * vx;
      if (Math.abs(det) < 1.0E-4F) {
         return;
      }
      int left = Math.max(0, (int)Math.floor(ax + Math.min(0, ux) + Math.min(0, vx)));
      int right = Math.min(side - 1, (int)Math.ceil(ax + Math.max(0, ux) + Math.max(0, vx)));
      int top = Math.max(0, (int)Math.floor(ay + Math.min(0, uy) + Math.min(0, vy)));
      int bottom = Math.min(side - 1, (int)Math.ceil(ay + Math.max(0, uy) + Math.max(0, vy)));
      for (int y = top; y <= bottom; y++) {
         for (int x = left; x <= right; x++) {
            float dx = x + 0.5F - ax;
            float dy = y + 0.5F - ay;
            float s = (dx * vy - dy * vx) / det;
            float t = (ux * dy - uy * dx) / det;
            if (s < 0.0F || s > 1.0F || t < 0.0F || t > 1.0F) {
               continue;
            }
            float z = a.z + (b.z - a.z) * s + (c.z - a.z) * t;
            int i = y * side + x;
            if (z > depth[i]) {
               depth[i] = z;
               rgb[i] = color;
            }
         }
      }
   }

   /** Averages each AA x AA block into one pixel. */
   private static void shrink(int[] in, int side, int[] out, int start, int tile) {
      for (int y = 0; y < tile; y++) {
         for (int x = 0; x < tile; x++) {
            int r = 0;
            int g = 0;
            int b = 0;
            int n = 0;
            for (int j = 0; j < AA; j++) {
               for (int i = 0; i < AA; i++) {
                  int c = in[(y * AA + j) * side + x * AA + i];
                  if (c != 0) {
                     r += c >> 16 & 255;
                     g += c >> 8 & 255;
                     b += c & 255;
                     n++;
                  }
               }
            }
            if (n > 0) {
               out[start + y * tile * COLS + x] = n * 255 / (AA * AA) << 24 | r / n << 16 | g / n << 8 | b / n;
            }
         }
      }
   }
}
