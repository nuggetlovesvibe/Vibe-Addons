// Minecraft 26.3 version: first-person hands moved to FirstPersonHandsAndItemsRenderer, and the light value
// now reaches each hand through submitArmWithItem instead of submitHandsWithItems.
package com.vibeaddons.mixin.galaxyhand;

import com.llamalad7.mixinextras.sugar.Local;
import com.vibeaddons.features.galaxyhand.GalaxyHandFeature;
import com.vibeaddons.features.galaxyhand.GalaxyTag;
import com.vibeaddons.features.galaxyhand.GalaxyWhitelist;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class ItemInHandRendererMixin {
   @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true)
   private int galaxyhand$tagHandLight(int packedLight) {
      return GalaxyHandFeature.INSTANCE.isEnabled() ? GalaxyTag.tag(packedLight) : packedLight;
   }

   @ModifyArg(
      method = "submitArmWithItem",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"),
      index = 2
   )
   private int galaxyhand$tagItem(int packedLight, @Local(argsOnly = true) ItemStack stack) {
      return GalaxyWhitelist.isWhitelisted(stack) ? GalaxyTag.untag(packedLight) : GalaxyTag.item(packedLight);
   }
}
