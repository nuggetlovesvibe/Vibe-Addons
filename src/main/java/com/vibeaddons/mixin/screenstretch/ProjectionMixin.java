package com.vibeaddons.mixin.screenstretch;

import com.vibeaddons.features.screenstretch.ScreenStretch;
import net.minecraft.client.renderer.Projection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Screen Stretch: builds 3D projections (world and hand) at the chosen aspect ratio, filling the window. */
@Mixin(Projection.class)
public abstract class ProjectionMixin {
   @Unique
   private boolean vibe$inner;

   @Shadow
   public abstract void setupPerspective(float zNear, float zFar, float fov, float width, float height);

   @Inject(method = "setupPerspective", at = @At("HEAD"), cancellable = true)
   private void vibe$stretch(float zNear, float zFar, float fov, float width, float height, CallbackInfo ci) {
      if (this.vibe$inner || height <= 0) {
         return;
      }
      float aspect = ScreenStretch.aspect();
      if (aspect <= 0 || Math.abs(width - height * aspect) < 0.5F) {
         return;
      }
      this.vibe$inner = true;
      try {
         this.setupPerspective(zNear, zFar, fov, height * aspect, height);
      } finally {
         this.vibe$inner = false;
      }
      ci.cancel();
   }
}
