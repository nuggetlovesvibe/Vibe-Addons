package com.vibeaddons.core.font;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.platform.TextureUtil;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.client.gui.font.glyphs.EmptyGlyph;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_Vector;
import org.lwjgl.util.freetype.FreeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * TTF/OTF provider for the mod's own fonts (namespace vibeaddons). Two FreeType faces over the same file: the
 * metrics face uses exactly vanilla's size, shift and load flags, so every advance (and so every text width) is
 * bit-identical to vanilla's provider; the raster face draws unhinted at 8 texels per GUI pixel, packed into
 * {@link VibeGlyphAtlas} with mips so text stays smooth and even at any GUI or HUD scale.
 */
public final class VibeTtfProvider implements GlyphProvider {
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons/font");
   /** Raster texels per GUI pixel (level 0); mips go down to 1. */
   static final float RASTER = 8.0F;
   private static final int METRIC_FLAGS = 0x400008;
   private static final int RASTER_FLAGS = FreeType.FT_LOAD_RENDER | FreeType.FT_LOAD_NO_HINTING | FreeType.FT_LOAD_NO_BITMAP;

   private ByteBuffer memory;
   private FT_Face metrics;
   private FT_Face raster;
   private final float oversample;
   private final Int2IntOpenHashMap index = new Int2IntOpenHashMap();
   private final Int2ObjectOpenHashMap<UnbakedGlyph> glyphs = new Int2ObjectOpenHashMap<>();
   private final VibeGlyphAtlas atlas;

   private VibeTtfProvider(ByteBuffer memory, FT_Face metrics, FT_Face raster, TrueTypeGlyphProviderDefinition def) {
      this.memory = memory;
      this.metrics = metrics;
      this.raster = raster;
      this.oversample = def.oversample();
      this.atlas = new VibeGlyphAtlas(def.location().getPath().replaceAll("[^a-z0-9_./-]", "_").replace(".", "_"));
      float sx = def.shift().x();
      float sy = def.shift().y();
      IntSet skip = new IntOpenHashSet();
      def.skip().codePoints().forEach(skip::add);
      int px = Math.round(def.size() * this.oversample);
      int rpx = Math.round(def.size() * RASTER);
      try (MemoryStack stack = MemoryStack.stackPush()) {
         FreeType.FT_Set_Pixel_Sizes(metrics, px, px);
         FreeType.FT_Set_Transform(metrics, null, FreeTypeUtil.setVector(FT_Vector.malloc(stack), sx * this.oversample, -sy * this.oversample));
         FreeType.FT_Set_Pixel_Sizes(raster, rpx, rpx);
         FreeType.FT_Set_Transform(raster, null, FreeTypeUtil.setVector(FT_Vector.malloc(stack), sx * RASTER, -sy * RASTER));
         IntBuffer idx = stack.mallocInt(1);
         for (long cp = FreeType.FT_Get_First_Char(metrics, idx); idx.get(0) != 0; cp = FreeType.FT_Get_Next_Char(metrics, cp, idx)) {
            if (!skip.contains((int)cp)) {
               this.index.put((int)cp, idx.get(0));
            }
         }
      }
   }

   /** Our provider for a vibeaddons font, or null to let vanilla load it. */
   public static GlyphProvider tryLoad(ResourceManager rm, TrueTypeGlyphProviderDefinition def) {
      ByteBuffer mem = null;
      FT_Face a = null;
      FT_Face b = null;
      try (InputStream in = rm.open(def.location().withPrefix("font/"))) {
         mem = TextureUtil.readResource(in);
         synchronized (FreeTypeUtil.LIBRARY_LOCK) {
            a = open(mem);
            b = open(mem);
            if (FreeType.FT_Select_Charmap(a, FreeType.FT_ENCODING_UNICODE) != 0 || FreeType.FT_Select_Charmap(b, FreeType.FT_ENCODING_UNICODE) != 0) {
               throw new IllegalStateException("no unicode charmap");
            }
            return new VibeTtfProvider(mem, a, b, def);
         }
      } catch (Throwable t) {
         LOG.warn("Couldn't load {} with the smooth font renderer, using vanilla's", def.location(), t);
         synchronized (FreeTypeUtil.LIBRARY_LOCK) {
            if (a != null) {
               FreeType.FT_Done_Face(a);
            }
            if (b != null) {
               FreeType.FT_Done_Face(b);
            }
         }
         if (mem != null) {
            MemoryUtil.memFree(mem);
         }
         return null;
      }
   }

