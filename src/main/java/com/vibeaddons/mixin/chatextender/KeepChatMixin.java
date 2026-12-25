package com.vibeaddons.mixin.chatextender;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.chatextender.ChatExtender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Chat Extender: keeps the chat when you leave a server. */
@Mixin(Hud.class)
public class KeepChatMixin {
   @WrapOperation(method = "onDisconnected", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;clearMessages(Z)V"))
   private void vibe$keepChat(ChatComponent chat, boolean history, Operation<Void> original) {
      if (ChatExtender.keep()) {
         Minecraft.getInstance().gui.chatListener().flushQueue();
      } else {
         original.call(chat, history);
      }
   }
}
