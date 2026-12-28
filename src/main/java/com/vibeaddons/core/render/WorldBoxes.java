package com.vibeaddons.core.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vibeaddons.VibeAddons;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Filled and outlined boxes in the world, with or without depth testing. */
public final class WorldBoxes {
   private static RenderPipeline lines(String name, boolean xray) {
      RenderPipeline.Builder b = RenderPipeline.builder(new Snippet[]{RenderPipelines.LINES_SNIPPET})
         .withLocation(VibeAddons.id("boxes/" + name))
         .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
         .withPrimitiveTopology(PrimitiveTopology.LINES)
         .withCull(false);
      //#if MC >= 26.3
      //$$ // On 26.3 the lines snippet has no colour target (vanilla adds one per pipeline). Without it the pipeline has
      //$$ // 0 colour targets and drawing it crashes: "Render pass color attachment count must match pipeline color target state count".
      //$$ b = b.withColorTargetState(com.mojang.renderpearl.api.pipeline.ColorTargetState.DEFAULT);
      //#endif
      if (xray) {
         b = b.withDepthStencilState(Optional.empty());
      }
      return b.build();
   }

   private static RenderPipeline filled(String name, boolean xray) {
      RenderPipeline.Builder b = RenderPipeline.builder(new Snippet[]{RenderPipelines.DEBUG_FILLED_SNIPPET})
         .withLocation(VibeAddons.id("boxes/" + name))
         .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
         .withCull(false);
      if (xray) {
         b = b.withDepthStencilState(Optional.empty());
      }
      return b.build();
   }

   private static final RenderType LINES = RenderType.create("vibe_lines", RenderSetup.builder(lines("lines", false)).setLayeringTransform(LayeringTransform.NO_LAYERING).createRenderSetup());
   private static final RenderType LINES_XRAY = RenderType.create("vibe_lines_xray", RenderSetup.builder(lines("lines_xray", true)).setLayeringTransform(LayeringTransform.NO_LAYERING).createRenderSetup());
   private static final RenderType FILLED = RenderType.create("vibe_filled", RenderSetup.builder(filled("filled", false)).createRenderSetup());
   private static final RenderType FILLED_XRAY = RenderType.create("vibe_filled_xray", RenderSetup.builder(filled("filled_xray", true)).createRenderSetup());
   //#if MC >= 26.3
   //$$ /** See-through coloured quads (position + colour), used by Player ESP on 26.3 where textBackgroundSeeThrough is gone. */
   //$$ public static final RenderType QUADS_XRAY = RenderType.create("vibe_quads_xray", RenderSetup.builder(RenderPipeline.builder(new Snippet[]{RenderPipelines.DEBUG_FILLED_SNIPPET})
   //$$    .withLocation(VibeAddons.id("boxes/quads_xray"))
   //$$    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
   //$$    .withPrimitiveTopology(PrimitiveTopology.QUADS)
   //$$    .withCull(false)
   //$$    .withDepthStencilState(Optional.empty())
   //$$    .build()).createRenderSetup());
   //#endif

   private WorldBoxes() {
   }

   /** False for boxes completely outside the view, which are not worth sending to the renderer. */
   private static boolean visible(LevelRenderContext ctx, AABB box) {
      var cam = ctx.levelState().cameraRenderState;
      Frustum f = cam.cullFrustum;
      // Only trust a frustum that was set up for this camera.
      if (f == null || Math.abs(f.getCamX() - cam.pos.x) > 0.01 || Math.abs(f.getCamY() - cam.pos.y) > 0.01 || Math.abs(f.getCamZ() - cam.pos.z) > 0.01) {
         return true;
      }
      return f.isVisible(box.inflate(0.5));
   }

