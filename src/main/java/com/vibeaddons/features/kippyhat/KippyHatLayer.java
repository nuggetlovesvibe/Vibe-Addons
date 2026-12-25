package com.vibeaddons.features.kippyhat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

public final class KippyHatLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("vibeaddons", "textures/entity/kippy_hat.png");
   private static boolean failed;

   public KippyHatLayer(RenderLayerParent<AvatarRenderState, PlayerModel> var1) {
      super(var1);
   }

   public void submit(PoseStack var1, SubmitNodeCollector var2, int var3, AvatarRenderState var4, float var5, float var6) {
      if (!failed && !var4.isInvisible) {
         try {
            Minecraft var7 = Minecraft.getInstance();
            if (var7.player == null) {
               return;
            }
            boolean self = var4.id == var7.player.getId();
            if (self ? !KippyHatFeature.INSTANCE.isEnabled() || com.vibeaddons.features.hats.Hats.INSTANCE.isEnabled() : !com.vibeaddons.core.CosmeticFlags.has(var4.id, com.vibeaddons.core.CosmeticFlags.KIPPY_HAT)) {
               return;
            }

            var1.pushPose();
            this.getParentModel().head.translateAndRotate(var1);
            var2.submitCustomGeometry(var1, RenderTypes.entityCutout(TEXTURE), (var1x, var2x) -> drawHat(var1x, var2x, var3));
            var1.popPose();
         } catch (Throwable var8) {
            failed = true;
            LoggerFactory.getLogger("vibeaddons").error("Kippy Hat disabled after error", var8);
         }
      }
   }

   private static void drawHat(Pose var0, VertexConsumer var1, int var2) {
      float var3 = 0.52F;
      float var4 = (float)Math.sqrt(var3 * var3 + 0.4096F);
      float var5 = -0.64F / var4;
      float var6 = var3 / var4;
      byte var7 = -1;
      int var8 = -6517640;

      for (int var9 = 0; var9 < 48; var9++) {
         double var10 = (Math.PI * 2) * var9 / 48.0;
         double var12 = (Math.PI * 2) * (var9 + 1) / 48.0;
         float var14 = (float)Math.cos(var10);
         float var15 = (float)Math.sin(var10);
         float var16 = (float)Math.cos(var12);
         float var17 = (float)Math.sin(var12);
         float var18 = var9 / 48.0F;
         float var19 = (var9 + 1) / 48.0F;
         float var20 = var14 * 0.64F;
         float var21 = var15 * 0.64F;
         float var22 = var16 * 0.64F;
         float var23 = var17 * 0.64F;
         float var24 = var14 * 0.66499996F;
         float var25 = var15 * 0.66499996F;
         float var26 = var16 * 0.66499996F;
         float var27 = var17 * 0.66499996F;
         float var28 = (var14 + var16) / 2.0F;
         float var29 = (var15 + var17) / 2.0F;
         v(var1, var0, 0.0F, -0.88F, 0.0F, (var18 + var19) / 2.0F, 0.0F, var2, var28 * var6, var5, var29 * var6, var7);
         v(var1, var0, var20, -0.36F, var21, var18, 0.8046875F, var2, var28 * var6, var5, var29 * var6, var7);
         v(var1, var0, var22, -0.36F, var23, var19, 0.8046875F, var2, var28 * var6, var5, var29 * var6, var7);
         v(var1, var0, 0.0F, -0.88F, 0.0F, (var18 + var19) / 2.0F, 0.0F, var2, var28 * var6, var5, var29 * var6, var7);
         v(var1, var0, 0.0F, -0.874F, 0.0F, (var18 + var19) / 2.0F, 0.0F, var2, -var28 * var6, -var5, -var29 * var6, var8);
         v(var1, var0, var22, -0.354F, var23, var19, 0.8046875F, var2, -var28 * var6, -var5, -var29 * var6, var8);
         v(var1, var0, var20, -0.354F, var21, var18, 0.8046875F, var2, -var28 * var6, -var5, -var29 * var6, var8);
         v(var1, var0, 0.0F, -0.874F, 0.0F, (var18 + var19) / 2.0F, 0.0F, var2, -var28 * var6, -var5, -var29 * var6, var8);
         float var30 = -0.38500002F;
         float var31 = -0.335F;
         quad(
            var1,
            var0,
            var2,
            var7,
            var20,
            var30,
            var21,
            var24,
            var30 + 0.010000001F,
            var25,
            var26,
            var30 + 0.010000001F,
            var27,
            var22,
            var30,
            var23,
            var18,
            var19,
            0.8125F,
            0.9609375F,
            var28 * 0.4F,
            -0.9F,
            var29 * 0.4F
         );
         quad(
            var1,
            var0,
            var2,
            var7,
            var24,
            var30 + 0.010000001F,
            var25,
            var24,
            var31,
            var25,
            var26,
            var31,
            var27,
            var26,
            var30 + 0.010000001F,
            var27,
            var18,
            var19,
            0.8125F,
            0.9609375F,
            var28,
            0.0F,
            var29
         );
         quad(
            var1,
            var0,
            var2,
            var8,
            var24,
            var31,
            var25,
            var20,
            var31,
            var21,
            var22,
            var31,
            var23,
            var26,
            var31,
            var27,
            var18,
            var19,
            0.8125F,
            0.9609375F,
            0.0F,
            1.0F,
            0.0F
         );
      }

      cord(var1, var0, var2, -0.26F, -0.34F, 0.02F, -0.05F, 0.04F, -0.16F);
      cord(var1, var0, var2, 0.26F, -0.34F, 0.02F, 0.05F, 0.04F, -0.16F);
   }

   private static void cord(VertexConsumer var0, Pose var1, int var2, float var3, float var4, float var5, float var6, float var7, float var8) {
      float var9 = 0.008F;
      byte var10 = -1;
      float var11 = var3 < 0.0F ? -1.0F : 1.0F;
      quad(
         var0,
         var1,
         var2,
         var10,
         var3 - var9,
         var4,
         var5,
         var6 - var9,
         var7,
         var8,
         var6 + var9,
         var7,
         var8,
         var3 + var9,
         var4,
         var5,
         0.0F,
         0.01F,
         0.97265625F,
         0.99609375F,
         0.0F,
         0.0F,
         -1.0F
      );
      quad(
         var0,
         var1,
         var2,
         var10,
         var3,
         var4,
         var5 - var9,
         var6,
         var7,
         var8 - var9,
         var6,
         var7,
         var8 + var9,
         var3,
         var4,
         var5 + var9,
         0.0F,
         0.01F,
         0.97265625F,
         0.99609375F,
         var11,
         0.0F,
         0.0F
      );
   }

   private static void quad(
      VertexConsumer var0,
      Pose var1,
      int var2,
      int var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      float var15,
      float var16,
      float var17,
      float var18,
      float var19,
      float var20,
      float var21,
      float var22
   ) {
      v(var0, var1, var4, var5, var6, var16, var18, var2, var20, var21, var22, var3);
      v(var0, var1, var7, var8, var9, var16, var19, var2, var20, var21, var22, var3);
      v(var0, var1, var10, var11, var12, var17, var19, var2, var20, var21, var22, var3);
      v(var0, var1, var13, var14, var15, var17, var18, var2, var20, var21, var22, var3);
   }

   private static void v(
      VertexConsumer var0, Pose var1, float var2, float var3, float var4, float var5, float var6, int var7, float var8, float var9, float var10, int var11
   ) {
      var0.addVertex(var1, var2, var3, var4)
         .setColor(var11)
         .setUv(var5, var6)
         .setOverlay(OverlayTexture.NO_OVERLAY)
         .setLight(var7)
         .setNormal(var1, var8, var9, var10);
   }
}
