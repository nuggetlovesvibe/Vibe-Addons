// Ported from quoi! 1.6.0 (Item Animations by Kyleen; quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0.
// Minecraft 26.3 version: first-person hands moved to FirstPersonHandsAndItemsRenderer.
package com.vibeaddons.mixin.itemanimations;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vibeaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class ItemInHandRendererMixin {
   @ModifyArg(method = "submitHandsWithItems", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V"), index = 1, require = 2)
   private float vibe$handMovement(float angle) {
      return ItemAnimations.disableHandMovement() ? 0.0F : angle;
   }

   @WrapOperation(method = "submitHandsWithItems", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;swingAnimation:F"))
   private float vibe$swing(AvatarRenderState avatar, Operation<Float> original, @Local(argsOnly = true) float pt, @Local(argsOnly = true) FirstPersonHandsAndItemsRenderState state) {
      if (!ItemAnimations.active()) {
         return original.call(avatar);
      }
      LocalPlayer player = Minecraft.getInstance().player;
      InteractionHand hand = state.attackHand != null ? state.attackHand : InteractionHand.MAIN_HAND;
      if (player == null || ItemAnimations.isMap(player.getItemInHand(hand))) {
         return original.call(avatar);
      }
      return ItemAnimations.swingAnimation(pt);
   }

   @Inject(method = "applyItemArmTransform", at = @At("HEAD"), cancellable = true)
   private void vibe$equipOffset(PoseStack pose, HumanoidArm arm, float f, CallbackInfo ci) {
      if (ItemAnimations.disableReequip(arm)) {
         int i = arm == HumanoidArm.RIGHT ? 1 : -1;
         pose.translate(i * 0.56F, -0.52F, -0.72F);
         ci.cancel();
      }
   }

   @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
   private void vibe$transform(CallbackInfo ci, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) PoseStack pose) {
      if (!stack.isEmpty() && !ItemAnimations.isMap(stack)) {
         ItemAnimations.applyTransformations(pose);
      }
   }

   @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
   private void vibe$scale(CallbackInfo ci, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) PoseStack pose) {
      ItemAnimations.applyScale(pose, stack);
   }

   @ModifyVariable(method = "renderPlayerArm", at = @At("STORE"), ordinal = 4)
   private float vibe$swingTrans1(float f, @Local(argsOnly = true) HumanoidArm arm) {
      return ItemAnimations.disableSwingTranslation(arm) ? 0.0F : f;
   }

   @ModifyVariable(method = "renderPlayerArm", at = @At("STORE"), ordinal = 5)
   private float vibe$swingTrans2(float f, @Local(argsOnly = true) HumanoidArm arm) {
      return ItemAnimations.disableSwingTranslation(arm) ? 0.0F : f;
   }

   @ModifyVariable(method = "renderPlayerArm", at = @At("STORE"), ordinal = 6)
   private float vibe$swingTrans3(float f, @Local(argsOnly = true) HumanoidArm arm) {
      return ItemAnimations.disableSwingTranslation(arm) ? 0.0F : f;
   }

   @WrapOperation(method = "swingArm", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
   private void vibe$swingTrans(PoseStack pose, float x, float y, float z, Operation<Void> original, @Local(argsOnly = true) HumanoidArm arm) {
      if (!ItemAnimations.disableSwingTranslation(arm)) {
         original.call(pose, x, y, z);
      }
   }

   @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
   private void vibe$swordBlock(FirstPersonHandsAndItemsRenderer self, PoseStack pose, HumanoidArm arm, float f, Operation<Void> original, @Local(argsOnly = true) InteractionHand hand) {
      original.call(self, pose, arm, f);
      if (ItemAnimations.swordBlocking(hand)) {
         ItemAnimations.applySwordBlock(pose, arm);
      }
   }
}
