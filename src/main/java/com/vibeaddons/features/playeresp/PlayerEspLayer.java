package com.vibeaddons.features.playeresp;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import org.slf4j.LoggerFactory;

public final class PlayerEspLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   private static boolean failed;
   private static final int ALPHA = 160;

   public PlayerEspLayer(RenderLayerParent<AvatarRenderState, PlayerModel> var1) {
      super(var1);
   }

   public void submit(PoseStack var1, SubmitNodeCollector var2, int var3, AvatarRenderState var4, float var5, float var6) {
      if (!failed) {
         try {
            Minecraft var7 = Minecraft.getInstance();
            if (var7.level == null) {
               return;
            }

            Entity var8 = var7.level.getEntity(var4.id);
            if (var8 == null || !PlayerEspConfig.get().modelFill || !PlayerEspFeature.shouldOutline(var8)) {
               return;
            }

            PlayerModel var9 = (PlayerModel)this.getParentModel();
            long var10 = System.currentTimeMillis();
            part(var1, var2, var9.head, -4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, 0.0, var10);
            part(var1, var2, var9.body, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, 0.25, var10);
            part(var1, var2, var9.rightArm, -3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, 0.35, var10);
            part(var1, var2, var9.leftArm, -1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, 0.35, var10);
            part(var1, var2, var9.rightLeg, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, 0.6, var10);
            part(var1, var2, var9.leftLeg, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, 0.6, var10);
         } catch (Throwable var12) {
            failed = true;
            LoggerFactory.getLogger("vibeaddons").error("Player ESP fill disabled after error", var12);
         }
      }
   }

   private static void part(
      PoseStack var0, SubmitNodeCollector var1, ModelPart var2, float var3, float var4, float var5, float var6, float var7, float var8, double var9, long var11
   ) {
      var0.pushPose();
      var2.translateAndRotate(var0);
      float var13 = (var3 - 0.3F) / 16.0F;
      float var14 = (var4 - 0.3F) / 16.0F;
      float var15 = (var5 - 0.3F) / 16.0F;
      float var16 = (var3 + var6 + 0.3F) / 16.0F;
      float var17 = (var4 + var7 + 0.3F) / 16.0F;
      float var18 = (var5 + var8 + 0.3F) / 16.0F;
      int var19 = PlayerEspFeature.colourAt(var11, var9) | -1610612736;
      int var20 = PlayerEspFeature.colourAt(var11, var9 + 0.3) | -1610612736;
      var1.submitCustomGeometry(
         //#if MC >= 26.3
         //$$ var0, com.vibeaddons.core.render.WorldBoxes.QUADS_XRAY, (var8x, var9x) -> box(var8x, var9x, var13, var14, var15, var16, var17, var18, var19, var20)
         //#else
         var0, RenderTypes.textBackgroundSeeThrough(), (var8x, var9x) -> box(var8x, var9x, var13, var14, var15, var16, var17, var18, var19, var20)
         //#endif
      );
      var0.popPose();
   }

   private static void box(Pose var0, VertexConsumer var1, float var2, float var3, float var4, float var5, float var6, float var7, int var8, int var9) {
      q(var0, var1, var2, var3, var4, var5, var3, var4, var5, var6, var4, var2, var6, var4, var8, var8, var9, var9);
      q(var0, var1, var5, var3, var7, var2, var3, var7, var2, var6, var7, var5, var6, var7, var8, var8, var9, var9);
      q(var0, var1, var2, var3, var7, var2, var3, var4, var2, var6, var4, var2, var6, var7, var8, var8, var9, var9);
      q(var0, var1, var5, var3, var4, var5, var3, var7, var5, var6, var7, var5, var6, var4, var8, var8, var9, var9);
      q(var0, var1, var2, var3, var7, var5, var3, var7, var5, var3, var4, var2, var3, var4, var8, var8, var8, var8);
      q(var0, var1, var2, var6, var4, var5, var6, var4, var5, var6, var7, var2, var6, var7, var9, var9, var9, var9);
   }

   private static void q(
      Pose var0,
      VertexConsumer var1,
      float var2,
      float var3,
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
      int var14,
      int var15,
      int var16,
      int var17
   ) {
      var1.addVertex(var0, var2, var3, var4).setColor(var14);
      var1.addVertex(var0, var5, var6, var7).setColor(var15);
      var1.addVertex(var0, var8, var9, var10).setColor(var16);
      var1.addVertex(var0, var11, var12, var13).setColor(var17);
   }
}
