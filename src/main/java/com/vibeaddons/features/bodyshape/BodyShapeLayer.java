package com.vibeaddons.features.bodyshape;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * Adds rounded, tapered shapes to the front (chest) and back (hips) of the torso. Every face is textured with the
 * skin's own torso pixels (shirt, plus the jacket overlay), so the shape is always clothed exactly like the body.
 * Model space is in pixels here: body spans x -4..4, y 0..12 (+y down), z -2..2 (front is -z).
 */
public final class BodyShapeLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final float JACKET = 0.25F;
   private static boolean failed;

   public BodyShapeLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
      if (failed || s.isInvisible || s.skin == null) {
         return;
      }
      try {
         int[] size = BodyShape.INSTANCE.sizesFor(s.id);
         if (size == null) {
            return;
         }
         Identifier tex = s.skin.body().texturePath();
         int overlay = LivingEntityRenderer.getOverlayCoords(s, 0.0F);
         boolean chestArmor = !s.chestEquipment.isEmpty();
         float front = chestArmor ? 3.0F : 2.0F;
         float back = chestArmor ? 3.0F : !s.legsEquipment.isEmpty() ? 2.5F : 2.0F;
         float chest = size[0] / (float)BodyShape.MAX;
         float hips = size[1] / (float)BodyShape.MAX;
         boolean jacket = s.showJacket;
         pose.pushPose();
         this.getParentModel().body.translateAndRotate(pose);
         nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(tex), (p, vc) -> {
            if (chest > 0.0F) {
               chest(vc, p, light, overlay, chest, front, 0.0F, 0.0F);
            }
            if (hips > 0.0F) {
               hips(vc, p, light, overlay, hips, back, 0.0F, 0.0F);
            }
         });
         if (jacket) {
            nodes.submitCustomGeometry(pose, RenderTypes.entityTranslucent(tex), (p, vc) -> {
               if (chest > 0.0F) {
                  chest(vc, p, light, overlay, chest, front, JACKET, 16.0F);
               }
               if (hips > 0.0F) {
                  hips(vc, p, light, overlay, hips, back, JACKET, 16.0F);
               }
            });
         }
         pose.popPose();
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Body Shape disabled after error", t);
      }
   }

   private static void chest(VertexConsumer vc, Pose p, int light, int overlay, float t, float surface, float e, float dv) {
      float d = 0.6F + 2.4F * t;
      float[] base = {-3.75F - e, 1.75F - e, 3.75F + e, 6.0F + e};
      float[] mid = {-3.5F - e, 2.2F + 0.4F * t - e, 3.5F + e, 6.2F + 0.4F * t + e};
      float[] tip = {-3.0F - e, 2.9F + 0.6F * t - e, 3.0F + e, 6.1F + 0.5F * t + e};
      float z0 = -(surface - 0.1F);
      float z1 = -(surface + e + d * 0.65F);
      float z2 = -(surface + e + d);
      segment(vc, p, light, overlay, base, z0, mid, z1, base, true, dv, false);
      segment(vc, p, light, overlay, mid, z1, tip, z2, base, true, dv, true);
   }

   private static void hips(VertexConsumer vc, Pose p, int light, int overlay, float t, float surface, float e, float dv) {
      float d = 0.6F + 2.2F * t;
      float[] base = {-3.9F - e, 7.0F - e, 3.9F + e, 12.0F + e};
      float[] mid = {-3.75F - e, 7.6F + 0.3F * t - e, 3.75F + e, 12.1F + 0.3F * t + e};
      float[] tip = {-3.25F - e, 8.4F + 0.5F * t - e, 3.25F + e, 11.8F + 0.4F * t + e};
      float z0 = surface - 0.1F;
      float z1 = surface + e + d * 0.65F;
      float z2 = surface + e + d;
      segment(vc, p, light, overlay, base, z0, mid, z1, base, false, dv, false);
      segment(vc, p, light, overlay, mid, z1, tip, z2, base, false, dv, true);
   }

   /**
    * Tapered box from rect {@code a} at depth {@code za} to rect {@code b} at {@code zb} (rects are {x0, y0, x1, y1}).
    * Corner UVs come from the body texture under {@code uvRect}; the sides use a 1 px strip just inside its edges.
    */
   private static void segment(VertexConsumer vc, Pose p, int light, int overlay, float[] a, float za, float[] b, float zb,
      float[] uvRect, boolean front, float dv, boolean cap) {
      float[][] A = corners(a, za);
      float[][] B = corners(b, zb);
      float[][] uvA = new float[4][];
      float[][] uvB = new float[4][];
      float cx = (uvRect[0] + uvRect[2]) / 2.0F;
      float cy = (uvRect[1] + uvRect[3]) / 2.0F;
      float[][] R = corners(uvRect, 0.0F);
      for (int i = 0; i < 4; i++) {
         uvA[i] = uv(R[i][0], R[i][1], front, dv);
         uvB[i] = uv(R[i][0] + Math.signum(cx - R[i][0]), R[i][1] + Math.signum(cy - R[i][1]), front, dv);
      }
      float[] center = {(a[0] + a[2] + b[0] + b[2]) / 4.0F, (a[1] + a[3] + b[1] + b[3]) / 4.0F, (za + zb) / 2.0F};
      for (int i = 0; i < 4; i++) {
         int j = (i + 1) % 4;
         quad(vc, p, light, overlay, center, A[i], uvA[i], A[j], uvA[j], B[j], uvB[j], B[i], uvB[i]);
      }
      if (cap) {
         quad(vc, p, light, overlay, center, B[0], uvA[0], B[1], uvA[1], B[2], uvA[2], B[3], uvA[3]);
      }
   }

   private static float[][] corners(float[] r, float z) {
      return new float[][]{{r[0], r[1], z}, {r[2], r[1], z}, {r[2], r[3], z}, {r[0], r[3], z}};
   }

   /** Skin UV (0-1) of the body pixel at model x, y on the front or back face. Jacket rows are 16 px lower. */
   private static float[] uv(float x, float y, boolean front, float dv) {
      x = Math.max(-3.95F, Math.min(3.95F, x));
      y = Math.max(0.05F, Math.min(11.95F, y));
      float u = front ? 20.0F + (x + 4.0F) : 32.0F + (4.0F - x);
      return new float[]{u / 64.0F, (20.0F + dv + y) / 64.0F};
   }

   /** Emits the quad facing away from {@code center}, flipping the winding if needed. Positions are in pixels. */
   private static void quad(VertexConsumer vc, Pose p, int light, int overlay, float[] center,
      float[] p0, float[] t0, float[] p1, float[] t1, float[] p2, float[] t2, float[] p3, float[] t3) {
      float ax = p2[0] - p0[0], ay = p2[1] - p0[1], az = p2[2] - p0[2];
      float bx = p3[0] - p1[0], by = p3[1] - p1[1], bz = p3[2] - p1[2];
      float nx = ay * bz - az * by;
      float ny = az * bx - ax * bz;
      float nz = ax * by - ay * bx;
      float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (len < 1.0E-6F) {
         return;
      }
      nx /= len;
      ny /= len;
      nz /= len;
      float ox = (p0[0] + p1[0] + p2[0] + p3[0]) / 4.0F - center[0];
      float oy = (p0[1] + p1[1] + p2[1] + p3[1]) / 4.0F - center[1];
      float oz = (p0[2] + p1[2] + p2[2] + p3[2]) / 4.0F - center[2];
      if (nx * ox + ny * oy + nz * oz < 0.0F) {
         v(vc, p, p3, t3, light, overlay, -nx, -ny, -nz);
         v(vc, p, p2, t2, light, overlay, -nx, -ny, -nz);
         v(vc, p, p1, t1, light, overlay, -nx, -ny, -nz);
         v(vc, p, p0, t0, light, overlay, -nx, -ny, -nz);
      } else {
         v(vc, p, p0, t0, light, overlay, nx, ny, nz);
         v(vc, p, p1, t1, light, overlay, nx, ny, nz);
         v(vc, p, p2, t2, light, overlay, nx, ny, nz);
         v(vc, p, p3, t3, light, overlay, nx, ny, nz);
      }
   }

   private static void v(VertexConsumer vc, Pose p, float[] pos, float[] uv, int light, int overlay, float nx, float ny, float nz) {
      vc.addVertex(p, pos[0] / 16.0F, pos[1] / 16.0F, pos[2] / 16.0F).setColor(-1).setUv(uv[0], uv[1]).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
   }
}
