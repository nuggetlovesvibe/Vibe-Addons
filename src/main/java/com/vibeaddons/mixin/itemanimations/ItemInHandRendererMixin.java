// Ported from quoi! 1.6.0 (Item Animations by Kyleen; quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0.
package com.vibeaddons.mixin.itemanimations;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.vibeaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
   @ModifyArg(method = "submitHandsWithItems", at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;"), index = 0, require = 2)
   private float vibe$handMovement(float angle) {
      return ItemAnimations.disableHandMovement() ? 0.0F : angle;
   }

   @WrapOperation(method = "submitHandsWithItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getAttackAnim(F)F"))
   private float vibe$swing(LocalPlayer player, float pt, Operation<Float> original) {
      if (!ItemAnimations.active()) {
         return original.call(player, pt);
      }
      InteractionHand hand = player.swingingArm != null ? player.swingingArm : InteractionHand.MAIN_HAND;
      if (ItemAnimations.isMap(player.getItemInHand(hand))) {
         return original.call(player, pt);
      }
      return ItemAnimations.swingAnimation(pt);
   }

   @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
   private void vibe$reequip(ItemStack current, ItemStack next, CallbackInfoReturnable<Boolean> cir) {
      if (!ItemAnimations.isMap(current) && !ItemAnimations.isMap(next) && ItemAnimations.disableReequip()) {
         cir.setReturnValue(true);
      }
   }

   @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
   private float vibe$bob(LocalPlayer player, float pt, Operation<Float> original) {
      if (ItemAnimations.isMap(player.getMainHandItem())) {
         return original.call(player, pt);
      }
      if (ItemAnimations.disableReequip() || ItemAnimations.disableSwingBob()) {
         return 1.0F;
      }
      return original.call(player, pt);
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

   @Inject(method = "renderItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
   private void vibe$scale(LivingEntity entity, ItemStack stack, ItemDisplayContext ctx, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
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

   @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
   private void vibe$swordBlock(ItemInHandRenderer self, PoseStack pose, HumanoidArm arm, float f, Operation<Void> original, @Local(argsOnly = true) InteractionHand hand) {
      original.call(self, pose, arm, f);
      if (ItemAnimations.swordBlocking(hand)) {
         ItemAnimations.applySwordBlock(pose, arm);
      }
   }
}
