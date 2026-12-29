package com.vibeaddons.mixin.galaxyhand;

import com.vibeaddons.features.galaxyhand.GalaxyHandFeature;
import com.vibeaddons.features.galaxyhand.GalaxySync;
import com.vibeaddons.features.galaxyhand.GalaxyTag;
import com.vibeaddons.features.galaxyhand.GalaxyWhitelist;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({ItemInHandLayer.class})
public class ItemInHandLayerMixin {
   @ModifyVariable(
      method = {"submitArmWithItem"},
      at = {@At("HEAD")},
      argsOnly = true
   )
   private int galaxyhand$tagOwnHeldItem(int packedLight, @Local(argsOnly = true) ArmedEntityRenderState state, @Local(argsOnly = true) ItemStack stack) {
      if (!(state instanceof AvatarRenderState avatar)) {
         return packedLight;
      }
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && avatar.id == player.getId()) {
         return GalaxyHandFeature.INSTANCE.isEnabled() && !GalaxyWhitelist.isWhitelisted(stack) ? GalaxyTag.item(GalaxyTag.tag(packedLight)) : packedLight;
      }
      return GalaxySync.tagFor(avatar.id, false, packedLight);
   }
}