   private static FT_Face open(ByteBuffer mem) {
      try (MemoryStack stack = MemoryStack.stackPush()) {
         PointerBuffer p = stack.mallocPointer(1);
         FreeTypeUtil.assertError(FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), mem, 0L, p), "Initializing font face");
         return FT_Face.create(p.get());
      }
   }

   @Override
   public UnbakedGlyph getGlyph(int cp) {
      if (this.metrics == null || !this.index.containsKey(cp)) {
         return null;
      }
      synchronized (this.glyphs) {
         UnbakedGlyph g = this.glyphs.get(cp);
         if (g == null) {
            g = this.load(this.index.get(cp));
            this.glyphs.put(cp, g);
         }
         return g;
      }
   }

   private UnbakedGlyph load(int idx) {
      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         FreeTypeUtil.assertError(FreeType.FT_Load_Glyph(this.metrics, idx, METRIC_FLAGS), "Loading glyph");
         FT_GlyphSlot slot = this.metrics.glyph();
         if (slot == null) {
            return null;
         }
         float advance = FreeTypeUtil.x(slot.advance()) / this.oversample;
         FT_Bitmap bm = slot.bitmap();
         if (bm.width() <= 0 || bm.rows() <= 0) {
            return new EmptyGlyph(advance);
         }
         return new Glyph(idx, GlyphInfo.simple(advance));
      }
   }

   @Override
   public IntSet getSupportedGlyphs() {
      return this.index.keySet();
   }

   @Override
   public void close() {
      this.atlas.close();
      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         if (this.metrics != null) {
            FreeType.FT_Done_Face(this.metrics);
            this.metrics = null;
         }
         if (this.raster != null) {
            FreeType.FT_Done_Face(this.raster);
            this.raster = null;
         }
      }
      if (this.memory != null) {
         MemoryUtil.memFree(this.memory);
         this.memory = null;
      }
   }

   private final class Glyph implements UnbakedGlyph {
      final int idx;
      final GlyphInfo info;
      BakedGlyph baked;

      Glyph(int idx, GlyphInfo info) {
         this.idx = idx;
         this.info = info;
      }

      @Override
      public GlyphInfo info() {
         return this.info;
      }

      @Override
      public BakedGlyph bake(Stitcher stitcher) {
         if (this.baked != null) {
            return this.baked;
         }
         int w;
         int h;
         int left;
         int top;
         byte[] alpha;
         synchronized (FreeTypeUtil.LIBRARY_LOCK) {
            FT_Face face = VibeTtfProvider.this.raster;
            if (face == null || FreeType.FT_Load_Glyph(face, this.idx, RASTER_FLAGS) != 0 || face.glyph() == null) {
               return stitcher.getMissing();
            }
            FT_GlyphSlot slot = face.glyph();
            FT_Bitmap bm = slot.bitmap();
            w = bm.width();
            h = bm.rows();
            left = slot.bitmap_left();
            top = slot.bitmap_top();
            if (w <= 0 || h <= 0) {
               return this.baked = new EmptyGlyph(this.info.getAdvance()).bake(stitcher);
            }
            int pitch = bm.pitch();
            ByteBuffer buf = bm.buffer(Math.abs(pitch) * h);
            alpha = new byte[w * h];
            for (int y = 0; y < h; y++) {
               int row = pitch >= 0 ? y * pitch : (h - 1 - y) * -pitch;
               for (int x = 0; x < w; x++) {
                  alpha[y * w + x] = buf.get(row + x);
               }
            }
         }
         VibeGlyphAtlas.Slot s = VibeTtfProvider.this.atlas.add(w, h, alpha);
         if (s == null) {
            return stitcher.getMissing();
         }
         float size = VibeGlyphAtlas.SIZE;
         float l = left / RASTER;
         float up = GlyphProvider.BASELINE - top / RASTER;
         this.baked = new BakedSheetGlyph(this.info, GlyphRenderTypes.createForColorTexture(s.page().id), s.page().getTextureView(),
            s.x() / size, (s.x() + w) / size, s.y() / size, (s.y() + h) / size, l, l + w / RASTER, up, up + h / RASTER);
         return this.baked;
      }
   }
}
