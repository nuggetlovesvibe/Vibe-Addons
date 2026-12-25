package com.vibeaddons.features.trophyfish;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeBaseScreen;
import com.vibeaddons.core.util.Keys;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.partyfinder.HypixelStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** All 18 trophy fish in a grid: best tier caught as the picture, a dot per tier, everything else on hover. */
final class TrophyFishScreen extends VibeBaseScreen {
   private static final int COLS = 6;
   private static final int ROWS = 3;
   private static final int TOP = 38;
   private static final int BOTTOM = 18;
   private static final int GAP = 4;
   private static final int[] COLORS = {0xFFD98A4E, 0xFFD8D8E0, 0xFFFFC94D, 0xFF6FE3FF};
   private static final String[] NAMES = {"Bronze", "Silver", "Gold", "Diamond"};
   private static final int GREY = 0xFF9A93A8;

   private int px;
   private int py;
   private int pw;
   private int ph;
   private int cw;
   private int ch;

   TrophyFishScreen() {
      super(Component.literal("Trophy Fish"), null);
      ItemRepo.load(false);
      TrophyCounts.refresh(false);
   }

   @Override
   protected void init() {
      this.cw = (Math.min(this.width - 12, 464) - 16 - (COLS - 1) * GAP) / COLS;
      this.ch = Math.min(72, (this.height - 8 - TOP - BOTTOM - (ROWS - 1) * GAP) / ROWS);
      this.pw = COLS * this.cw + (COLS - 1) * GAP + 16;
      this.ph = TOP + ROWS * this.ch + (ROWS - 1) * GAP + BOTTOM;
      this.px = (this.width - this.pw) / 2;
      this.py = (this.height - this.ph) / 2;
   }

