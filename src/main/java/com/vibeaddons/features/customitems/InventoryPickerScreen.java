package com.vibeaddons.features.customitems;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeBaseScreen;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ItemData;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * /customitem: your inventory and the armor you're wearing. Click an item, then pick what to edit
 * (Items, Dyes, Heads, Names).
 */
public class InventoryPickerScreen extends VibeBaseScreen {
   private static final int CELL = 18;
   /** Slot ids: 0-35 inventory (0-8 hotbar), 36-39 armor (head to feet), 40 offhand. */
   private static final int ARMOR = 36;
   private static final int OFFHAND = 40;
   private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final String[] BUTTONS = {"Items", "Dyes", "Heads", "Names"};
   private static final CustomizeItemScreen.Section[] SECTIONS = {
      CustomizeItemScreen.Section.ITEMS, CustomizeItemScreen.Section.DYES, CustomizeItemScreen.Section.HEADS, CustomizeItemScreen.Section.NAMES
   };
   private static final int BTN_W = 58;
   private static final int BTN_H = 16;

   private final Screen parent;
   private int selected = -1;
   private int px;
   private int py;
   private int pw;
   private int ph;
   private int invX;
   private int invY;
   private int armorX;
   private int btnY;

   public InventoryPickerScreen(Screen parent) {
      super(Component.literal("Custom Items"), parent);
      this.parent = parent;
   }

   @Override
   protected void init() {
      // Wide enough for the inventory and the button row, whichever is wider.
      int slotsW = CELL + 14 + 9 * CELL;
      int buttonsW = BUTTONS.length * BTN_W + (BUTTONS.length - 1) * 4;
      this.pw = Math.max(slotsW, buttonsW) + 20;
      this.ph = 46 + 5 * CELL + 6 + 30 + BTN_H + 22;
      this.px = (this.width - this.pw) / 2;
      this.py = (this.height - this.ph) / 2;
      this.armorX = this.px + (this.pw - slotsW) / 2;
      this.invX = this.armorX + CELL + 14;
      this.invY = this.py + 46;
      this.btnY = this.invY + 5 * CELL + 6 + 30;
      if (this.selected < 0 && this.minecraft.player != null) {
         int held = this.minecraft.player.getInventory().getSelectedSlot();
         if (editable(this.stackAt(held))) {
            this.selected = held;
         }
      }
   }

   private ItemStack stackAt(int slot) {
      Player p = this.minecraft.player;
      if (p == null || slot < 0) {
         return ItemStack.EMPTY;
      }
      if (slot < ARMOR) {
         return p.getInventory().getItem(slot);
      }
      if (slot < OFFHAND) {
         return p.getItemBySlot(ARMOR_SLOTS[slot - ARMOR]);
      }
      return slot == OFFHAND ? p.getItemBySlot(EquipmentSlot.OFFHAND) : ItemStack.EMPTY;
   }

   private static boolean editable(ItemStack s) {
      return !s.isEmpty() && !ItemData.uuid(s).isBlank();
   }

   private static boolean customised(ItemStack s) {
      String uuid = ItemData.uuid(s);
      if (uuid.isBlank()) {
         return false;
      }
      CustomItemsConfig c = CustomItemsConfig.get();
      return c.customNames.containsKey(uuid) || c.nameColors.containsKey(uuid) || c.nameGradients.containsKey(uuid)
         || c.nameBold.containsKey(uuid) || c.dyeColors.containsKey(uuid) || c.animatedDyes.containsKey(uuid)
         || c.armorTrims.containsKey(uuid) || c.glints.containsKey(uuid) || c.helmetTextures.containsKey(uuid)
         || c.itemModels.containsKey(uuid) || c.armorModels.containsKey(uuid);
   }

   /** Screen position of a slot, or null if it isn't drawn. */
   private int[] slotPos(int slot) {
      if (slot >= ARMOR && slot < OFFHAND) {
         return new int[]{this.armorX, this.invY + (slot - ARMOR) * CELL};
      }
      if (slot == OFFHAND) {
         return new int[]{this.armorX, this.invY + 4 * CELL + 6};
      }
      if (slot >= 9 && slot < ARMOR) {
         return new int[]{this.invX + (slot - 9) % 9 * CELL, this.invY + (slot - 9) / 9 * CELL};
      }
      if (slot >= 0 && slot < 9) {
         return new int[]{this.invX + slot * CELL, this.invY + 3 * CELL + 6};
      }
      return null;
   }

   private int slotAt(double mx, double my) {
      for (int i = 0; i <= OFFHAND; i++) {
         int[] p = this.slotPos(i);
         if (p != null && mx >= p[0] && mx < p[0] + CELL && my >= p[1] && my < p[1] + CELL) {
            return i;
         }
      }
      return -1;
   }

   private boolean sectionAvailable(int b, ItemStack s) {
      if (!editable(s)) {
         return false;
      }
      return b != 1 || CustomItems.dyeable(s);
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      try {
         this.draw(g, mx, my);
      } catch (Throwable ignored) {
      }
   }

