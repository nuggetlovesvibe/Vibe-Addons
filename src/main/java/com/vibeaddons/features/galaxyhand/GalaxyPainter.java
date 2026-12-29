package com.vibeaddons.features.galaxyhand;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.vibeaddons.VibeAddons;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.slf4j.LoggerFactory;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//#else
import com.mojang.blaze3d.pipeline.ColorTargetState;
//#endif

/** Draws the moving pictures of the settings screen with the very same shader code your hand uses (galaxy_preview.glsl). */
final class GalaxyPainter {
   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(VibeAddons.id("pipeline/galaxy_preview"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(VibeAddons.id("core/galaxy_preview"))
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   /** Set when drawing threw once: the settings then simply have no pictures. */
   private static boolean failed;
   /** Pictures are redrawn about 60 times a second at most, however fast the game runs. */
   private static final long MIN_NANOS = 15_000_000L;

   /** The numbers are the ones the shader knows. */
   enum Picture {
      BACKDROP, DESIGNS, COLOURS, MODEL;

      private final Identifier id = VibeAddons.id("galaxyhand/dynamic/" + this.name().toLowerCase(java.util.Locale.ROOT));
      private Canvas canvas;
      private long drawn;
   }

   /** A picture we draw into, which menus can use like any other texture. */
   private static final class Canvas extends AbstractTexture {
      final TextureTarget target;

      Canvas(int w, int h) {
         //#if MC >= 26.3
         //$$ this.target = new TextureTarget("Vibe Addons galaxy preview", w, h, GpuFormat.RGBA8_UNORM, null);
         //#else
         this.target = new TextureTarget("Vibe Addons galaxy preview", w, h, false, GpuFormat.RGBA8_UNORM);
         //#endif
         this.texture = this.target.getColorTexture();
         this.textureView = this.target.getColorTextureView();
         this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      }

      @Override
      public void close() {
         this.texture = null;
         this.textureView = null;
         this.target.destroyBuffers();
      }
   }

   private GalaxyPainter() {
   }

   /** Moment and view shown in the pictures. */
   record Moment(double seconds, double phase, double yaw01) {
   }

   static Identifier backdrop(int w, int h, GalaxySettings s, int look, int style, Moment m) {
      return draw(Picture.BACKDROP, w, h, s, look, style, m, new Vector4f());
   }

   /** All designs in one picture, cols beside each other. */
   static Identifier designs(int w, int h, int cols, int rows, float radius, GalaxySettings s, int style, Moment m) {
      return draw(Picture.DESIGNS, w, h, s, 0, style, m, new Vector4f(cols, rows, GalaxySettings.LOOKS.length, radius));
   }

   /** All colours in one picture. */
   static Identifier colours(int w, int h, int cols, int rows, float radius, GalaxySettings s, Moment m) {
      return draw(Picture.COLOURS, w, h, s, 0, 0, m, new Vector4f(cols, rows, GalaxySettings.STYLE_NAMES.length, radius));
   }

   /** Hand (0), body (1) or item (2), on the way from one to the other while change is below 1. */
   static Identifier model(int w, int h, GalaxySettings s, int look, int style, Moment m, int before, int now, float change) {
      return draw(Picture.MODEL, w, h, s, look, style, m, new Vector4f(before, now, change, s.transparency));
   }

   /** Draws the picture and returns its texture, or null if that doesn't work here. */
   private static Identifier draw(Picture p, int w, int h, GalaxySettings s, int look, int style, Moment m, Vector4f extra) {
      if (failed || w < 1 || h < 1) {
         return null;
      }
      try {
         long now = System.nanoTime();
         if (p.canvas == null || p.canvas.target.width != w || p.canvas.target.height != h) {
            p.canvas = new Canvas(w, h);
            // Closes the old one.
            Minecraft.getInstance().getTextureManager().register(p.id, p.canvas);
         } else if (now - p.drawn < MIN_NANOS) {
            return p.id;
         }
         p.drawn = now;
         boolean still = p == Picture.DESIGNS || p == Picture.COLOURS;
         float[] a = GalaxyPreview.outlineColor(style, m.seconds, 0.0);
         float[] b = GalaxyPreview.outlineColor(style, m.seconds, 1.0);
         // Columns: the settings A, B, C and D of galaxyhand_designs.glsl.
         Matrix4f settings = new Matrix4f(
            style + 32 * look, still ? 1.0F : s.brightness, (float)m.phase, s.vaporOpacity,
            (float)m.seconds, still ? 0.0F : (float)m.yaw01, 0.5F, 1.0F,
            s.starDensity, (float)GalaxyData.vaporAngle01(s), 0.0F, still ? 0.0F : 1.0F,
            s.twinkleBrightness, s.twinkle ? 1.0F : 0.0F, s.starDrift, s.outlineBrightness);
         Matrix4f more = new Matrix4f()
            .setColumn(0, new Vector4f(b[0], b[1], b[2], s.outline ? s.lineStyle : -1.0F))
            .setColumn(1, extra);
         GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
            settings, new Vector4f(a[0], a[1], a[2], s.outlineBrightness), new Vector3f(p.ordinal(), w, h), more);
         try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            () -> "Vibe Addons galaxy preview", p.canvas.target.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
            //#if MC >= 26.3
            //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            //#else
            pass.setPipeline(PIPELINE);
            //#endif
            pass.setUniform("DynamicTransforms", transforms);
            pass.draw(3, 1, 0, 0);
         }
         return p.id;
      } catch (Throwable e) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("The Galaxy Hand settings could not draw their pictures", e);
         return null;
      }
   }
}