   private static boolean in(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   private boolean overRefresh(double mx, double my) {
      return HypixelStats.hasKey() && in(mx, my, this.px + this.pw - 26, this.py + 5, 18, 14);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
      Theme.panel(g, this.px, this.py, this.pw, this.ph);
      TrophyCounts.Profile p = TrophyCounts.current();
      this.header(g, p, mx, my);
      Fish hover = null;
      for (Fish f : Fish.values()) {
         int x = this.px + 8 + f.ordinal() % COLS * (this.cw + GAP);
         int y = this.py + TOP + f.ordinal() / COLS * (this.ch + GAP);
         boolean over = in(mx, my, x, y, this.cw, this.ch);
         this.cell(g, f, p.of(f), x, y, over);
         if (over) {
            hover = f;
         }
      }
      this.fit(g, this.status(p), this.px + this.pw / 2, this.py + this.ph - 13, this.pw - 16, GREY);
      super.extractRenderState(g, mx, my, dt);
      if (hover != null) {
         g.setComponentTooltipForNextFrame(this.font, tooltip(hover, p), mx, my);
      } else if (this.overRefresh(mx, my)) {
         g.setComponentTooltipForNextFrame(this.font, List.of(Component.literal(TrophyCounts.loading() ? "§fLoading..." : "§fRefresh")), mx, my);
      }
   }

   private void header(GuiGraphicsExtractor g, TrophyCounts.Profile p, int mx, int my) {
      String profile = TrophyCounts.profileName();
      Fonts.text(g, this.font, "Trophy Fish" + (profile.isEmpty() ? "" : " §8" + profile), this.px + 9, this.py + 8, Theme.accentLight(), true);
      long all = 0;
      for (Fish f : Fish.values()) {
         all += p.total(f);
      }
      String total = "§7Total caught: §f" + number(all);
      int right = this.px + this.pw - (HypixelStats.hasKey() ? 32 : 9);
      Fonts.text(g, this.font, total, right - Fonts.width(this.font, total), this.py + 8, 0xFFFFFFFF, true);
      if (HypixelStats.hasKey()) {
         int bx = this.px + this.pw - 26, by = this.py + 5;
         Draw.roundFill(g, bx, by, 18, 14, 4, TrophyCounts.loading() ? Theme.accent(0.4F) : this.overRefresh(mx, my) ? 0x26FFFFFF : 0x12FFFFFF);
         Fonts.text(g, this.font, "↻", bx + 9 - Fonts.width(this.font, "↻") / 2, by + 3, 0xFFFFFFFF, false);
      }
      int w = (this.pw - 16) / 4;
      for (int t = 0; t < 4; t++) {
         int n = p.species(t), x = this.px + 9 + t * w;
         Draw.roundFill(g, x, this.py + 25, 6, 6, 3, COLORS[t]);
         Fonts.text(g, this.font, NAMES[t] + " " + (n == Fish.values().length ? "§a" : "§f") + n + "/" + Fish.values().length, x + 10, this.py + 24, GREY, false);
      }
   }

   private void cell(GuiGraphicsExtractor g, Fish f, int[] have, int x, int y, boolean over) {
      int best = 3;
      while (best >= 0 && have[best] == 0) {
         best--;
      }
      int r = Math.min(6, Theme.radius());
      Draw.roundFill(g, x, y, this.cw, this.ch, r, over ? 0x26FFFFFF : 0x10FFFFFF);
      Draw.roundOutline(g, x, y, this.cw, this.ch, r, best < 0 ? 0x18FFFFFF : 0x80000000 | COLORS[best] & 0xFFFFFF);
      String[] name = this.lines(f.title);
      int room = this.ch - 14 - name.length * 9;
      float size = Math.max(12, Math.min(32, room - 4));
      float ix = x + (this.cw - size) / 2F, iy = y + 2 + (room - size) / 2F;
      g.pose().pushMatrix();
      g.pose().translate(ix, iy);
      g.pose().scale(size / 16F, size / 16F);
      g.item(icon(f, Math.max(0, best)), 0, 0);
      g.pose().popMatrix();
      if (best < 0) {
         Draw.roundFill(g, x + 1, y + 1, this.cw - 2, this.ch - 2, r, 0xA0181420); // not caught yet: faded
      }
      for (int i = 0; i < name.length; i++) {
         this.fit(g, name[i], x + this.cw / 2, y + this.ch - 12 - (name.length - i) * 9, this.cw - 4, best < 0 ? 0xFF6E6680 : nameColor(f));
      }
      for (int t = 0; t < 4; t++) {
         Draw.roundFill(g, x + this.cw / 2 - 17 + t * 9, y + this.ch - 9, 6, 6, 3, have[t] > 0 ? COLORS[t] : 0x20FFFFFF);
      }
   }

   /** Rarity colour, with the dark blue and purple brightened to read on the panel. */
   private static int nameColor(Fish f) {
      return switch (f.color) {
         case "§a" -> 0xFF6BE38A;
         case "§9" -> 0xFF7F95FF;
         case "§5" -> 0xFFC77DFF;
         case "§6" -> 0xFFFFC94D;
         default -> 0xFFFFFFFF;
      };
   }

   private static ItemStack icon(Fish f, int tier) {
      try {
         ItemRepo.Entry e = ItemRepo.get(f.name() + "_" + Fish.TIERS[tier]);
         if (e != null) {
            return e.stack();
         }
      } catch (Exception ignored) {
      }
      return new ItemStack(Items.TROPICAL_FISH);
   }

   /** A name on one line, or on two when the cell is too narrow. */
   private String[] lines(String s) {
      int cut = s.lastIndexOf(' ');
      return cut < 0 || Fonts.width(this.font, s) <= this.cw - 4 ? new String[]{s} : new String[]{s.substring(0, cut), s.substring(cut + 1)};
   }

   /** Centred text, made smaller when it's wider than maxW. */
   private void fit(GuiGraphicsExtractor g, String s, int cx, int y, int maxW, int color) {
      int w = Fonts.width(this.font, s);
      float k = Math.min(1, maxW / (float) Math.max(1, w));
      g.pose().pushMatrix();
      g.pose().translate(cx - w * k / 2, y + 4 * (1 - k));
      g.pose().scale(k, k);
      Fonts.text(g, this.font, s, 0, 0, color, false);
      g.pose().popMatrix();
   }

   private String status(TrophyCounts.Profile p) {
      if (TrophyCounts.loading()) {
         return "Loading your counts...";
      }
      if (TrophyCounts.error() != null) {
         return "§cCouldn't load from Hypixel: " + TrophyCounts.error() + "§r. Opening Odger's Trophy Fish menu works too";
      }
      if (p.synced == 0) {
         return HypixelStats.hasKey() ? "Press ↻ or open Odger's Trophy Fish menu to load your counts"
            : "Load your counts: /vibe hypixelkey <key>, or open Odger's Trophy Fish menu";
      }
      return "Hover a fish to see its tiers and how to catch it";
   }

   private static List<Component> tooltip(Fish f, TrophyCounts.Profile p) {
      int[] have = p.of(f);
      List<Component> out = new ArrayList<>();
      out.add(Component.literal(f.color + "§l" + f.title));
      out.add(Component.empty());
      for (int t = 0; t < 4; t++) {
         out.add(Component.literal(NAMES[t] + ": ").withColor(COLORS[t] & 0xFFFFFF)
            .append(Component.literal(have[t] > 0 ? "§a✔ §f" + number(have[t]) + " caught" : "§cNot caught")));
      }
      List<String> l = new ArrayList<>();
      l.add("§7Total: §f" + number(p.total(f)));
      l.add("");
      l.add("§eHow to get it");
      for (String h : f.how) {
         l.add("§7" + h);
      }
      l.add("§7Where: §f" + f.where + (f.where.equals("Anywhere") ? " on the Crimson Isle" : ""));
      l.add("§7Chance: §f" + f.chance);
      for (String s : l) {
         out.add(Component.literal(s));
      }
      return out;
   }

   private static String number(long n) {
      return String.format(Locale.US, "%,d", n);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
      if (Keys.button(e) == 0 && this.overRefresh(e.x(), e.y())) {
         TrophyCounts.refresh(true);
         return true;
      }
      return super.mouseClicked(e, doubled);
   }
}
