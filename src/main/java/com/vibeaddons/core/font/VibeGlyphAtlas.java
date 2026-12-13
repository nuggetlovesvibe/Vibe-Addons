package com.vibeaddons.core.font;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.vibeaddons.VibeAddons;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/**
 * Glyph pages for the mod's own fonts: 512x512 RGBA (white, alpha = coverage) with 4 mip levels, sampled
 * trilinearly. Glyph cells sit at multiples of 8 texels with 8 texels of empty padding around the ink, so no mip
 * level (down to 1/8) mixes texels of two glyphs and bilinear reads never reach a neighbour.
 */
public final class VibeGlyphAtlas {
   public static final int SIZE = 512;
   public static final int LEVELS = 4;
   public static final int PAD = 8;
   private static final Set<GpuTextureView> VIEWS = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

   private final String name;
   private final List<Page> pages = new ArrayList<>();
   private int shelfX;
   private int shelfY;
   private int shelfH;

   public VibeGlyphAtlas(String name) {
      this.name = name;
   }

   /** True for a view of one of our pages (the GUI glyph sampler mixin switches those to trilinear). */
   public static boolean ours(GpuTextureView view) {
      return view != null && VIEWS.contains(view);
   }

   public static GpuSampler sampler() {
      return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
   }

   public record Slot(Page page, int x, int y) {
   }

   static int align(int v) {
      return v + 7 & ~7;
   }

   /** Adds a glyph's coverage (w*h bytes, row-major) and returns where its ink starts. Render thread only. */
   public Slot add(int w, int h, byte[] alpha) {
      int cw = align(w + PAD * 2);
      int ch = align(h + PAD * 2);
      if (cw > SIZE || ch > SIZE) {
         return null;
      }
      Page page = this.pages.isEmpty() ? null : this.pages.getLast();
      if (page == null || this.shelfX + cw > SIZE) {
         this.shelfX = 0;
         this.shelfY += this.shelfH;
         this.shelfH = 0;
      }
      if (page == null || this.shelfY + ch > SIZE) {
         page = new Page(VibeAddons.id("font_atlas/" + this.name + "/" + this.pages.size()));
         this.pages.add(page);
         this.shelfX = 0;
         this.shelfY = 0;
         this.shelfH = 0;
      }
      int cx = this.shelfX;
      int cy = this.shelfY;
      this.shelfX += cw;
      this.shelfH = Math.max(this.shelfH, ch);
      page.write(cx, cy, cw, ch, w, h, alpha);
      return new Slot(page, cx + PAD, cy + PAD);
   }

   public void close() {
      List<Page> list = new ArrayList<>(this.pages);
      this.pages.clear();
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         for (Page p : list) {
            VIEWS.remove(p.getTextureView());
            mc.getTextureManager().release(p.id);
         }
      });
   }

   public static final class Page extends AbstractTexture {
      public final Identifier id;

      Page(Identifier id) {
         this.id = id;
         var device = RenderSystem.getDevice();
         this.texture = device.createTexture(() -> "Vibe font " + id, 7, GpuFormat.RGBA8_UNORM, SIZE, SIZE, 1, LEVELS);
         this.sampler = sampler();
         this.textureView = device.createTextureView(this.texture);
         var enc = device.createCommandEncoder();
         for (int k = 0; k < LEVELS; k++) {
            int s = SIZE >> k;
            try (NativeImage img = new NativeImage(NativeImage.Format.RGBA, s, s, false)) {
               for (int y = 0; y < s; y++) {
                  for (int x = 0; x < s; x++) {
                     img.setPixel(x, y, 0x00FFFFFF);
                  }
               }
               enc.writeToTexture(this.texture, img, k, 0, 0, 0);
            }
         }
         VIEWS.add(this.textureView);
         Minecraft.getInstance().getTextureManager().register(id, this);
      }

      /** Writes a cell (ink at +PAD,+PAD) and its box-filtered mips. */
      void write(int cx, int cy, int cw, int ch, int w, int h, byte[] alpha) {
         float[] cov = new float[cw * ch];
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               cov[(y + PAD) * cw + x + PAD] = (alpha[y * w + x] & 0xFF) / 255.0F;
            }
         }
         var enc = RenderSystem.getDevice().createCommandEncoder();
         int lw = cw;
         int lh = ch;
         for (int k = 0; k < LEVELS; k++) {
            if (k > 0) {
               int nw = lw / 2;
               int nh = lh / 2;
               float[] next = new float[nw * nh];
               for (int y = 0; y < nh; y++) {
                  for (int x = 0; x < nw; x++) {
                     int i = y * 2 * lw + x * 2;
                     next[y * nw + x] = (cov[i] + cov[i + 1] + cov[i + lw] + cov[i + lw + 1]) * 0.25F;
                  }
               }
               cov = next;
               lw = nw;
               lh = nh;
            }
            try (NativeImage img = new NativeImage(NativeImage.Format.RGBA, lw, lh, false)) {
               for (int y = 0; y < lh; y++) {
                  for (int x = 0; x < lw; x++) {
                     int a = Math.round(Math.min(1.0F, cov[y * lw + x]) * 255.0F);
                     img.setPixel(x, y, a << 24 | 0xFFFFFF);
                  }
               }
               enc.writeToTexture(this.texture, img, k, 0, cx >> k, cy >> k);
            }
         }
      }
   }
}
