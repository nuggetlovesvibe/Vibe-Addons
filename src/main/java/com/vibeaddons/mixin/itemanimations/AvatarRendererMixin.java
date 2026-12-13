// Ported from quoi! 1.6.0 (Item Animations by Kyleen; quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0.
package com.vibeaddons.mixin.itemanimations;

import com.vibeaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {
   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
   private void vibe$thirdPersonSwing(Avatar avatar, AvatarRenderState state, float pt, CallbackInfo ci) {
      //#if MC >= 26.3
      //$$ InteractionHand hand = state.currentSwing != null ? state.currentSwing.hand() : InteractionHand.MAIN_HAND;
      //$$ if (!ItemAnimations.isMap(avatar.getItemInHand(hand))) {
      //$$    state.swingAnimation = ItemAnimations.thirdPersonSwing(state.swingAnimation, state.id);
      //$$ }
      //#else
      InteractionHand hand = avatar.swingingArm != null ? avatar.swingingArm : InteractionHand.MAIN_HAND;
      if (!ItemAnimations.isMap(avatar.getItemInHand(hand))) {
         state.attackTime = ItemAnimations.thirdPersonSwing(state.attackTime, state.id);
      }
      //#endif
   }

   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
   private void vibe$swordBlockPose(Avatar avatar, AvatarRenderState state, float pt, CallbackInfo ci) {
      if (avatar == Minecraft.getInstance().player && ItemAnimations.swordBlockingThirdPerson()) {
         if (state.mainArm == HumanoidArm.RIGHT) {
            state.rightArmPose = HumanoidModel.ArmPose.BLOCK;
         } else {
            state.leftArmPose = HumanoidModel.ArmPose.BLOCK;
         }
      }
   }
}
