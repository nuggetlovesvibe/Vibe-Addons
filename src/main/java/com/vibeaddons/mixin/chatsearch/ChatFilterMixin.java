package com.vibeaddons.mixin.chatsearch;

import com.vibeaddons.features.chatsearch.ChatSearch;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chat Search: leaves messages out of the drawn lines. They stay in the history, so nothing is lost. */
@Mixin(ChatComponent.class)
public class ChatFilterMixin {
   @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), cancellable = true)
   private void vibe$filter(GuiMessage message, CallbackInfo ci) {
      if (!ChatSearch.shows(message.content())) {
         ci.cancel();
      }
   }
}
