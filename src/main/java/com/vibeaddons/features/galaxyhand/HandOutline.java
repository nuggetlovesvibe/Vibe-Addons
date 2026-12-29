package com.vibeaddons.features.galaxyhand;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.vibeaddons.VibeAddons;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.slf4j.LoggerFactory;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
//$$ import com.mojang.renderpearl.api.pipeline.BlendFunction;
//$$ import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//$$ import com.mojang.renderpearl.api.pipeline.UniformType;
//#else
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
//#endif

/**
 * One thin line around your whole first-person arm and item, drawn over the finished hand, with light shining out from
 * it for Glow and Flow. It follows the shape you see on screen, not the single pixels and sides of the model like the
 * outlines of bodies and other players.
 */
public final class HandOutline {
   /** Notes which tiles of the screen the hand's edge runs through. */
   private static final RenderPipeline TILES = RenderPipeline.builder()
      .withLocation(VibeAddons.id("pipeline/hand_tiles"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(VibeAddons.id("core/hand_tiles"))
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   /** One step of blurring the hand into the light around it. */
   private static final RenderPipeline GLOW = RenderPipeline.builder()
      .withLocation(VibeAddons.id("pipeline/hand_glow"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(VibeAddons.id("core/hand_glow"))
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
      .withBindGroupLayout(sampler("GlowSampler"))
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALL))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   /** Draws line and light on the tiles near the edge. */
   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(VibeAddons.id("pipeline/hand_outline"))
      .withVertexShader(VibeAddons.id("core/hand_outline"))
      .withFragmentShader(VibeAddons.id("core/hand_outline"))
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
      .withBindGroupLayout(sampler("TileSampler"))
      .withBindGroupLayout(sampler("GlowSampler"))
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withCull(false)
      .build();
   /** How often the hand is shrunk for the light: every step makes it reach twice as far. */
   private static final int STEPS = 4;
   private static RenderTarget tiles;
   /** The hand on smaller and smaller pictures, a quarter of the screen's size first. */
   private static final RenderTarget[] shrunk = new RenderTarget[STEPS];
   /** The same, added back up from the smallest one. The first of these is the finished light. */
   private static final RenderTarget[] grown = new RenderTarget[STEPS - 1];
   /** Set when drawing threw once: hands fall back to the outline drawn on the model. */
   private static boolean failed;

   private HandOutline() {
   }

   private static BindGroupLayout sampler(String name) {
      //#if MC >= 26.3
      //$$ return BindGroupLayout.builder().withUniform(name, UniformType.COMBINED_IMAGE_SAMPLER).build();
      //#else
      return BindGroupLayout.builder().withSampler(name).build();
      //#endif
   }

   /** Whether your own hand gets this outline, so the one on the model is left out. */
   static boolean active() {
      return !failed && Minecraft.getInstance().options.getCameraType().isFirstPerson();
   }

   /**
    * Called right after the hand is drawn, while the depth buffer holds nothing else.
    *
    * @param depth the depth buffer the hand was drawn with
    */
   public static void draw(GpuTextureView depth) {
      GalaxySettings s = GalaxySettings.get();
      Minecraft mc = Minecraft.getInstance();
      if (!GalaxyHandFeature.INSTANCE.isEnabled() || !s.outline || s.outlineBrightness <= 0.0F || !active()
         || mc.player == null || GalaxyWhitelist.isWhitelisted(mc.player.getMainHandItem())) {
         return;
      }
      try {
         RenderTarget main = mc.gameRenderer.mainRenderTarget();
         double t = System.nanoTime() / 1.0E9 % 3600.0;
         int style = s.styleOf(!mc.player.getMainHandItem().isEmpty());
         float[] a = GalaxyPreview.outlineColor(style, t, 0.0);
         float[] b = GalaxyPreview.outlineColor(style, t, 1.0);
         int size = tileSize(s.lineStyle, main.height);
         int across = (main.width + size - 1) / size;
         int down = (main.height + size - 1) / size;
         tiles = sized(tiles, "Vibe Addons hand tiles", across, down, GpuFormat.RGBA8_UNORM);
         // Dark light only shows by covering what is behind it, and must not pick up the white of the hand.
         boolean ink = style == GalaxyPreview.VOID;
         GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
            new Matrix4f(), new Vector4f(a[0], a[1], a[2], s.outlineBrightness), new Vector3f(s.lineStyle, (float)t, size),
            new Matrix4f().setColumn(0, new Vector4f(b[0], b[1], b[2], 0.0F)).setColumn(1, new Vector4f(ink ? 0.0F : 0.55F, ink ? 1.0F : 0.55F, 0.0F, 0.0F)));
         pass("Vibe Addons hand tiles", tiles, TILES, depth, null, null, transforms, 3);
         GpuTextureView light = s.lineStyle == 0 ? tiles.getColorTextureView() : light(main, depth);
         pass("Vibe Addons hand outline", main, PIPELINE, depth, tiles.getColorTextureView(), light, transforms, across * down * 6);
      } catch (Throwable e) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Galaxy Hand outline failed to draw, using the one on the model", e);
      }
   }

