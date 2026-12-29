package com.vibeaddons.mixin.galaxyhand;

import com.vibeaddons.features.galaxyhand.GalaxyHandFeature;
import com.vibeaddons.features.galaxyhand.GalaxyTag;
import com.vibeaddons.features.galaxyhand.GalaxyWhitelist;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({ItemInHandRenderer.class})
public class ItemInHandRendererMixin {
   @ModifyVariable(
      method = {"submitHandsWithItems"},
      at = {@At("HEAD")},
      argsOnly = true
   )
   private int galaxyhand$tagHandLight(int packedLight) {
      return GalaxyHandFeature.INSTANCE.isEnabled() ? GalaxyTag.tag(packedLight) : packedLight;
   }

   @ModifyVariable(
      method = {"renderItem"},
      at = {@At("HEAD")},
      argsOnly = true
   )
   private int galaxyhand$tagItem(int packedLight, @Local(argsOnly = true) ItemStack stack) {
      return GalaxyWhitelist.isWhitelisted(stack) ? GalaxyTag.untag(packedLight) : GalaxyTag.item(packedLight);
   }
}
