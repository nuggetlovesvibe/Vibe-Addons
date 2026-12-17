package com.vibeaddons.mixin.chatextender;

import com.vibeaddons.features.chatextender.ChatExtender;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Chat Extender: replaces vanilla's 100-line chat history cap. */
@Mixin(ChatComponent.class)
public class ChatHistoryMixin {
   @ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100))
   private int vibe$chatLimit(int vanilla) {
      return ChatExtender.limit(vanilla);
   }
}
