package com.vibeaddons.mixin.customnames;

import com.vibeaddons.features.customnames.NameReplacer;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Every piece of text (chat, tab, scoreboard, menus, name tags) is laid out here before drawing. */
@Mixin(Font.class)
public class FontNamesMixin {
   @ModifyVariable(
      method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",
      at = @At("HEAD"),
      argsOnly = true
   )
   private FormattedCharSequence vibe$customNames(FormattedCharSequence text) {
      return NameReplacer.replace(text);
   }

   /*
    * Widths must be measured on the same text that is drawn. Name tags (and other centred text) work out their
    * x offset from width(...) on the original name, so without these a longer custom name or prefix sat off centre.
    */
   @ModifyVariable(method = "width(Lnet/minecraft/util/FormattedCharSequence;)I", at = @At("HEAD"), argsOnly = true, require = 0)
   private FormattedCharSequence vibe$customNamesWidth(FormattedCharSequence text) {
      return NameReplacer.replace(text);
   }

   @ModifyVariable(method = "width(Lnet/minecraft/network/chat/FormattedText;)I", at = @At("HEAD"), argsOnly = true, require = 0)
   private FormattedText vibe$customNamesWidthText(FormattedText text) {
      return text instanceof Component c ? NameReplacer.replace(c) : text;
   }
}
