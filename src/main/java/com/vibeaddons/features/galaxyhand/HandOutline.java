package com.vibeaddons.features.galaxyhand;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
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
//$$ import com.mojang.renderpearl.api.pipeline.BlendFunction;
//$$ import com.mojang.renderpearl.api.pipeline.ColorTargetState;
//#else
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
//#endif

/**
 * One thin line around your whole first-person arm and item, drawn over the finished hand. It follows the shape you
 * see on screen, not the single pixels and sides of the model like the outlines of bodies and other players.
 */
public final class HandOutline {
   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(VibeAddons.id("pipeline/hand_outline"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(VibeAddons.id("core/hand_outline"))
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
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
         GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
            new Matrix4f(), new Vector4f(a[0], a[1], a[2], s.outlineBrightness), new Vector3f(s.lineStyle, (float)t, 0.0F),
            new Matrix4f().m00(b[0]).m01(b[1]).m02(b[2]));
         try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            () -> "Vibe Addons hand outline", main.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
            //#if MC >= 26.3
            //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            //$$ pass.setUniform("InSampler", depth, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            //#else
            pass.setPipeline(PIPELINE);
            pass.bindTexture("InSampler", depth, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            //#endif
            pass.setUniform("DynamicTransforms", transforms);
            pass.draw(3, 1, 0, 0);
         }
      } catch (Throwable e) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Galaxy Hand outline failed to draw, using the one on the model", e);
      }
   }
}
