package com.vibeaddons.core.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Small pop-out over a settings screen that lists Minecraft's colour and format codes. Clicking a code copies it
 * (as "&amp;x") so it can be pasted into a text box with Ctrl+V. Click outside or press Esc to close.
 */
public final class FormatCodesScreen extends Screen {
   private static final String[][] COLOURS = {
      {"0", "Black"}, {"1", "Dark Blue"}, {"2", "Dark Green"}, {"3", "Dark Aqua"},
      {"4", "Dark Red"}, {"5", "Dark Purple"}, {"6", "Gold"}, {"7", "Grey"},
      {"8", "Dark Grey"}, {"9", "Blue"}, {"a", "Green"}, {"b", "Aqua"},
      {"c", "Red"}, {"d", "Light Purple"}, {"e", "Yellow"}, {"f", "White"}};
   private static final String[][] FORMATS = {
      {"l", "Bold"}, {"o", "Italic"}, {"n", "Underline"}, {"m", "Strikethrough"}, {"k", "Obfuscated"}, {"r", "Reset"}};
   private static final int CELL_W = 96;
   private static final int CELL_H = 12;
   private static final int PAD = 8;

   private final Screen parent;
   private String copied;
   private long copiedAt;

   public FormatCodesScreen(Screen parent) {
      super(Component.literal("Colour codes"));
      this.parent = parent;
   }

   private int panelW() {
      return PAD * 2 + CELL_W * 2;
   }

   private int panelH() {
      return PAD + 12 + CELL_H * 8 + 6 + 12 + CELL_H * 3 + 6 + 10 + PAD;
   }

   private int px() {
      return (this.width - this.panelW()) / 2;
   }

   private int py() {
      return (this.height - this.panelH()) / 2;
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) {
      if (this.parent != null) {
         this.parent.extractBackground(g, -1, -1, pt);
      }
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      if (this.parent != null) {
         this.parent.extractRenderState(g, -1, -1, pt);
      }
      g.fill(0, 0, this.width, this.height, 0x88000000);
      int x = this.px();
      int y = this.py();
      int w = this.panelW();
      int h = this.panelH();
      Draw.roundFill(g, x, y, w, h, 6, 0xF0141419);
      Draw.roundOutline(g, x, y, w, h, 6, Theme.accent() | 0xFF000000);
      int cy = y + PAD;
      g.text(this.font, "§fColour codes §7(type & then the code)", x + PAD, cy, 0xFFFFFFFF, false);
      cy += 12;
      for (int i = 0; i < COLOURS.length; i++) {
         int cx = x + PAD + (i % 2) * CELL_W;
         int ry = cy + (i / 2) * CELL_H;
         this.cell(g, cx, ry, COLOURS[i][0], "§" + COLOURS[i][0] + COLOURS[i][1], mx, my);
      }
      cy += CELL_H * 8 + 6;
      g.text(this.font, "§fFormat codes", x + PAD, cy, 0xFFFFFFFF, false);
      cy += 12;
      for (int i = 0; i < FORMATS.length; i++) {
         int cx = x + PAD + (i % 2) * CELL_W;
         int ry = cy + (i / 2) * CELL_H;
         this.cell(g, cx, ry, FORMATS[i][0], "§f§" + FORMATS[i][0] + FORMATS[i][1], mx, my);
      }
      cy += CELL_H * 3 + 6;
      boolean recent = this.copied != null && System.currentTimeMillis() - this.copiedAt < 1500L;
      String hint = recent ? "§aCopied &" + this.copied + " - paste with Ctrl+V" : "§7Click a code to copy it. Esc to close";
      g.text(this.font, hint, x + PAD, cy, 0xFFFFFFFF, false);
   }

   private void cell(GuiGraphicsExtractor g, int x, int y, String code, String sample, int mx, int my) {
      if (mx >= x && mx < x + CELL_W - 4 && my >= y - 1 && my < y + CELL_H - 1) {
         g.fill(x - 2, y - 2, x + CELL_W - 4, y + CELL_H - 2, 0x30FFFFFF);
      }
      g.text(this.font, "§7&" + code, x, y, 0xFFFFFFFF, false);
      if ("01245".contains(code)) {
         // Light chip behind the darkest colours so they stay readable on the dark panel.
         g.fill(x + 16, y - 1, x + 18 + this.font.width(sample) + 2, y + 9, 0xFFB8B8C0);
         g.text(this.font, sample, x + 18, y, 0xFFFFFFFF, false);
      } else {
         g.text(this.font, sample, x + 18, y, 0xFFFFFFFF, true);
      }
   }

   private String codeAt(double mx, double my) {
      int x = this.px() + PAD;
      int y = this.py() + PAD + 12;
      String c = hit(COLOURS, x, y, mx, my);
      if (c != null) {
         return c;
      }
      return hit(FORMATS, x, y + CELL_H * 8 + 6 + 12, mx, my);
   }

   private static String hit(String[][] list, int x, int y, double mx, double my) {
      for (int i = 0; i < list.length; i++) {
         int cx = x + (i % 2) * CELL_W;
         int ry = y + (i / 2) * CELL_H;
         if (mx >= cx && mx < cx + CELL_W - 4 && my >= ry - 1 && my < ry + CELL_H - 1) {
            return list[i][0];
         }
      }
      return null;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      boolean inside = mx >= this.px() && mx < this.px() + this.panelW() && my >= this.py() && my < this.py() + this.panelH();
      if (!inside) {
         this.onClose();
         return true;
      }
      String code = this.codeAt(mx, my);
      if (code != null) {
         Minecraft.getInstance().keyboardHandler.setClipboard("&" + code);
         this.copied = code;
         this.copiedAt = System.currentTimeMillis();
      }
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      if (e.isEscape()) {
         this.onClose();
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
