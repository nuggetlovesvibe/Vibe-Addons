package com.vibeaddons.mixin.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.ByteBuffer;
import org.lwjgl.sdl.SDLKeyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.3 reads keys straight out of SDL's keyboard-state buffer with no bounds check, so a key
 * mapping holding a bad code (for example "key.keyboard.-1" saved in options.txt) crashes the game
 * with an IndexOutOfBoundsException the moment the mouse is grabbed (joining a world or server).
 * Treat any code outside the buffer as "not pressed" instead.
 */
@Mixin(InputConstants.class)
public class InputConstantsMixin {
   @Inject(method = "isKeyDown(I)Z", at = @At("HEAD"), cancellable = true)
   private static void vibeaddons$boundsCheck(int key, CallbackInfoReturnable<Boolean> cir) {
      if (key < 0) {
         cir.setReturnValue(false);
         return;
      }
      ByteBuffer state = SDLKeyboard.SDL_GetKeyboardState();
      if (state != null && key >= state.limit()) {
         cir.setReturnValue(false);
      }
   }
}