   /** Blurs the hand into the light around it (hand_glow.glsl). */
   private static GpuTextureView light(RenderTarget main, GpuTextureView depth) {
      int w = Math.max(1, main.width / 4);
      int h = Math.max(1, main.height / 4);
      for (int i = 0; i < STEPS; i++) {
         shrunk[i] = sized(shrunk[i], "Vibe Addons hand glow", w, h, GpuFormat.RGBA16_FLOAT);
         if (i < STEPS - 1) {
            grown[i] = sized(grown[i], "Vibe Addons hand glow", w, h, GpuFormat.RGBA16_FLOAT);
         }
         w = Math.max(1, w / 2);
         h = Math.max(1, h / 2);
      }
      glow(0, shrunk[0], depth, main.getColorTextureView());
      for (int i = 1; i < STEPS; i++) {
         glow(1, shrunk[i], shrunk[i - 1].getColorTextureView(), shrunk[i - 1].getColorTextureView());
      }
      for (int i = STEPS - 2; i >= 0; i--) {
         RenderTarget wider = i == STEPS - 2 ? shrunk[i + 1] : grown[i + 1];
         glow(2, grown[i], wider.getColorTextureView(), shrunk[i].getColorTextureView());
      }
      return grown[0].getColorTextureView();
   }

   private static void glow(int step, RenderTarget to, GpuTextureView from, GpuTextureView same) {
      GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
         new Matrix4f(), new Vector4f(1.0F), new Vector3f(step, to.width, to.height), new Matrix4f());
      pass("Vibe Addons hand glow", to, GLOW, from, null, same, transforms, 3);
   }

   /** Side of a screen tile in pixels: more than the outline reaches (see hand_outline.glsl), so only neighbours matter. */
   static int tileSize(int style, int height) {
      float reach = (style == 0 ? 3.0F : 88.0F) * Math.max(height / 1080.0F, 0.75F);
      return Math.max(16, (int)Math.ceil(reach) + 2);
   }

   private static RenderTarget sized(RenderTarget t, String name, int w, int h, GpuFormat format) {
      if (t != null && t.width == w && t.height == h) {
         return t;
      }
      if (t != null) {
         t.destroyBuffers();
      }
      //#if MC >= 26.3
      //$$ return new TextureTarget(name, w, h, format, null);
      //#else
      return new TextureTarget(name, w, h, false, format);
      //#endif
   }

   private static void pass(String name, RenderTarget to, RenderPipeline pipeline, GpuTextureView in, GpuTextureView tileView, GpuTextureView glowView,
         GpuBufferSlice transforms, int vertices) {
      GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      GpuSampler smooth = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
         () -> name, to.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
         //#if MC >= 26.3
         //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
         //#else
         pass.setPipeline(pipeline);
         //#endif
         // Depth is read pixel by pixel, the blurred pictures in between them.
         bind(pass, "InSampler", in, pipeline == GLOW ? smooth : nearest);
         if (tileView != null) {
            bind(pass, "TileSampler", tileView, nearest);
         }
         if (glowView != null) {
            bind(pass, "GlowSampler", glowView, smooth);
         }
         pass.setUniform("DynamicTransforms", transforms);
         pass.draw(vertices, 1, 0, 0);
      }
   }

   private static void bind(RenderPass pass, String name, GpuTextureView view, GpuSampler sampler) {
      //#if MC >= 26.3
      //$$ pass.setUniform(name, view, sampler);
      //#else
      pass.bindTexture(name, view, sampler);
      //#endif
   }
}
