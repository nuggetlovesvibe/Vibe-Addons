package com.vibeaddons.features.profileviewer;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Drawing pieces shared by the Profile Viewer's pages: cards, tiles, bars, item slots, buttons and their clicks. */
final class PvUi {
   static final int WHITE = VibeScreen.TEXT;
   static final int DIM = VibeScreen.TEXT_DIM;
   static final int FAINT = 0xFF6E6680;
   static final int GOLD = 0xFFFFC94D;
   static final int GREEN = 0xFF6BE38A;
   static final int RED = 0xFFFF7272;
   static final int AQUA = 0xFF6FE3FF;
   static final int PINK = 0xFFFF8DF0;
   static final int GAP = 6;

   private record Zone(int x, int y, int w, int h, Runnable run) {
   }

   GuiGraphicsExtractor g;
   final Font font;
   int mx;
   int my;
   /** 0 to 1 while a page opens; bars grow with it. */
   float grow = 1;
   private final List<Zone> zones = new ArrayList<>();
   /** Area clicks and hovers count in, or null for the whole screen. */
   private int[] clip;
   private ItemStack hovered = ItemStack.EMPTY;
   private double hoveredValue;
   private List<Component> tip;

   PvUi(Font font) {
      this.font = font;
   }

   void begin(GuiGraphicsExtractor g, int mx, int my) {
      this.g = g;
      this.mx = mx;
      this.my = my;
      this.zones.clear();
      this.clip = null;
      this.hovered = ItemStack.EMPTY;
      this.tip = null;
   }

   void clip(int x, int y, int w, int h) {
      this.g.enableScissor(x, y, x + w, y + h);
      this.clip = new int[]{x, y, w, h};
   }

   void unclip() {
      this.g.disableScissor();
      this.clip = null;
   }

   private static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   boolean over(int x, int y, int w, int h) {
      return in(this.mx, this.my, x, y, w, h) && (this.clip == null || in(this.mx, this.my, this.clip[0], this.clip[1], this.clip[2], this.clip[3]));
   }

   /** Makes an area clickable. Later zones are on top. */
   void zone(int x, int y, int w, int h, Runnable run) {
      if (this.clip != null) {
         int y2 = Math.min(y + h, this.clip[1] + this.clip[3]);
         y = Math.max(y, this.clip[1]);
         h = y2 - y;
      }
      if (h > 0) {
         this.zones.add(new Zone(x, y, w, h, run));
      }
   }

   boolean click(double x, double y) {
      for (int i = this.zones.size() - 1; i >= 0; i--) {
         Zone z = this.zones.get(i);
         if (in(x, y, z.x, z.y, z.w, z.h)) {
            z.run.run();
            return true;
         }
      }
      return false;
   }

   // ----- shapes -----
   /** Rounded box. Drawn moved into place, so equal boxes share one cached shape while the page scrolls. */
   void fill(int x, int y, int w, int h, int r, int color) {
      this.g.pose().pushMatrix();
      this.g.pose().translate(x, y);
      Draw.roundFill(this.g, 0, 0, w, h, r, color);
      this.g.pose().popMatrix();
   }

   void outline(int x, int y, int w, int h, int r, int color) {
      this.g.pose().pushMatrix();
      this.g.pose().translate(x, y);
      Draw.roundOutline(this.g, 0, 0, w, h, r, color);
      this.g.pose().popMatrix();
   }

   private static int radius() {
      return Math.min(8, Theme.radius());
   }

   void panel(int x, int y, int w, int h) {
      this.fill(x, y, w, h, radius(), 0x10FFFFFF);
      this.outline(x, y, w, h, radius(), 0x16FFFFFF);
   }

   /** Panel with a small title and an optional value on the right. Content starts at y + 19. */
   void card(String title, String right, int rightColor, int x, int y, int w, int h) {
      this.panel(x, y, w, h);
      int rw = right == null ? 0 : this.width(right) + 6;
      this.text(title, x + 8, y + 6, DIM, w - 16 - rw);
      if (right != null) {
         this.right(right, x + w - 8, y + 6, rightColor);
      }
   }

