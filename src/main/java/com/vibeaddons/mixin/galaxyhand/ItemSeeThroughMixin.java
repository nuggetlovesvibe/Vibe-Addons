package com.vibeaddons.mixin.galaxyhand;

import com.llamalad7.mixinextras.sugar.Local;
import com.vibeaddons.features.galaxyhand.GalaxySeeThrough;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Held items are normally drawn without blending. Galaxy ones that are see-through use the blended version instead. */
@Mixin(ItemFeatureRenderer.class)
public class ItemSeeThroughMixin {
   @ModifyArg(method = "prepareMainSubmit", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/feature/ItemFeatureRenderer;getVertexBuilder(Lnet/minecraft/client/renderer/rendertype/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
   private RenderType vibe$blendGalaxyItems(RenderType type, @Local(argsOnly = true) ItemFeatureRenderer.Submit submit) {
      return GalaxySeeThrough.itemType(type, submit.lightCoords(), submit.displayContext().firstPerson());
   }
}
