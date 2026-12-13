package com.vibeaddons.mixin.packdisabler;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.packdisabler.PackDisabler;
import net.minecraft.client.renderer.special.PlayerHeadSpecialRenderer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Pack Disabler: items that used to be skulls get their head texture back. */
@Mixin(PlayerHeadSpecialRenderer.class)
public abstract class PlayerHeadSpecialRendererMixin {
   @WrapOperation(method = "extractArgument(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/client/renderer/PlayerSkinRenderCache$RenderInfo;",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"), require = 0)
   private Object vibeaddons$skullTexture(ItemStack stack, DataComponentType<?> type, Operation<Object> original) {
      Object value = original.call(stack, type);
      if (type == DataComponents.PROFILE) {
         return PackDisabler.profile(stack, (ResolvableProfile)value);
      }
      return value;
   }
}