   void card(String title, int x, int y, int w, int h) {
      this.card(title, null, 0, x, y, w, h);
   }

   /** Progress bar; full ones are gold. */
   void bar(int x, int y, int w, double part) {
      this.bar(x, y, w, part, part >= 1 ? GOLD : Theme.accent());
   }

   void bar(int x, int y, int w, double part, int color) {
      if (w < 3) {
         return;
      }
      this.fill(x, y, w, 3, 1, 0x20FFFFFF);
      int fw = (int) Math.round(w * Math.max(0, Math.min(1, part)) * this.grow);
      if (fw > 0) {
         this.fill(x, y, Math.max(2, fw), 3, 1, color);
      }
   }

   // ----- text -----
   int width(String s) {
      return Fonts.width(this.font, s);
   }

   void text(String s, int x, int y, int color) {
      Fonts.text(this.g, this.font, s, x, y, color, false);
   }

   /** Text that shrinks a little and is then cut to fit. */
   void text(String s, int x, int y, int color, int maxW) {
      int w = this.width(s);
      if (w <= maxW) {
         this.text(s, x, y, color);
         return;
      }
      float k = Math.max(0.8F, maxW / (float) w);
      if (w * k > maxW + 1) {
         int room = (int) (maxW / k) - this.width("...");
         int end = s.length();
         while (end > 0 && this.width(s.substring(0, end)) > room) {
            end--;
         }
         s = s.substring(0, end).stripTrailing() + "...";
      }
      this.scaled(s, x, y + 4 * (1 - k), k, color);
   }

   void scaled(String s, float x, float y, float k, int color) {
      this.g.pose().pushMatrix();
      this.g.pose().translate(x, y);
      this.g.pose().scale(k, k);
      this.text(s, 0, 0, color);
      this.g.pose().popMatrix();
   }

   /** Large text that never runs past maxW. */
   void big(String s, int x, int y, float k, int color, int maxW) {
      this.scaled(s, x, y, Math.min(k, maxW / (float) Math.max(1, this.width(s))), color);
   }

   void right(String s, int x, int y, int color) {
      this.text(s, x - this.width(s), y, color);
   }

   void center(String s, int x, int y, int color) {
      this.text(s, x - this.width(s) / 2, y, color);
   }

   /** "label ........ value" row. */
   void row(String label, String value, int color, int x, int y, int w) {
      int vw = this.width(value);
      this.text(label, x, y, DIM, w - vw - 6);
      this.right(value, x + w, y, color);
   }

   /** Card of rows; returns its height. */
   int rows(String title, int x, int y, int w, int minH, List<Row> rows) {
      int h = Math.max(minH, 22 + rows.size() * 13);
      this.card(title, x, y, w, h);
      int ry = y + 20;
      for (Row r : rows) {
         this.row(r.label, r.value, r.color, x + 8, ry, w - 16);
         ry += 13;
      }
      return h;
   }

   record Row(String label, String value, int color) {
      Row(String label, String value) {
         this(label, value, WHITE);
      }
   }

   static final int TILE = 46;

   /** Number tile: small label, big value, then a progress bar (part 0 or more) or a note. */
   void tile(String label, String value, int color, double part, String note, int x, int y, int w) {
      this.panel(x, y, w, TILE);
      this.text(label, x + 7, y + 6, DIM, w - 14);
      this.big(value, x + 7, y + 17, 1.6F, color, w - 14);
      if (part >= 0) {
         this.bar(x + 7, y + 37, w - 14, part);
      } else if (note != null) {
         this.text(note, x + 7, y + 34, FAINT, w - 14);
      }
   }

   /** Rounded button; returns its width. */
   int pill(String s, boolean on, int x, int y, int h, Runnable run) {
      int w = this.width(s) + 14;
      this.pill(s, on, x, y, w, h, run);
      return w;
   }

