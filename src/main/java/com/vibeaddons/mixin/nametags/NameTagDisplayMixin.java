package com.vibeaddons.mixin.nametags;

import com.vibeaddons.features.compactdamage.CompactDamage;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Render-time name tag text: features change what is drawn, never the entity's real name (which detection reads). */
@Mixin(EntityRenderer.class)
public abstract class NameTagDisplayMixin {
   @Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true, require = 0)
   private void vibe$displayName(Entity entity, CallbackInfoReturnable<Component> cir) {
      Component c = CompactDamage.display(entity);
      if (c != null) {
         cir.setReturnValue(c);
      }
   }
}
