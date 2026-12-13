package com.vibeaddons.mixin.nametags;

import com.vibeaddons.features.nametags.NametagTweaks;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own nametag is skipped further down even when shouldShowName says yes: fill the render state in. */
@Mixin(EntityRenderer.class)
public abstract class EntityNameStateMixin {
   @Shadow
   protected abstract Component getNameTag(Entity entity);

   @Inject(method = "extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V", at = @At("RETURN"), require = 0)
   private void vibe$ownNameState(Entity entity, EntityRenderState state, float pt, double nameDist, double belowDist, CallbackInfo ci) {
      if (!NametagTweaks.showOwn(entity)) {
         return;
      }
      if (state.scoreText == null) {
         state.scoreText = entity.belowNameDisplay();
      }
      if (state.nameTag == null) {
         state.nameTag = this.getNameTag(entity);
      }
      if (state.nameTagAttachment == null) {
         state.nameTagAttachment = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getYRot(pt));
      }
   }
}
