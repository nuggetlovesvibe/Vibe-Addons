package com.vibeaddons.features.motionblur;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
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
 * Draws the last picture see-through over the new one, then keeps a copy of the result for the next frame: one
 * full-screen draw and one plain copy per frame.
 */
final class TrailPainter {
   private static final RenderPipeline PIPELINE = RenderPipeline.builder()
      .withLocation(VibeAddons.id("pipeline/motion_trail"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(VibeAddons.id("core/trail"))
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static RenderTarget last;
   /** Set when drawing threw once: no blur until the module is switched off and on, instead of failing every frame. */
   private static boolean failed;

   private TrailPainter() {
   }

   /** @param keep how much of the last picture stays, 0 to only remember this one */
   static void draw(float keep) {
      if (failed) {
         return;
      }
      try {
         RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
         int w = main.width;
         int h = main.height;
         if (last == null || last.width != w || last.height != h) {
            free();
            //#if MC >= 26.3
            //$$ last = new TextureTarget("Vibe Addons motion trail", w, h, GpuFormat.RGBA8_UNORM, null);
            //#else
            last = new TextureTarget("Vibe Addons motion trail", w, h, false, GpuFormat.RGBA8_UNORM);
            //#endif
            keep = 0.0F;
         }
         if (keep > 0.0F) {
            GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
               new Matrix4f(), new Vector4f(1.0F, 1.0F, 1.0F, keep), new Vector3f(), new Matrix4f());
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
               () -> "Vibe Addons motion trail", main.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty())) {
               //#if MC >= 26.3
               //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
               //$$ pass.setUniform("InSampler", last.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
               //#else
               pass.setPipeline(PIPELINE);
               pass.bindTexture("InSampler", last.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
               //#endif
               pass.setUniform("DynamicTransforms", transforms);
               pass.draw(3, 1, 0, 0);
            }
         }
         RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), last.getColorTexture(), 0, 0, 0, 0, 0, w, h);
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Motion Blur failed to draw, leaving it off", t);
      }
   }

   /** Gives the picture's memory back and lets a failed blur try again. */
   static void reset() {
      failed = false;
      free();
   }

   private static void free() {
      if (last != null) {
         last.destroyBuffers();
         last = null;
      }
   }
}
