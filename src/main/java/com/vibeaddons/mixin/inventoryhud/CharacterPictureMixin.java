package com.vibeaddons.mixin.inventoryhud;

import com.vibeaddons.features.inventoryhud.InventoryHud;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Inventory HUD: the 3D character is redrawn 30 times a second instead of every frame; in between its last picture is shown. */
@Mixin(PictureInPictureRenderer.class)
public class CharacterPictureMixin {
   /** What the texture holds now: any other entity drawn into it since makes it unusable. */
   @Unique
   private int[] vibe$drawn;
   @Unique
   private long vibe$drawnAt;

   @Inject(method = "textureIsReadyToBlit", at = @At("HEAD"), cancellable = true)
   private void vibe$reuseCharacter(PictureInPictureRenderState state, CallbackInfoReturnable<Boolean> cir) {
      if (!(state instanceof GuiEntityRenderState)) {
         return;
      }
      int[] d = this.vibe$drawn;
      if (d != null && d[0] == state.x0() && d[1] == state.y0() && d[2] == state.x1() && d[3] == state.y1()
         && InventoryHud.reuse(d[0], d[1], d[2], d[3], this.vibe$drawnAt)) {
         cir.setReturnValue(true);
         return;
      }
      this.vibe$drawn = new int[]{state.x0(), state.y0(), state.x1(), state.y1()};
      this.vibe$drawnAt = System.nanoTime();
   }
}
