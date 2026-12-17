package com.vibeaddons.features.catcosmetics;

import com.vibeaddons.core.ui.Palette;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/**
 * Two cat ears on top of the head. Each ear is a thin rounded wedge (fur outside, a lighter inner patch facing
 * forward) that pivots at its base, driven by {@link CatMotion}. Head model space: the head spans x -0.25..0.25,
 * y -0.5..0 (+y is down, top is -0.5), z -0.25..0.25 (front is -z); +x is the player's left.
 */
public final class CatEarsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("vibeaddons", "textures/entity/cat_fur.png");
   private static final float W = 0.105F;
   private static final float H = 0.2F;
   private static final float D = 0.018F;
   private static boolean failed;

   public CatEarsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
      if (failed || s.isInvisible) {
         return;
      }
      try {
         int rgb = CatSync.earColor(s.id);
         if (rgb < 0) {
            return;
         }
         CatConfig c = CatConfig.get();
         boolean self = CatSync.self(s.id);
         float size = self ? Math.max(0.5F, Math.min(1.5F, c.earSize)) : 1.0F;
         int outer = 0xFF000000 | rgb;
         int inner = 0xFF000000 | (self ? Palette.rgb(c.earInnerColor) : mix(rgb, 0xFFAFCB, 0.7F));
         int overlay = LivingEntityRenderer.getOverlayCoords(s, 0.0F);
         CatMotion.State st = CatMotion.get(s);
         boolean helmet = !s.headEquipment.isEmpty();
         float top = helmet ? -0.565F : -0.5F;
         float x = helmet ? 0.18F : 0.165F;
         pose.pushPose();
         this.getParentModel().head.translateAndRotate(pose);
         for (int e = 0; e < 2; e++) {
            float o = e == 0 ? 1.0F : -1.0F;
            pose.pushPose();
            pose.translate(o * x, top + 0.01F, 0.03F);
            // The base sits still on the head at its rest angle; only the upper part of the ear bends.
            pose.mulPose(new Quaternionf().rotateZ(o * 0.14F).rotateX(-0.08F).rotateY(o * -0.3F));
            pose.scale(size, size, size);
            final float fo = o;
            final float back = st.back + st.twitch[e] * 0.9F;
            final float lean = o * st.spread + st.side;
            final float twist = o * st.twitch[e] * 0.6F;
            nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (p, vc) -> ear(vc, p, light, overlay, fo, outer, inner, back, lean, twist));
            pose.popPose();
         }
         pose.popPose();
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Cat Ears disabled after error", t);
      }
   }

   static int mix(int a, int b, float t) {
      int r = Math.round((a >> 16 & 255) * (1.0F - t) + (b >> 16 & 255) * t);
      int g = Math.round((a >> 8 & 255) * (1.0F - t) + (b >> 8 & 255) * t);
      int bl = Math.round((a & 255) * (1.0F - t) + (b & 255) * t);
      return r << 16 | g << 8 | bl;
   }

   private static final int ROWS = 6;

   /** Left (-o side) edge of the outline at height t (0 = base, 1 = tip), in units of W. */
   private static float leftX(float t) {
      return -1.0F + 1.22F * t;
   }

   /** Right (outer) edge: bulges out a little below the middle, then runs to the tip. */
   private static float rightX(float t) {
      return t < 0.48F ? 1.0F - 0.28F * (t / 0.48F) : 0.72F - 0.5F * ((t - 0.48F) / 0.52F);
   }

   /**
    * Builds the ear as stacked rows. Each row is bent about the base by (back, lean, twist) times w(t), which is 0 at
    * the base and 1 at the tip, so the base stays put on the head and the tip does the moving.
    */
   private static void ear(VertexConsumer vc, Pose p, int light, int overlay, float o, int outer, int inner, float back, float lean, float twist) {
      Quaternionf[] rot = new Quaternionf[ROWS + 1];
      for (int r = 0; r <= ROWS; r++) {
         float t = r / (float)ROWS;
         float w = t < 0.3F ? 0.0F : (float)Math.pow((t - 0.3F) / 0.7F, 1.3);
         rot[r] = new Quaternionf().rotateZ(lean * w).rotateX(-back * w).rotateY(twist * w);
      }
      Vector3f q = new Vector3f();
      Vector3f n = new Vector3f();
      for (int r = 0; r < ROWS; r++) {
         float t0 = r / (float)ROWS;
         float t1 = (r + 1) / (float)ROWS;
         float l0 = leftX(t0) * W * o;
         float r0 = rightX(t0) * W * o;
         float l1 = leftX(t1) * W * o;
         float r1 = rightX(t1) * W * o;
         float y0 = -t0 * H;
         float y1 = -t1 * H;
         for (int side = -1; side <= 1; side += 2) {
            float z = side * D;
            pv(vc, p, rot[r], q, n, l0, y0, z, 0.0F, t0, outer, light, overlay, 0.0F, 0.0F, side);
            pv(vc, p, rot[r], q, n, r0, y0, z, 1.0F, t0, outer, light, overlay, 0.0F, 0.0F, side);
            pv(vc, p, rot[r + 1], q, n, r1, y1, z, 1.0F, t1, outer, light, overlay, 0.0F, 0.0F, side);
            pv(vc, p, rot[r + 1], q, n, l1, y1, z, 0.0F, t1, outer, light, overlay, 0.0F, 0.0F, side);
         }
         // Side edges.
         edge(vc, p, rot, r, q, n, l0, y0, l1, y1, -o, outer, light, overlay);
         edge(vc, p, rot, r, q, n, r0, y0, r1, y1, o, outer, light, overlay);
         // Inner patch on the front, from just above the base to 80% of the height.
         float i0 = 0.06F + 0.74F * t0;
         float i1 = 0.06F + 0.74F * t1;
         float c0 = (leftX(i0) + rightX(i0)) * 0.5F;
         float c1 = (leftX(i1) + rightX(i1)) * 0.5F;
         float hw0 = (rightX(i0) - leftX(i0)) * 0.5F * 0.6F * (1.0F - t0 * 0.2F);
         float hw1 = (rightX(i1) - leftX(i1)) * 0.5F * 0.6F * (1.0F - t1 * 0.2F);
         float z = -D - 0.003F;
         pv(vc, p, lerpRot(rot, i0), q, n, (c0 - hw0) * W * o, -i0 * H, z, 0.2F, i0, inner, light, overlay, 0.0F, 0.0F, -1.0F);
         pv(vc, p, lerpRot(rot, i0), q, n, (c0 + hw0) * W * o, -i0 * H, z, 0.8F, i0, inner, light, overlay, 0.0F, 0.0F, -1.0F);
         pv(vc, p, lerpRot(rot, i1), q, n, (c1 + hw1) * W * o, -i1 * H, z, 0.8F, i1, inner, light, overlay, 0.0F, 0.0F, -1.0F);
         pv(vc, p, lerpRot(rot, i1), q, n, (c1 - hw1) * W * o, -i1 * H, z, 0.2F, i1, inner, light, overlay, 0.0F, 0.0F, -1.0F);
      }
   }

   /** Rotation for a height t between rows. */
   private static Quaternionf lerpRot(Quaternionf[] rot, float t) {
      float f = t * ROWS;
      int r = Math.min(ROWS - 1, (int)f);
      return rot[r].slerp(rot[r + 1], f - r, new Quaternionf());
   }

   private static void edge(VertexConsumer vc, Pose p, Quaternionf[] rot, int r, Vector3f q, Vector3f n, float x0, float y0, float x1, float y1,
      float out, int color, int light, int overlay) {
      float ex = x1 - x0;
      float ey = y1 - y0;
      float len = (float)Math.sqrt(ex * ex + ey * ey);
      float nx = Math.abs(ey) / len * out;
      float ny = -Math.abs(ex) / len;
      pv(vc, p, rot[r], q, n, x0, y0, -D, 0.0F, 0.0F, color, light, overlay, nx, ny, 0.0F);
      pv(vc, p, rot[r + 1], q, n, x1, y1, -D, 1.0F, 0.0F, color, light, overlay, nx, ny, 0.0F);
      pv(vc, p, rot[r + 1], q, n, x1, y1, D, 1.0F, 0.1F, color, light, overlay, nx, ny, 0.0F);
      pv(vc, p, rot[r], q, n, x0, y0, D, 0.0F, 0.1F, color, light, overlay, nx, ny, 0.0F);
   }

   /** One vertex, bent by its row's rotation (about the ear's base). */
   private static void pv(VertexConsumer vc, Pose p, Quaternionf rot, Vector3f q, Vector3f n, float x, float y, float z, float u, float v,
      int color, int light, int overlay, float nx, float ny, float nz) {
      rot.transform(q.set(x, y, z));
      rot.transform(n.set(nx, ny, nz));
      v(vc, p, q.x, q.y, q.z, u, v, color, light, overlay, n.x, n.y, n.z);
   }

   static void v(VertexConsumer vc, Pose p, float x, float y, float z, float u, float v, int color, int light, int overlay, float nx, float ny, float nz) {
      vc.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
   }
}
