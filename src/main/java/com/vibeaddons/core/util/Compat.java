package com.vibeaddons.core.util;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;

/** Small calls whose signature differs between Minecraft versions. */
public final class Compat {
   private Compat() {
   }

   /** Starts text input (IME/typing) for a text box owner. */
   public static void startTextInput(Object owner) {
      //#if MC >= 26.3
      //$$ Minecraft.getInstance().textInputManager().startTextInput(owner);
      //#else
      Minecraft.getInstance().textInputManager().startTextInput();
      //#endif
   }

   public static void stopTextInput(Object owner) {
      //#if MC >= 26.3
      //$$ Minecraft.getInstance().textInputManager().stopTextInput(owner);
      //#else
      Minecraft.getInstance().textInputManager().stopTextInput();
      //#endif
   }

   /** Whether a keyboard key is held. */
   public static boolean keyDown(int key) {
      //#if MC >= 26.3
      //$$ return InputConstants.isKeyDown(key);
      //#else
      return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
      //#endif
   }

   public static void tooltip(GuiGraphicsExtractor g, Font font, List<ClientTooltipComponent> lines, int x, int y, ClientTooltipPositioner pos,
                              Identifier background) {
      //#if MC >= 26.3
      //$$ g.tooltip(font, lines, x, y, pos, background, true);
      //#else
      g.tooltip(font, lines, x, y, pos, background);
      //#endif
   }
}
