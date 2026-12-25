package com.vibeaddons.features.customsky;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.ui.Palette;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.slf4j.LoggerFactory;

/** Draws {@link CustomSky} as a cube around the camera, inside vanilla's sky pass. */
public final class SkyPainter {
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
      .withLocation(VibeAddons.id("pipeline/custom_sky"))
      .withVertexShader(VibeAddons.id("core/sky"))
      .withFragmentShader(VibeAddons.id("core/sky"))
      .withVertexBinding(0, DefaultVertexFormat.POSITION)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withCull(false)
      //#if MC >= 26.3
      //$$ .withColorTargetState(com.mojang.renderpearl.api.pipeline.ColorTargetState.DEFAULT)
      //#endif
      .build();
   private static final int VERTICES = 36;
   private static GpuBuffer cube;
   /** Set when drawing threw once: vanilla's sky comes back instead of retrying every frame. */
   private static boolean failed;

   private SkyPainter() {
   }

   static boolean failed() {
      return failed;
   }

   public static void draw(RenderPass pass) {
      try {
         CustomSky.Config c = CustomSky.c();
         int top = Palette.rgb(c.top);
         int mid = Palette.rgb(c.mid);
         int horizon = Palette.rgb(c.horizon);
         boolean covered = CustomSky.covered();
         int style = covered ? 0 : c.style;
         float turn = (float)(System.currentTimeMillis() % 3600000L / 3600000.0 * c.turn * Math.PI * 2.0 % (Math.PI * 2.0));
         // The four columns carry our settings; see shaders/include/sky.glsl.
         Matrix4f settings = new Matrix4f(
            r(top), g(top), b(top), CustomSky.octaves(),
            r(mid), g(mid), b(mid), c.strength,
            r(horizon), g(horizon), b(horizon), 1.0F / Math.max(0.1F, c.scale),
            c.shooting && !covered ? 1.0F : 0.0F, turn, 0.0F, 0.0F
         );
         if (style == 5) {
            // The black hole grows with the size slider; the noise styles shrink their pattern instead.
            settings.m23(c.scale);
         }
         GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
            RenderSystem.getModelViewMatrixCopy(), new Vector4f(style, CustomSky.seconds(), c.brightness, covered ? 0.0F : c.stars), new Vector3f(), settings);
         //#if MC >= 26.3
         //$$ pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
         //#else
         pass.setPipeline(PIPELINE);
         //#endif
         RenderSystem.bindDefaultUniforms(pass);
         pass.setUniform("DynamicTransforms", transforms);
         pass.setVertexBuffer(0, cube().slice());
         pass.draw(VERTICES, 1, 0, 0);
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Custom Sky failed to draw, using the normal sky", t);
      }
   }

   private static float r(int rgb) {
      return (rgb >> 16 & 0xFF) / 255.0F;
   }

   private static float g(int rgb) {
      return (rgb >> 8 & 0xFF) / 255.0F;
   }

   private static float b(int rgb) {
      return (rgb & 0xFF) / 255.0F;
   }

   private static GpuBuffer cube() {
      if (cube == null) {
         float s = 100.0F;
         float[][] corners = new float[8][];
         for (int i = 0; i < 8; i++) {
            corners[i] = new float[]{(i & 1) == 0 ? -s : s, (i & 2) == 0 ? -s : s, (i & 4) == 0 ? -s : s};
         }
         int[] order = {0, 1, 3, 0, 3, 2, 4, 5, 7, 4, 7, 6, 0, 1, 5, 0, 5, 4, 2, 3, 7, 2, 7, 6, 0, 2, 6, 0, 6, 4, 1, 3, 7, 1, 7, 5};
         ByteBuffer data = ByteBuffer.allocateDirect(VERTICES * 12).order(ByteOrder.nativeOrder());
         for (int i : order) {
            data.putFloat(corners[i][0]).putFloat(corners[i][1]).putFloat(corners[i][2]);
         }
         data.flip();
         cube = RenderSystem.getDevice().createBuffer(() -> "Vibe Addons sky cube", GpuBuffer.USAGE_VERTEX, data);
      }
      return cube;
   }
}