   /** @param argb colour with alpha; @param throughWalls draw even when blocked */
   public static void filled(LevelRenderContext ctx, AABB box, int argb, boolean throughWalls) {
      if (!visible(ctx, box)) {
         return;
      }
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      float x0 = (float)(box.minX - cam.x);
      float y0 = (float)(box.minY - cam.y);
      float z0 = (float)(box.minZ - cam.z);
      float x1 = (float)(box.maxX - cam.x);
      float y1 = (float)(box.maxY - cam.y);
      float z1 = (float)(box.maxZ - cam.z);
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), throughWalls ? FILLED_XRAY : FILLED, (p, buf) -> strip(p, buf, x0, y0, z0, x1, y1, z1, argb));
   }

   public static void outline(LevelRenderContext ctx, AABB box, int argb, float width, boolean throughWalls) {
      if (!visible(ctx, box)) {
         return;
      }
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      float x0 = (float)(box.minX - cam.x);
      float y0 = (float)(box.minY - cam.y);
      float z0 = (float)(box.minZ - cam.z);
      float x1 = (float)(box.maxX - cam.x);
      float y1 = (float)(box.maxY - cam.y);
      float z1 = (float)(box.maxZ - cam.z);
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), throughWalls ? LINES_XRAY : LINES, (p, buf) -> {
         // The four edges along each axis.
         for (int i = 0; i < 4; i++) {
            float x = (i & 1) == 0 ? x0 : x1;
            float y = (i & 1) == 0 ? y0 : y1;
            float yy = (i & 2) == 0 ? y0 : y1;
            float z = (i & 2) == 0 ? z0 : z1;
            edge(p, buf, x0, y, z, x1, y, z, 1.0F, 0.0F, 0.0F, argb, width);
            edge(p, buf, x, y0, z, x, y1, z, 0.0F, 1.0F, 0.0F, argb, width);
            edge(p, buf, x, yy, z0, x, yy, z1, 0.0F, 0.0F, 1.0F, argb, width);
         }
      });
   }

   private static void edge(Pose p, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, float nx, float ny, float nz, int argb, float width) {
      b.addVertex(p, x0, y0, z0).setColor(argb).setNormal(p, nx, ny, nz).setLineWidth(width);
      b.addVertex(p, x1, y1, z1).setColor(argb).setNormal(p, nx, ny, nz).setLineWidth(width);
   }

   /** A single line between two world positions (tracers). */
   public static void line(LevelRenderContext ctx, Vec3 from, Vec3 to, int argb, float width, boolean throughWalls) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      float a = (argb >>> 24) / 255.0F;
      float x0 = (float)(from.x - cam.x);
      float y0 = (float)(from.y - cam.y);
      float z0 = (float)(from.z - cam.z);
      float x1 = (float)(to.x - cam.x);
      float y1 = (float)(to.y - cam.y);
      float z1 = (float)(to.z - cam.z);
      float nx = x1 - x0;
      float ny = y1 - y0;
      float nz = z1 - z0;
      float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (len > 0.0F) {
         nx /= len;
         ny /= len;
         nz /= len;
      }
      float fx = nx;
      float fy = ny;
      float fz = nz;
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), throughWalls ? LINES_XRAY : LINES, (p, buf) -> {
         buf.addVertex(p, x0, y0, z0).setColor(r, g, b, a).setNormal(p, fx, fy, fz).setLineWidth(width);
         buf.addVertex(p, x1, y1, z1).setColor(r, g, b, a).setNormal(p, fx, fy, fz).setLineWidth(width);
      });
   }

   /** A vertical ring (cylinder outline) of the given radius and height around a world position, in one draw. */
   public static void cylinder(LevelRenderContext ctx, Vec3 center, float radius, float height, int segments, int argb, float width, boolean throughWalls) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      float r = (argb >> 16 & 0xFF) / 255.0F;
      float g = (argb >> 8 & 0xFF) / 255.0F;
      float b = (argb & 0xFF) / 255.0F;
      float a = (argb >>> 24) / 255.0F;
      float cx = (float)(center.x - cam.x);
      float cz = (float)(center.z - cam.z);
      float bottom = (float)(center.y - cam.y);
      float top = bottom + height;
      int n = Math.max(8, segments);
      ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), throughWalls ? LINES_XRAY : LINES, (p, buf) -> {
         float x1 = cx + radius;
         float z1 = cz;
         for (int i = 1; i <= n; i++) {
            double ang = i * 2.0 * Math.PI / n;
            float x2 = cx + (float)(radius * Math.cos(ang));
            float z2 = cz + (float)(radius * Math.sin(ang));
            float nx = x2 - x1;
            float nz = z2 - z1;
            float len = (float)Math.sqrt(nx * nx + nz * nz);
            if (len > 0.0F) {
               nx /= len;
               nz /= len;
            }
            buf.addVertex(p, x1, bottom, z1).setColor(r, g, b, a).setNormal(p, nx, 0.0F, nz).setLineWidth(width);
            buf.addVertex(p, x2, bottom, z2).setColor(r, g, b, a).setNormal(p, nx, 0.0F, nz).setLineWidth(width);
            if (height > 0.0F) {
               buf.addVertex(p, x1, top, z1).setColor(r, g, b, a).setNormal(p, nx, 0.0F, nz).setLineWidth(width);
               buf.addVertex(p, x2, top, z2).setColor(r, g, b, a).setNormal(p, nx, 0.0F, nz).setLineWidth(width);
               buf.addVertex(p, x1, bottom, z1).setColor(r, g, b, a).setNormal(p, 0.0F, 1.0F, 0.0F).setLineWidth(width);
               buf.addVertex(p, x1, top, z1).setColor(r, g, b, a).setNormal(p, 0.0F, 1.0F, 0.0F).setLineWidth(width);
            }
            x1 = x2;
            z1 = z2;
         }
      });
   }

   /** Corner of each strip vertex: bit 0 = max x, bit 1 = max y, bit 2 = max z. */
   private static final byte[] STRIP = {0, 0, 0, 4, 2, 6, 6, 4, 7, 5, 5, 1, 7, 3, 3, 1, 2, 0, 0, 1, 4, 5, 5, 2, 2, 6, 3, 7, 7, 7};

   private static void strip(Pose p, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
      for (byte c : STRIP) {
         b.addVertex(p, (c & 1) == 0 ? x0 : x1, (c & 2) == 0 ? y0 : y1, (c & 4) == 0 ? z0 : z1).setColor(argb);
      }
   }

   /** Recent labels: a component works out its reading order once, which costs far more than drawing it. Render thread only. */
   private static final java.util.Map<String, net.minecraft.network.chat.Component> LABELS = new java.util.LinkedHashMap<>(256, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(java.util.Map.Entry<String, net.minecraft.network.chat.Component> eldest) {
         return this.size() > 512;
      }
   };

   /** A billboard text label at a world position (scale 1 = nametag size). */
   public static void text(LevelRenderContext ctx, Vec3 at, String text, float scale, boolean throughWalls) {
      text(ctx, at, text, 0xFFFFFF, scale, throughWalls);
   }

   /** Same, in an RGB colour. */
   public static void text(LevelRenderContext ctx, Vec3 at, String text, int rgb, float scale, boolean throughWalls) {
      net.minecraft.network.chat.Component label = LABELS.get(text);
      if (label == null) {
         LABELS.put(text, label = net.minecraft.network.chat.Component.literal(text));
      }
      text(ctx, at, label, rgb, scale, throughWalls);
   }

   /** Same, keeping the component's own colours (rgb where it has none). */
   public static void text(LevelRenderContext ctx, Vec3 at, net.minecraft.network.chat.Component comp, int rgb, float scale, boolean throughWalls) {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      var cam = ctx.levelState().cameraRenderState;
      PoseStack pose = ctx.poseStack();
      float s = 0.025F * scale;
      float half = mc.font.width(comp) / 2.0F;
      double reach = Math.max(half, 10.0F) * s;
      if (!visible(ctx, new AABB(at, at).inflate(reach))) {
         return;
      }
      pose.pushPose();
      pose.translate((float)(at.x - cam.pos.x), (float)(at.y - cam.pos.y), (float)(at.z - cam.pos.z));
      pose.mulPose(cam.orientation);
      pose.scale(s, -s, s);
      ctx.submitNodeCollector().submitText(pose, -half, 0.0F, comp.getVisualOrderText(), true,
         throughWalls ? net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH : net.minecraft.client.gui.Font.DisplayMode.NORMAL, 15728880, 0xFF000000 | rgb, 0, 0);
      pose.popPose();
   }
}
