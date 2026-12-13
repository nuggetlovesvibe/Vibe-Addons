package com.vibeaddons.mixin.packdisabler;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.packdisabler.PackDisabler;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Pack Disabler: SkyBlock items keep their classic vanilla model. */
@Mixin(ItemModelResolver.class)
public abstract class ItemModelResolverMixin {
   @WrapOperation(method = "appendItemLayers", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"), require = 0)
   private Object vibeaddons$classicModel(ItemStack stack, DataComponentType<?> type, Operation<Object> original) {
      Object value = original.call(stack, type);
      if (type == DataComponents.ITEM_MODEL && value instanceof Identifier id) {
         return PackDisabler.model(stack, id);
      }
      return value;
   }
}
