package com.vibeaddons.features.hats;

import com.mojang.blaze3d.vertex.PoseStack;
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

/** Draws a player's {@link HatModels hat} on their head. */
public final class HatLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("vibeaddons", "textures/entity/hat.png");
   private static final int FULL_BRIGHT = 0xF000F0;
   /** Corner numbers of each face: bit 0 = x1, bit 1 = y1, bit 2 = z1. */
   private static final int[][] FACES = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}};
   private static final float[][] NORMALS = {{0, 0, -1}, {0, 0, 1}, {0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}};
   private static boolean failed;

   public HatLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState s, float yRot, float xRot) {
      if (failed || s.isInvisible) {
         return;
      }
      try {
         int look = Hats.look(s.id);
         if (look < 0) {
            return;
         }
         int hat = look >> 24;
         int color = look & 0xFFFFFF;
         boolean self = Hats.self(s.id);
         float size = self ? Hats.Config.get().size : 1.0F;
         float lift = (self ? Hats.Config.get().height : 0.0F) + (s.headEquipment.isEmpty() ? 0.0F : 0.6F);
         float time = (System.currentTimeMillis() % 3600000L) / 1000.0F + s.id % 7;
         int overlay = LivingEntityRenderer.getOverlayCoords(s, 0.0F);
         pose.pushPose();
         this.getParentModel().head.translateAndRotate(pose);
         // To the top of the head, in pixels, with y pointing up.
         pose.translate(0.0F, -(8.5F + lift) / 16.0F, 0.0F);
         pose.scale(size / 16.0F, size / 16.0F, size / 16.0F);
         nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (p, vc) -> draw(vc, p, HatModels.get(hat), color, light, overlay, time));
         pose.popPose();
      } catch (Throwable t) {
         failed = true;
         LoggerFactory.getLogger("vibeaddons").error("Hats disabled after error", t);
      }
   }

   private static void draw(VertexConsumer vc, PoseStack.Pose p, HatModels.Part[] parts, int color, int light, int overlay, float time) {
      Quaternionf spin = new Quaternionf().rotateY(time * 9.0F % (float)(Math.PI * 2.0));
      float bob = (float)Math.sin(time * 2.2F) * 0.5F;
      float squish = 1.0F + (float)Math.sin(time * 3.4F) * 0.07F;
      Vector3f[] c = new Vector3f[8];
      for (int i = 0; i < 8; i++) {
         c[i] = new Vector3f();
      }
      Vector3f n = new Vector3f();
      for (HatModels.Part b : parts) {
         int anim = b.anim();
         for (int i = 0; i < 8; i++) {
            Vector3f v = c[i].set((i & 1) == 0 ? b.x0() : b.x1(), (i & 2) == 0 ? b.y0() : b.y1(), (i & 4) == 0 ? b.z0() : b.z1());
            if (b.rot() != null) {
               v.sub(b.pivot()).rotate(b.rot()).add(b.pivot());
            }
            if (anim == HatModels.SPIN) {
               v.rotate(spin);
            } else if (anim == HatModels.BOB) {
               v.y += bob;
            } else if (anim == HatModels.SQUISH) {
               v.y *= squish;
               v.x /= squish;
               v.z /= squish;
            }
         }
         int rgb = 0xFF000000 | shade(b.color(), color);
         int l = b.glow() ? FULL_BRIGHT : light;
         float w = b.x1() - b.x0();
         float h = b.y1() - b.y0();
         float d = b.z1() - b.z0();
         for (int f = 0; f < 6; f++) {
            n.set(NORMALS[f][0], NORMALS[f][1], NORMALS[f][2]);
            if (b.rot() != null) {
               n.rotate(b.rot());
            }
            if (anim == HatModels.SPIN) {
               n.rotate(spin);
            }
            // One texture pixel per model pixel.
            float u = Math.min(1.0F, (f < 4 ? w : d) / 16.0F);
            float v = Math.min(1.0F, (f == 2 || f == 3 ? d : h) / 16.0F);
            int[] face = FACES[f];
            for (int k = 0; k < 4; k++) {
               Vector3f q = c[face[k]];
               // y is up here and down in the model, which also turns the faces the right way round.
               vc.addVertex(p, q.x, -q.y, q.z).setColor(rgb).setUv(k == 0 || k == 3 ? 0.0F : u, k < 2 ? 0.0F : v).setOverlay(overlay).setLight(l).setNormal(p, n.x, -n.y, n.z);
            }
         }
      }
   }

   private static int shade(int color, int main) {
      return switch (color) {
         case HatModels.MAIN -> main;
         case HatModels.DARK -> scale(main, 0.72F);
         case HatModels.LIGHT -> scale(main, 1.25F);
         default -> color;
      };
   }

   private static int scale(int rgb, float f) {
      int r = Math.min(255, Math.round((rgb >> 16 & 255) * f));
      int g = Math.min(255, Math.round((rgb >> 8 & 255) * f));
      int b = Math.min(255, Math.round((rgb & 255) * f));
      return r << 16 | g << 8 | b;
   }
}
