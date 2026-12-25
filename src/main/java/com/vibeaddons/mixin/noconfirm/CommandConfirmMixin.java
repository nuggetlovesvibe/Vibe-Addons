package com.vibeaddons.mixin.noconfirm;

import com.vibeaddons.features.noconfirm.SkipConfirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skip Command Confirm: only the "unknown command" question; signature and permission warnings still show. */
@Mixin(ClientPacketListener.class)
public class CommandConfirmMixin {
   @Inject(method = "openCommandSendConfirmationWindow", at = @At("HEAD"), cancellable = true)
   private void vibe$noConfirm(String command, String messageKey, Screen screenAfterCommand, CallbackInfo ci) {
      if ("multiplayer.confirm_command.parse_errors".equals(messageKey) && SkipConfirm.skip()) {
         ((ClientPacketListener)(Object)this).send(new ServerboundChatCommandPacket(command));
         Minecraft.getInstance().gui.setScreen(screenAfterCommand);
         ci.cancel();
      }
   }
}