   private void draw(GuiGraphicsExtractor g, int mx, int my) {
      int r = Theme.radius();
      Draw.roundFill(g, this.px, this.py, this.pw, this.ph, r + 2, VibeScreen.PANEL);
      Draw.roundOutline(g, this.px, this.py, this.pw, this.ph, r + 2, VibeScreen.BORDER);
      Fonts.text(g, this.font, "Custom Items", this.px + 10, this.py + 8, VibeScreen.TEXT, false);
      Fonts.text(g, this.font, "Click an item, then pick what to edit.", this.px + 10, this.py + 20, VibeScreen.TEXT_DIM, false);
      Fonts.text(g, this.font, "Armor", this.armorX, this.invY - 11, VibeScreen.TEXT_DIM, false);
      Fonts.text(g, this.font, "Inventory", this.invX, this.invY - 11, VibeScreen.TEXT_DIM, false);

      int hovered = -1;
      for (int i = 0; i <= OFFHAND; i++) {
         int[] p = this.slotPos(i);
         if (p == null) {
            continue;
         }
         ItemStack s = this.stackAt(i);
         boolean ok = editable(s);
         boolean hover = mx >= p[0] && mx < p[0] + CELL && my >= p[1] && my < p[1] + CELL;
         int bg = i == this.selected ? Theme.accent(0.55F) : hover && ok ? Theme.accent(0.3F) : VibeScreen.ROW;
         g.fill(p[0], p[1], p[0] + CELL - 1, p[1] + CELL - 1, bg);
         if (!s.isEmpty()) {
            g.item(s, p[0] + 1, p[1] + 1);
            if (!ok) {
               g.fill(p[0], p[1], p[0] + CELL - 1, p[1] + CELL - 1, 0x99000000);
            } else if (customised(s)) {
               g.fill(p[0] + CELL - 5, p[1] + 1, p[0] + CELL - 2, p[1] + 4, 0xFFFF55D4);
            }
            if (hover) {
               hovered = i;
            }
         } else if (i >= ARMOR) {
            String lbl = i == OFFHAND ? "O" : "HCLB".substring(i - ARMOR, i - ARMOR + 1);
            Fonts.text(g, this.font, lbl, p[0] + (CELL - Fonts.width(this.font, lbl)) / 2, p[1] + 5, 0x40FFFFFF, false);
         }
      }

      // Selected item
      ItemStack sel = this.stackAt(this.selected);
      int sy = this.btnY - 24;
      if (editable(sel)) {
         g.item(sel, this.px + 10, sy - 4);
         Component name = CustomItemsConfig.get().names ? CustomItems.customName(sel) : null;
         if (name == null) {
            name = sel.getHoverName();
         }
         var lines = this.font.split(name, this.pw - 40);
         if (!lines.isEmpty()) {
            g.text(this.font, lines.get(0), this.px + 30, sy, -1, true);
         }
      } else {
         Fonts.text(g, this.font, "No item selected", this.px + 10, sy, VibeScreen.TEXT_DIM, false);
      }

      // Section buttons
      int bx = this.px + (this.pw - (BUTTONS.length * BTN_W + (BUTTONS.length - 1) * 4)) / 2;
      for (int b = 0; b < BUTTONS.length; b++) {
         int x = bx + b * (BTN_W + 4);
         boolean on = this.sectionAvailable(b, sel);
         boolean hover = on && mx >= x && mx < x + BTN_W && my >= this.btnY && my < this.btnY + BTN_H;
         Draw.roundFill(g, x, this.btnY, BTN_W, BTN_H, r, hover ? Theme.accent(0.55F) : on ? Theme.accent(0.25F) : VibeScreen.ROW);
         String l = BUTTONS[b];
         Fonts.text(g, this.font, l, x + (BTN_W - Fonts.width(this.font, l)) / 2, this.btnY + 4, on ? VibeScreen.TEXT : 0x60FFFFFF, false);
      }
      if (editable(sel) && !CustomItems.dyeable(sel)) {
         Fonts.text(g, this.font, "This item can't be dyed.", this.px + 10, this.btnY + BTN_H + 6, VibeScreen.TEXT_DIM, false);
      }

      if (hovered >= 0) {
         ItemStack h = this.stackAt(hovered);
         if (editable(h)) {
            g.setTooltipForNextFrame(this.font, h, mx, my);
         } else {
            g.setTooltipForNextFrame(this.font, Component.literal("§cNo UUID, can't be customised"), mx, my);
         }
      }
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      int slot = this.slotAt(mx, my);
      if (slot >= 0) {
         if (editable(this.stackAt(slot))) {
            this.selected = slot;
         }
         return true;
      }
      ItemStack sel = this.stackAt(this.selected);
      int bx = this.px + (this.pw - (BUTTONS.length * BTN_W + (BUTTONS.length - 1) * 4)) / 2;
      if (my >= this.btnY && my < this.btnY + BTN_H) {
         for (int b = 0; b < BUTTONS.length; b++) {
            int x = bx + b * (BTN_W + 4);
            if (mx >= x && mx < x + BTN_W && this.sectionAvailable(b, sel)) {
               this.minecraft.gui.setScreen(new CustomizeItemScreen(this, sel.copy(), SECTIONS[b]));
               return true;
            }
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.key() == InputConstants.KEY_ESCAPE) {
         this.minecraft.gui.setScreen(this.parent);
         return true;
      }
      return super.keyPressed(e);
   }
}
