package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.Keys;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import org.lwjgl.glfw.GLFW;

/** How to get an item that has no recipe. Closing it returns to the screen it was opened from. */
final class ObtainScreen extends Screen {
   private static final int TOP = 36;
   private static final int LINE = 11;
   private static final int BUTTON_H = 16;
   private final Screen parent;
   private final ItemRepo.Entry entry;
   private int scroll;
   private int maxScroll;
   private int x, y, w, h;
   /** Wrapped text, kept until the wiki answers or the window changes size. */
   private List<String> wrapped = List.of();
   private WikiObtain.Info wrappedFor;
   private int wrappedWidth;

   ObtainScreen(Screen parent, ItemRepo.Entry entry) {
      super(Component.literal("How to obtain"));
      this.parent = parent;
      this.entry = entry;
      WikiObtain.retry(entry);
   }

   private void layout() {
      this.w = Math.min(300, this.width - 16);
      WikiObtain.Info info = WikiObtain.get(this.entry);
      int inner = this.w - 22;
      if (info != this.wrappedFor || inner != this.wrappedWidth) {
         this.wrappedFor = info;
         this.wrappedWidth = inner;
         List<String> out = new ArrayList<>();
         for (String line : this.lines(info)) this.wrap(line, inner, out);
         this.wrapped = out;
      }
      int want = TOP + this.wrapped.size() * LINE + BUTTON_H + 12;
      this.h = Math.min(Math.max(80, want), this.height - 24);
      this.x = (this.width - this.w) / 2;
      this.y = (this.height - this.h) / 2;
      this.maxScroll = Math.max(0, this.wrapped.size() - this.visible());
      this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));
   }

   private int visible() {
      return Math.max(1, (this.h - TOP - BUTTON_H - 12) / LINE);
   }

   private List<String> lines(WikiObtain.Info info) {
      List<String> out = new ArrayList<>();
      if (!this.entry.place.isEmpty()) out.add("§7Found at §f" + this.entry.place);
      if (!this.entry.requires.isEmpty()) out.add("§c" + this.entry.requires);
      switch (info.state()) {
         case LOADING -> out.add("§7Looking it up...");
         case FAILED -> out.add(this.entry.wiki == null ? "§7No wiki page for this yet" : "§7Couldn't reach the wiki. Try again in a moment");
         case DONE -> {
            if (info.lines().isEmpty()) out.add("§7The wiki doesn't say how to get this yet");
            out.addAll(info.lines());
         }
      }
      return out;
   }

   private void wrap(String line, int width, List<String> out) {
      // Colour codes are carried over to the next piece, since each piece is drawn on its own.
      String color = "";
      for (FormattedText part : this.font.getSplitter().splitLines(line, width, Style.EMPTY)) {
         String s = part.getString();
         out.add(s.startsWith("§") ? s : color + s);
         int i = s.lastIndexOf('§');
         if (i >= 0 && i + 1 < s.length()) color = s.substring(i, i + 2);
      }
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) {
      Theme.dim(g, this.width, this.height);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      this.layout();
      Theme.window(g, this.x, this.y, this.w, this.h);
      g.item(this.entry.stack(), this.x + 8, this.y + 8);
      g.text(this.font, this.font.plainSubstrByWidth(this.entry.name, this.w - 40), this.x + 30, this.y + 8, 0xFFFFFFFF, true);
      g.text(this.font, "§7How to obtain", this.x + 30, this.y + 20, 0xFFFFFFFF, false);
      int n = this.visible();
      for (int i = 0; i < n && i + this.scroll < this.wrapped.size(); i++) {
         g.text(this.font, this.wrapped.get(i + this.scroll), this.x + 8, this.y + TOP + i * LINE, 0xFFFFFFFF, false);
      }
      if (this.maxScroll > 0) {
         int track = n * LINE, bar = Math.max(10, track * n / this.wrapped.size());
         int by = this.y + TOP + (track - bar) * this.scroll / this.maxScroll;
         Draw.roundFill(g, this.x + this.w - 8, by, 3, bar, 1, Theme.accent(0.8F));
      }
      for (int b = 0; b < this.buttons(); b++) {
         int bx = this.buttonX(b), by = this.buttonY(), bw = this.buttonW();
         boolean over = this.buttonAt(mx, my) == b;
         Draw.roundFill(g, bx, by, bw, BUTTON_H, 4, over ? Theme.accent(0.45F) : 0x30FFFFFF);
         Draw.roundOutline(g, bx, by, bw, BUTTON_H, 4, over ? Theme.accent(0.8F) : 0x30FFFFFF);
         String t = this.isWiki(b) ? "Open wiki page" : Market.label(this.entry);
         g.text(this.font, t, bx + (bw - this.font.width(t)) / 2, by + 4, 0xFFFFFFFF, false);
      }
   }

   // ----- buttons: wiki (when there is a page), then Bazaar / AH (when it can be sold) -----
   private int buttons() {
      return (this.entry.wiki != null ? 1 : 0) + (Market.sold(this.entry) ? 1 : 0);
   }

   private boolean isWiki(int b) {
      return b == 0 && this.entry.wiki != null;
   }

   private int buttonW() {
      return (this.w - 16 - 4 * (this.buttons() - 1)) / Math.max(1, this.buttons());
   }

   private int buttonX(int b) {
      return this.x + 8 + b * (this.buttonW() + 4);
   }

   private int buttonY() {
      return this.y + this.h - BUTTON_H - 6;
   }

   private int buttonAt(double mx, double my) {
      if (my < this.buttonY() || my >= this.buttonY() + BUTTON_H) return -1;
      for (int b = 0; b < this.buttons(); b++) {
         if (mx >= this.buttonX(b) && mx < this.buttonX(b) + this.buttonW()) return b;
      }
      return -1;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      if (e.x() < this.x || e.x() >= this.x + this.w || e.y() < this.y || e.y() >= this.y + this.h) {
         this.onClose();
         return true;
      }
      int b = this.buttonAt(e.x(), e.y());
      if (b >= 0 && Keys.button(e) == 0) {
         if (this.isWiki(b)) ConfirmLinkScreen.confirmLinkNow(this, URI.create(this.entry.wiki));
         else Market.open(this.entry);
      }
      return true;
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll + (sy > 0 ? -2 : 2)));
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      ItemListConfig c = ItemListConfig.get();
      if (e.key() == GLFW.GLFW_KEY_ESCAPE || e.key() == c.keyBack || Minecraft.getInstance().options.keyInventory.matches(e)) {
         this.onClose();
         return true;
      }
      if (e.key() == c.keyMarket) {
         Market.open(this.entry);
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
