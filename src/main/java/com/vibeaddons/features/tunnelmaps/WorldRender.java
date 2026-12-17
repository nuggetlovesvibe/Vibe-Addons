package com.vibeaddons.features.tunnelmaps;

import com.vibeaddons.VibeAddons;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class WorldRender {
   private static final RenderPipeline LINES_XRAY = RenderPipeline.builder(new Snippet[]{RenderPipelines.LINES_SNIPPET})
      .withLocation(Identifier.fromNamespaceAndPath(VibeAddons.MOD_ID, "tunnelmaps/lines_xray"))
      .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
      .withPrimitiveTopology(PrimitiveTopology.LINES)
      .withCull(false)
      //#if MC >= 26.3
      //$$ // 26.3's lines snippet has no colour target; without one, drawing crashes (colour attachment count mismatch).
      //$$ .withColorTargetState(com.mojang.renderpearl.api.pipeline.ColorTargetState.DEFAULT)
      //#endif
      .withDepthStencilState(Optional.empty())
      .build();
   private static final RenderPipeline FILLED_XRAY = RenderPipeline.builder(new Snippet[]{RenderPipelines.DEBUG_FILLED_SNIPPET})
      .withLocation(Identifier.fromNamespaceAndPath(VibeAddons.MOD_ID, "tunnelmaps/filled_xray"))
      .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
      .withCull(false)
      .withDepthStencilState(Optional.empty())
      .build();
   private static final RenderType LINES = RenderType.create(
      "tunnelmaps_lines_xray", RenderSetup.builder(LINES_XRAY).setLayeringTransform(LayeringTransform.NO_LAYERING).createRenderSetup()
   );
   private static final RenderType FILLED = RenderType.create("tunnelmaps_filled_xray", RenderSetup.builder(FILLED_XRAY).createRenderSetup());

   private WorldRender() {
   }

   public static void render(LevelRenderContext ctx) {
      if (TunnelMaps.isEnabled()) {
         Graph.Path path = TunnelMaps.path;
         if (path != null && !path.nodes().isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
               TunnelMapsConfig c = TunnelMapsConfig.get();
               CameraRenderState cam = ctx.levelState().cameraRenderState;
               Vec3 camPos = cam.pos;
               Quaternionf rot = cam.orientation;
               PoseStack pose = ctx.poseStack();
               SubmitNodeCollector out = ctx.submitNodeCollector();
               List<Vec3> points = new ArrayList<>();
               Vector3f look = new Vector3f(0.0F, 0.0F, -1.0F).rotate(rot);
               points.add(camPos.add(look.x * 2.0F, look.y * 2.0F, look.z * 2.0F));

               for (Graph.Node n : path.nodes()) {
                  points.add(TunnelMaps.center(n));
               }

               int color = TunnelMaps.pathColor();
               List<Vec3[]> segments = smoothPath(points, 2.0);
               float width = c.pathWidth;
               pose.pushPose();
               pose.translate(-camPos.x, -camPos.y, -camPos.z);
               out.submitCustomGeometry(
                  pose,
                  LINES,
                  (p, buf) -> {
                     float r = (color >> 16 & 0xFF) / 255.0F;
                     float g = (color >> 8 & 0xFF) / 255.0F;
                     float b = (color & 0xFF) / 255.0F;

                     for (Vec3[] s : segments) {
                        Vec3 nx = s[1].subtract(s[0]).normalize();
                        buf.addVertex(p, (float)s[0].x, (float)s[0].y, (float)s[0].z)
                           .setColor(r, g, b, 1.0F)
                           .setNormal(p, (float)nx.x, (float)nx.y, (float)nx.z)
                           .setLineWidth(width);
                        buf.addVertex(p, (float)s[1].x, (float)s[1].y, (float)s[1].z)
                           .setColor(r, g, b, 1.0F)
                           .setNormal(p, (float)nx.x, (float)nx.y, (float)nx.z)
                           .setLineWidth(width);
                     }
                  }
               );
               Graph.Node last = path.nodes().get(path.nodes().size() - 1);
               char code = Graph.firstColorCode(last.name);
               int wc = code != 0 ? TunnelMaps.colorOf(code) : 16777215;
               double distSq = last.pos.distanceToSqr(camPos);
               float alpha = (float)Math.max(0.2, Math.min(1.0, 0.1 + 0.005 * distSq));
               double x0 = last.pos.x - 0.002;
               double y0 = last.pos.y - 0.002;
               double z0 = last.pos.z - 0.002;
               double x1 = last.pos.x + 1.002;
               double y1 = last.pos.y + 1.002;
               double z1 = last.pos.z + 1.002;
               out.submitCustomGeometry(
                  pose,
                  FILLED,
                  (p, buf) -> filledBox(
                     p,
                     buf,
                     (float)x0,
                     (float)y0,
                     (float)z0,
                     (float)x1,
                     (float)y1,
                     (float)z1,
                     (wc >> 16 & 0xFF) / 255.0F * 0.9F,
                     (wc >> 8 & 0xFF) / 255.0F * 0.9F,
                     (wc & 0xFF) / 255.0F * 0.9F,
                     alpha
                  )
               );
               pose.popPose();
               if (c.showLandmarks) {
                  for (Graph.Node n : path.nodes()) {
                     if (n.name != null && !n.name.isEmpty()) {
                        dynamicText(pose, out, camPos, rot, n.pos, n.name, c.textSize, 0.0F);
                     }
                  }
               }

               Graph.Node at = c.distanceFirst ? path.nodes().get(0) : last;
               dynamicText(pose, out, camPos, rot, at.pos, "§e" + Math.round(path.distance()) + "m", c.textSize, 10.0F);
            }
         }
      }
   }

   static List<Vec3[]> smoothPath(List<Vec3> path, double bez) {
      List<Vec3[]> out = new ArrayList<>();
      int lines = path.size() - 1;

      for (int i = 0; i < lines; i++) {
         Vec3 a = path.get(i);
         Vec3 b = path.get(i + 1);
         Vec3 reduce = b.subtract(a).normalize().scale(bez);
         out.add(new Vec3[]{i != 0 ? a.add(reduce) : a, i != lines - 1 ? b.subtract(reduce) : b});
      }

      for (int i = 0; i + 2 < path.size(); i++) {
         Vec3 a = path.get(i);
         Vec3 m = path.get(i + 1);
         Vec3 c = path.get(i + 2);
         Vec3 p1 = m.subtract(m.subtract(a).normalize().scale(bez));
         Vec3 p3 = m.subtract(m.subtract(c).normalize().scale(bez));
         Vec3 prev = p1;

         for (int s = 1; s <= 30; s++) {
            double t = s / 30.0;
            double u = 1.0 - t;
            Vec3 pt = p1.scale(u * u).add(m.scale(2.0 * u * t)).add(p3.scale(t * t));
            out.add(new Vec3[]{prev, pt});
            prev = pt;
         }
      }

      return out;
   }

   static void dynamicText(PoseStack pose, SubmitNodeCollector out, Vec3 cam, Quaternionf rot, Vec3 loc, String text, double scaleMul, float yOff) {
      Minecraft mc = Minecraft.getInstance();
      double eye = mc.player.getEyeHeight(mc.player.getPose());
      double dist = Math.sqrt(sq(loc.x - cam.x) + sq(loc.y - (cam.y + eye)) + sq(loc.z - cam.z));
      dist = Math.max(dist, 5.0);
      if (!(dist < 4.5)) {
         double distRender = Math.min(dist, 50.0);
         double scale = distRender / 12.0 * scaleMul;
         double rx = cam.x + (loc.x + 0.5 - cam.x) / (dist / distRender);
         double ry = cam.y + eye + (loc.y + 20.0 * dist / 300.0 - (cam.y + eye)) / (dist / distRender);
         double rz = cam.z + (loc.z + 0.5 - cam.z) / (dist / distRender);
         Font font = mc.font;
         Component comp = Component.literal(text);
         float adjusted = (float)(scale * 0.05);
         float x = -font.width(comp) / 2.0F;
         pose.pushPose();
         pose.translate((float)(rx - cam.x), (float)(ry - cam.y), (float)(rz - cam.z));
         pose.mulPose(rot);
         pose.translate(0.0F, -yOff * adjusted, 0.0F);
         pose.scale(adjusted, -adjusted, adjusted);
         out.submitText(pose, x, 0.0F, comp.getVisualOrderText(), true, DisplayMode.SEE_THROUGH, 15728880, -1, 0, 0);
         pose.popPose();
      }
   }

   private static double sq(double v) {
      return v * v;
   }

   private static void filledBox(Pose p, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float bl, float a) {
      float[][] v = new float[][]{
         {x0, y0, z0},
         {x0, y0, z0},
         {x0, y0, z0},
         {x0, y0, z1},
         {x0, y1, z0},
         {x0, y1, z1},
         {x0, y1, z1},
         {x0, y0, z1},
         {x1, y1, z1},
         {x1, y0, z1},
         {x1, y0, z1},
         {x1, y0, z0},
         {x1, y1, z1},
         {x1, y1, z0},
         {x1, y1, z0},
         {x1, y0, z0},
         {x0, y1, z0},
         {x0, y0, z0},
         {x0, y0, z0},
         {x1, y0, z0},
         {x0, y0, z1},
         {x1, y0, z1},
         {x1, y0, z1},
         {x0, y1, z0},
         {x0, y1, z0},
         {x0, y1, z1},
         {x1, y1, z0},
         {x1, y1, z1},
         {x1, y1, z1},
         {x1, y1, z1}
      };

      for (float[] q : v) {
         b.addVertex(p, q[0], q[1], q[2]).setColor(r, g, bl, a);
      }
   }
}
