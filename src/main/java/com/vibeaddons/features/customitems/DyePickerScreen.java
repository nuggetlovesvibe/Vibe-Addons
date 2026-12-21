package com.vibeaddons.features.customitems;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeBaseScreen;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Every SkyBlock dye (item + name) in a searchable list. Click one to put its colour on the item. */
public class DyePickerScreen extends VibeBaseScreen {
   /** A SkyBlock dye: its item, name and colour, plus the end colour for animated dyes (or null). */
   public record Dye(String id, String name, String plain, ItemStack icon, int from, Integer to) {}

   private static final Pattern HEX = Pattern.compile("#([0-9A-Fa-f]{6})");
   private static final int ROW = 20;
   private static List<Dye> cache = List.of();
   private static int cacheSize = -1;

   private final Screen parent;
   private final Consumer<Dye> onPick;
   private String search = "";
   private List<Dye> shown = new ArrayList<>();
   private int scroll;
   private int px;
   private int py;
   private int pw;
   private int ph;
   private int listY;
   private int visible;

   public DyePickerScreen(Screen parent, Consumer<Dye> onPick) {
      super(Component.literal("Pick a dye"), parent);
      this.parent = parent;
      this.onPick = onPick;
   }

   /** All dyes from the item repo, sorted by name. Starts loading the repo if it isn't yet. */
   static List<Dye> dyes() {
      List<ItemRepo.Entry> repo = ItemRepo.all();
      if (repo.isEmpty() && cacheSize != 0) {
         cacheSize = 0;
         Thread t = new Thread(() -> ItemRepo.load(false), "vibe-dyes");
         t.setDaemon(true);
         t.start();
         return cache;
      }
      if (repo.size() == cacheSize) {
         return cache;
      }
      List<Dye> out = new ArrayList<>();
      for (ItemRepo.Entry e : repo) {
         if (!e.id.startsWith("DYE_")) {
            continue;
         }
         List<Integer> hex = new ArrayList<>();
         for (String l : e.lore) {
            Matcher m = HEX.matcher(l.replaceAll("§.", ""));
            while (m.find() && hex.size() < 2) {
               hex.add(Integer.parseInt(m.group(1), 16));
            }
         }
         if (hex.isEmpty()) {
            continue;
         }
         out.add(new Dye(e.id, e.name, e.plainName, e.stack(), hex.get(0), hex.size() > 1 ? hex.get(1) : null));
      }
      out.sort((a, b) -> a.plain().compareTo(b.plain()));
      cache = out;
      cacheSize = repo.size();
      return out;
   }

   /** The dye this colour came from, or null. */
   static Dye find(Integer color, CustomItemsConfig.AnimatedDye anim) {
      for (Dye d : dyes()) {
         if (anim != null && d.to() != null && anim.keyframes.size() >= 2
            && anim.keyframes.get(0).color == d.from() && anim.keyframes.get(anim.keyframes.size() - 1).color == d.to()) {
            return d;
         }
         if (anim == null && color != null && d.to() == null && color == d.from()) {
            return d;
         }
      }
      return null;
   }

   private void filter() {
      String q = this.search.trim().toLowerCase(Locale.ROOT);
      List<Dye> out = new ArrayList<>();
      for (Dye d : dyes()) {
         if (q.isEmpty() || d.plain().contains(q)) {
            out.add(d);
         }
      }
      this.shown = out;
      this.scroll = Math.min(this.scroll, this.maxScroll());
   }

   @Override
   protected void init() {
      this.pw = 240;
      this.ph = Math.min(this.height - 30, 300);
      this.px = (this.width - this.pw) / 2;
      this.py = (this.height - this.ph) / 2;
      this.listY = this.py + 42;
      this.visible = Math.max(1, (this.ph - 42 - 22) / ROW);
      this.filter();
   }

   private int maxScroll() {
      return Math.max(0, this.shown.size() - this.visible);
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
      if (this.shown.isEmpty() && this.search.isEmpty() && !dyes().isEmpty()) {
         this.filter();
      }
      int r = Theme.radius();
      Draw.roundFill(g, this.px, this.py, this.pw, this.ph, r + 2, VibeScreen.PANEL);
      Draw.roundOutline(g, this.px, this.py, this.pw, this.ph, r + 2, VibeScreen.BORDER);
      Fonts.text(g, this.font, "Pick a dye", this.px + 10, this.py + 8, VibeScreen.TEXT, false);

      int sy = this.py + 24;
      Draw.roundFill(g, this.px + 10, sy - 4, this.pw - 20, 15, r, VibeScreen.ROW);
      boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;
      String s = this.search.isEmpty() ? "Search..." : this.search + (blink ? "_" : "");
      Fonts.text(g, this.font, s, this.px + 15, sy, this.search.isEmpty() ? VibeScreen.TEXT_DIM : VibeScreen.TEXT, false);

      int end = Math.min(this.shown.size(), this.scroll + this.visible);
      for (int i = this.scroll; i < end; i++) {
         Dye d = this.shown.get(i);
         int y = this.listY + (i - this.scroll) * ROW;
         boolean hover = mx >= this.px + 8 && mx < this.px + this.pw - 10 && my >= y && my < y + ROW;
         if (hover) {
            Draw.roundFill(g, this.px + 8, y, this.pw - 18, ROW - 1, r, Theme.accent(0.35F));
         }
         g.item(d.icon(), this.px + 11, y + 2);
         g.text(this.font, Component.literal(d.name()), this.px + 32, y + 6, -1, true);
      }
      if (this.shown.isEmpty()) {
         String msg = dyes().isEmpty() ? "Loading dyes..." : "No dyes found";
         Fonts.text(g, this.font, msg, this.px + 12, this.listY + 4, VibeScreen.TEXT_DIM, false);
      }

      int max = this.maxScroll();
      if (max > 0) {
         int trackH = this.visible * ROW;
         int barH = Math.max(12, trackH * this.visible / (this.visible + max));
         int barY = this.listY + (trackH - barH) * this.scroll / max;
         g.fill(this.px + this.pw - 7, barY, this.px + this.pw - 5, barY + barH, VibeScreen.BORDER);
      }
      Fonts.text(g, this.font, this.shown.size() + " dyes  ·  click one to use it", this.px + 10, this.py + this.ph - 14, VibeScreen.TEXT_DIM, false);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      if (mx >= this.px + 8 && mx < this.px + this.pw - 10 && my >= this.listY && my < this.listY + this.visible * ROW) {
         int i = this.scroll + (int)((my - this.listY) / ROW);
         if (i >= 0 && i < this.shown.size()) {
            this.onPick.accept(this.shown.get(i));
            this.minecraft.gui.setScreen(this.parent);
            return true;
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(this.maxScroll(), this.scroll - (int)Math.signum(sy) * 2));
      return true;
   }

   @Override
   public boolean charTyped(CharacterEvent e) {
      int cp = e.codepoint();
      if (cp >= 32 && cp != 127 && this.search.length() < 40) {
         this.search += new String(Character.toChars(cp));
         this.filter();
      }
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      int k = e.key();
      if (k == InputConstants.KEY_BACKSPACE) {
         if (!this.search.isEmpty()) {
            this.search = this.search.substring(0, this.search.length() - 1);
            this.filter();
         }
         return true;
      }
      if (k == InputConstants.KEY_ESCAPE) {
         this.minecraft.gui.setScreen(this.parent);
         return true;
      }
      return super.keyPressed(e);
   }
}
