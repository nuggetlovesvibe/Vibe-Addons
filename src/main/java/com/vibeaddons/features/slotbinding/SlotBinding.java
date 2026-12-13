// Ported from NoammAddons 1.3.7 by Noamm9 (https://github.com/Noamm9/NoammAddons), CC0-1.0.
package com.vibeaddons.features.slotbinding;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.Gui2D;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Keys;
import java.util.Map;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

/** Slot Binding: link an inventory slot to a hotbar slot, then shift-click either to swap them. */
public final class SlotBinding extends Feature {
   public static final SlotBinding INSTANCE = new SlotBinding();
   public static KeyMapping bindKey;
   private Integer previous;

   private SlotBinding() {
      super("slotbinding", "Slot Binding", "Bind inventory slots to hotbar slots and shift-click to swap them", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⇄";
   }

   @Override
   public int iconColor() {
      return 0xFFFF55FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SlotBindingScreen(parent);
   }

   private static boolean hotbar(int slot) {
      return slot >= 36 && slot <= 44;
   }

   @Override
   public void init() {
      SlotBindingConfig.get();
      bindKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibeaddons.slotbinding", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, VibeAddons.KEY_CATEGORY));
      ContainerHooks.KEYS.add((screen, e) -> {
         if (!this.isEnabled() || !(screen instanceof InventoryScreen) || !Keys.matches(bindKey, e.key(), false)) {
            return false;
         }
         Slot s = ContainerHooks.hovered(screen);
         if (s == null) {
            return false;
         }
         this.bind(s.index);
         return true;
      });
      ContainerHooks.CLICKS.add((screen, e) -> {
         if (!this.isEnabled() || !(screen instanceof InventoryScreen)) {
            return false;
         }
         Slot s = ContainerHooks.hovered(screen);
         if (s == null) {
            return false;
         }
         if (Keys.matches(bindKey, e.button(), true)) {
            this.bind(s.index);
            return true;
         }
         if (!ContainerHooks.shift(e) || Keys.button(e) != 0) {
            return false;
         }
         Integer partner = partner(s.index);
         if (partner == null) {
            return false;
         }
         int hotbarIndex = hotbar(s.index) ? s.index - 36 : partner - 36;
         int invSlot = hotbar(s.index) ? partner : s.index;
         Minecraft mc = Minecraft.getInstance();
         mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, invSlot, hotbarIndex, ContainerInput.SWAP, mc.player);
         return true;
      });
      ContainerHooks.CLOSE.add(() -> this.previous = null);
      ContainerHooks.OVERLAYS.add(this::draw);
   }

   private static Integer partner(int slot) {
      Map<Integer, Integer> binds = SlotBindingConfig.get().binds;
      Integer p = binds.get(slot);
      if (p != null) {
         return p;
      }
      for (Map.Entry<Integer, Integer> en : binds.entrySet()) {
         if (en.getValue() == slot) {
            return en.getKey();
         }
      }
      return null;
   }

   private void bind(int slot) {
      SlotBindingConfig c = SlotBindingConfig.get();
      Integer prev = this.previous;
      if (prev != null) {
         this.previous = null;
         if (prev == slot) {
            return;
         }
         if (hotbar(prev) != hotbar(slot)) {
            int inv = hotbar(prev) ? slot : prev;
            int hb = hotbar(prev) ? prev : slot;
            c.binds.put(inv, hb);
         }
      } else if (partner(slot) != null) {
         if (c.binds.remove(slot) == null) {
            c.binds.entrySet().removeIf(en -> en.getValue() == slot);
         }
      } else {
         this.previous = slot;
      }
      c.save();
   }

   private void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
      if (!this.isEnabled() || !(screen instanceof InventoryScreen)) {
         return;
      }
      SlotBindingConfig c = SlotBindingConfig.get();
      Slot hovered = ContainerHooks.hovered(screen);
      Integer hov = hovered == null ? null : hovered.index;
      int line = Colors.argb(c.lineColor);
      int border = Colors.argb(c.borderColor);
      if (c.showBound) {
         for (Map.Entry<Integer, Integer> en : c.binds.entrySet()) {
            int inv = en.getKey();
            int hb = en.getValue();
            if (c.hoverOnly && (hov == null || (hov != inv && hov != hb))) {
               continue;
            }
            int[] p1 = pos(screen, inv);
            int[] p2 = pos(screen, hb);
            if (p1 == null || p2 == null) {
               continue;
            }
            if (c.drawLine) {
               Gui2D.line(g, p1[0] + 8, p1[1] + 8, p2[0] + 8, p2[1] + 8, line);
            }
            if (c.drawBorder) {
               Gui2D.border(g, p1[0], p1[1], 16, 16, border);
               Gui2D.border(g, p2[0], p2[1], 16, 16, border);
            }
         }
      }
      if (this.previous != null) {
         int[] p = pos(screen, this.previous);
         if (p != null) {
            Gui2D.line(g, p[0] + 8, p[1] + 8, mx, my, line);
         }
      }
   }

   private static int[] pos(AbstractContainerScreen<?> screen, int index) {
      var slots = screen.getMenu().slots;
      if (index < 0 || index >= slots.size()) {
         return null;
      }
      Slot s = slots.get(index);
      return new int[]{ContainerHooks.left(screen) + s.x, ContainerHooks.top(screen) + s.y};
   }

   public static void clearBinds() {
      SlotBindingConfig.get().binds.clear();
      SlotBindingConfig.get().save();
   }
}
