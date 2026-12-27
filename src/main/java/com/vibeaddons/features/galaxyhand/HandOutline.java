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
 * One thin line around your whole first-person arm and item, drawn over the finished hand. It follows the shape you
 * see on screen, not the single pixels and sides of the model like the outlines of bodies and other players.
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
   /** Draws the line on those tiles. */
   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(VibeAddons.id("pipeline/hand_outline"))
      .withVertexShader(VibeAddons.id("core/hand_outline"))
      .withFragmentShader(VibeAddons.id("core/hand_outline"))
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
      //#if MC >= 26.3
      //$$ .withBindGroupLayout(BindGroupLayout.builder().withUniform("TileSampler", UniformType.COMBINED_IMAGE_SAMPLER).build())
      //#else
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("TileSampler").build())
      //#endif
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withCull(false)
      .build();
   private static RenderTarget tiles;
   /** Set when drawing threw once: hands fall back to the outline drawn on the model. */
   private static boolean failed;

   private HandOutline() {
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
         float[] a = GalaxyPreview.outlineColor(s.style, t, 0.0);
         float[] b = GalaxyPreview.outlineColor(s.style, t, 1.0);
         int size = tileSize(s.lineStyle, main.height);
         int across = (main.width + size - 1) / size;
         int down = (main.height + size - 1) / size;
         prepareTiles(across, down);
         GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
            new Matrix4f(), new Vector4f(a[0], a[1], a[2], s.outlineBrightness), new Vector3f(s.lineStyle, (float)t, size),
            new Matrix4f().m00(b[0]).m01(b[1]).m02(b[2]));
         pass("Vibe Addons hand tiles", tiles, TILES, depth, false, transforms, 3);
         pass("Vibe Addons hand outline", main, PIPELINE, depth, true, transforms, across * down * 6);
      } catch (Throwable e) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Galaxy Hand outline failed to draw, using the one on the model", e);
      }
   }

   /** Side of a screen tile in pixels: more than the outline reaches (see hand_outline.glsl), so only neighbours matter. */
   static int tileSize(int style, int height) {
      float reach = (style == 0 ? 3.0F : style == 1 ? 24.0F : 14.0F) * Math.max(height / 1080.0F, 0.75F);
      return Math.max(16, (int)Math.ceil(reach) + 2);
   }

   private static void prepareTiles(int w, int h) {
      if (tiles != null && tiles.width == w && tiles.height == h) {
         return;
      }
      if (tiles != null) {
         tiles.destroyBuffers();
      }
      //#if MC >= 26.3
      //$$ tiles = new TextureTarget("Vibe Addons hand tiles", w, h, GpuFormat.RGBA8_UNORM, null);
      //#else
      tiles = new TextureTarget("Vibe Addons hand tiles", w, h, false, GpuFormat.RGBA8_UNORM);
      //#endif
   }

   private static void pass(String name, RenderTarget to, RenderPipeline pipeline, GpuTextureView depth, boolean readTiles, GpuBufferSlice transforms, int vertices) {
      GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
         () -> name, to.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
         //#if MC >= 26.3
         //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
         //$$ pass.setUniform("InSampler", depth, nearest);
         //$$ if (readTiles) {
         //$$    pass.setUniform("TileSampler", tiles.getColorTextureView(), nearest);
         //$$ }
         //#else
         pass.setPipeline(pipeline);
         pass.bindTexture("InSampler", depth, nearest);
         if (readTiles) {
            pass.bindTexture("TileSampler", tiles.getColorTextureView(), nearest);
         }
         //#endif
         pass.setUniform("DynamicTransforms", transforms);
         pass.draw(vertices, 1, 0, 0);
      }
   }
}