   void pill(String s, boolean on, int x, int y, int w, int h, Runnable run) {
      boolean hov = this.over(x, y, w, h);
      this.fill(x, y, w, h, Math.min(5, radius()), on ? Theme.accent(0.42F) : hov ? 0x26FFFFFF : 0x12FFFFFF);
      this.text(s, x + (w - Math.min(w - 4, this.width(s))) / 2, y + (h - 8) / 2, on || hov ? WHITE : DIM, w - 4);
      this.zone(x, y, w, h, run);
   }

   // ----- items -----
   void icon(Item it, int x, int y, float size) {
      this.icon(new ItemStack(it), x, y, size);
   }

   void icon(ItemStack s, int x, int y, float size) {
      this.g.pose().pushMatrix();
      this.g.pose().translate(x, y);
      this.g.pose().scale(size / 16F, size / 16F);
      this.g.item(s, 0, 0);
      this.g.pose().popMatrix();
   }

   /** Item slot tinted in the item's rarity, with its tooltip and value on hover. */
   void slot(PvProfile p, ItemStack s, int x, int y, int size) {
      int rgb = s.isEmpty() ? -1 : p.rarity(s);
      this.slot(rgb, x, y, size);
      if (s.isEmpty()) {
         return;
      }
      float k = (size - 2) / 16F;
      this.g.pose().pushMatrix();
      this.g.pose().translate(x + 1, y + 1);
      this.g.pose().scale(k, k);
      this.g.item(s, 0, 0);
      this.g.itemDecorations(this.font, s, 0, 0);
      this.g.pose().popMatrix();
      if (this.over(x, y, size, size)) {
         this.fill(x, y, size, size, 3, 0x30FFFFFF);
         this.hovered = s;
         this.hoveredValue = p.value(s);
      }
   }

   void slot(int rgb, int x, int y, int size) {
      this.fill(x, y, size, size, 3, rgb < 0 ? 0x10FFFFFF : 0x24000000 | rgb);
      if (rgb >= 0) {
         this.outline(x, y, size, size, 3, 0x60000000 | rgb);
      }
   }

   /** Slots in rows; returns the height used. */
   int grid(PvProfile p, List<ItemStack> list, int cols, int x, int y, int size) {
      int step = size + 2;
      for (int i = 0; i < list.size(); i++) {
         this.slot(p, list.get(i), x + i % cols * step, y + i / cols * step, size);
      }
      return (list.size() + cols - 1) / cols * step;
   }

   /** Shows an item's tooltip without a slot around it. */
   void hover(PvProfile p, ItemStack s, int x, int y, int w, int h) {
      if (this.over(x, y, w, h)) {
         this.hovered = s;
         this.hoveredValue = p.value(s);
      }
   }

   void tip(int x, int y, int w, int h, String... lines) {
      if (this.over(x, y, w, h)) {
         this.tip = new ArrayList<>();
         for (String l : lines) {
            this.tip.add(Component.literal(l));
         }
      }
   }

   private ItemStack tipFor;
   private double tipValue;
   private ItemStack tipStack;

   /** Queues the tooltip of whatever was hovered this frame. */
   void tooltips() {
      if (!this.hovered.isEmpty()) {
         if (this.tipFor != this.hovered || this.tipValue != this.hoveredValue) {
            this.tipFor = this.hovered;
            this.tipValue = this.hoveredValue;
            this.tipStack = this.hovered.copy();
            if (this.hoveredValue > 0) {
               ItemLore lore = this.tipStack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
               List<Component> lines = new ArrayList<>(lore.lines());
               lines.add(Component.literal("§r§7Networth: §6" + PvLevels.fmt(this.hoveredValue)));
               this.tipStack.set(DataComponents.LORE, new ItemLore(lines));
            }
         }
         this.g.setTooltipForNextFrame(this.font, this.tipStack, this.mx, this.my);
      } else if (this.tip != null) {
         this.g.setTooltipForNextFrame(this.font, this.tip, Optional.empty(), this.mx, this.my);
      }
   }
}
