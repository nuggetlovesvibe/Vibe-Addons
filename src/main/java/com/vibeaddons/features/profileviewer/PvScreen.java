package com.vibeaddons.features.profileviewer;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeBaseScreen;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Compat;
import com.vibeaddons.core.util.Keys;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.profileviewer.PvPages.Page;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

/**
 * Profile Viewer window: pages down the left, the player and a search on top, the open page in the middle. Opens at once
 * and fills in when the data arrives; recently viewed players show straight away.
 */
public final class PvScreen extends VibeBaseScreen {
   private static final int MAX_W = 820;
   private static final int MAX_H = 470;
   private static final int HEADER = 30;
   /** Kept for the next time the viewer opens. */
   private static Page page = Page.OVERVIEW;

   private PvUi ui;
   private PvPages pages;
   private PvData.Entry entry;
   private PvData shown;
   private int profile;
   private EditBox player;
   private EditBox find;
   private boolean menuOpen;
   private boolean typing;
   private double scroll;
   private double scrollTo;
   private int contentH;
   private long openedPage = System.nanoTime();
   private long lastFrame = System.nanoTime();
   private String broken;
   private int x;
   private int y;
   private int w;
   private int h;
   private int nav;

   PvScreen(String name) {
      super(Component.literal("Profile Viewer"), null);
      this.entry = PvData.get(name, false);
      ItemRepo.load(false);
      SkyNetworth.load();
   }

   @Override
   protected void init() {
      super.init();
      if (this.ui == null) {
         this.ui = new PvUi(this.font);
         this.pages = new PvPages(this.ui, this::toTop);
      }
      this.w = Math.min(MAX_W, this.width - 16);
      this.h = Math.min(MAX_H, this.height - 16);
      this.x = (this.width - this.w) / 2;
      this.y = (this.height - this.h) / 2;
      this.nav = this.w >= 520 ? 104 : 28;
      this.player = this.box(this.player, 16, this.x + this.w - 28 - 116, this.y + 12, 104);
      this.find = this.box(this.find, 32, this.x + this.w - 28 - 116 - 126, this.y + 12, 106);
   }

   private EditBox box(EditBox old, int max, int bx, int by, int bw) {
      EditBox b = new EditBox(this.font, bx, by, bw, 10, Component.literal("Search"));
      b.setBordered(false);
      b.setMaxLength(max);
      if (old != null) {
         b.setValue(old.getValue());
      }
      this.addRenderableWidget(b);
      return b;
   }

   private void toTop() {
      this.scroll = 0;
      this.scrollTo = 0;
      this.openedPage = System.nanoTime();
   }

   private void open(Page p) {
      if (p != page) {
         page = p;
         this.pages.reset();
         this.find.setValue("");
         this.setFocused(null);
      }
      this.toTop();
   }

   private void view(String name) {
      this.entry = PvData.get(name, false);
      this.player.setValue("");
      this.setFocused(null);
      this.pages.reset();
      this.toTop();
   }

   private PvProfile current() {
      return this.shown.profiles().get(Math.min(this.profile, this.shown.profiles().size() - 1));
   }

   // ----- drawing -----
   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
      long now = System.nanoTime();
      float dt = Math.min(0.1F, (now - this.lastFrame) / 1e9F);
      this.lastFrame = now;
      if (this.entry.data != this.shown) {
         // New data: stay on the same profile if it's the same player.
         String keep = this.shown != null && this.entry.data != null && this.shown.uuid().equals(this.entry.data.uuid()) ? this.current().id : "";
         this.shown = this.entry.data;
         this.profile = this.shown == null ? 0 : this.shown.index(keep);
      }
      this.find.visible = page.search() != null && this.shown != null;
      this.textInput();
      this.ui.begin(g, mx, my);
      Theme.panel(g, this.x, this.y, this.w, this.h);
      this.nav();
      this.header();
      this.content(dt);
      super.extractRenderState(g, mx, my, pt);
      this.popups();
      this.ui.tooltips();
   }

   /** MC 26.3 only delivers typed characters while text input is started. */
   private void textInput() {
      boolean t = this.player.isFocused() || this.find.visible && this.find.isFocused();
      if (t != this.typing) {
         this.typing = t;
         if (t) {
            Compat.startTextInput(this);
         } else {
            Compat.stopTextInput(this);
         }
      }
   }

   private void nav() {
      Page[] all = Page.values();
      int row = Math.min(24, (this.h - 12) / all.length), ny = this.y + 6;
      this.ui.fill(this.x + 4, this.y + 4, this.nav, this.h - 8, Theme.radius() + 1, 0x1E000000);
      for (int i = 0; i < all.length; i++) {
         Page p = all[i];
         int ry = ny + i * row, rx = this.x + 6, rw = this.nav - 4;
         boolean on = p == page, hov = this.ui.over(rx, ry, rw, row);
         if (on || hov) {
            this.ui.fill(rx, ry, rw, row - 1, Math.min(6, Theme.radius()), on ? Theme.accent(0.24F) : 0x12FFFFFF);
         }
         if (on) {
            this.ui.fill(rx, ry + 3, 2, row - 7, 1, Theme.accent());
         }
         this.ui.icon(p.icon, rx + 7, ry + (row - 13) / 2, 12);
         if (this.nav > 40) {
            this.ui.text(p.title, rx + 24, ry + (row - 9) / 2, on || hov ? PvUi.WHITE : PvUi.DIM, rw - 28);
         } else {
            this.ui.tip(rx, ry, rw, row, "§f" + p.title);
         }
         this.ui.zone(rx, ry, rw, row, () -> this.open(p));
      }
   }

   private int left() {
      return this.x + this.nav + 12;
   }

   private void header() {
      int hx = this.left(), hy = this.y + 8;
      if (this.shown != null) {
         PvModel.face(this.ui, this.shown, hx, hy, 16);
         int max = this.find.visible ? this.find.getX() - 14 - hx - 110 : 200;
         this.ui.text(this.shown.name(), hx + 22, hy + 4, PvUi.WHITE, Math.max(40, max));
         int px = hx + 22 + Math.min(Math.max(40, max), this.ui.width(this.shown.name())) + 8;
         this.ui.pill(label(this.current()) + " ▼", this.menuOpen, px, hy, 16, () -> this.menuOpen = !this.menuOpen);
         this.menuX = px;
      }
      this.field(this.player, "Search a player...");
      if (this.find.visible) {
         this.field(this.find, page.search());
      }
      int rx = this.x + this.w - 26;
      this.ui.pill("↻", this.entry.loading, rx, hy, 18, 16, () -> this.entry = PvData.get(this.entry.name, true));
      this.ui.tip(rx, hy, 18, 16, this.entry.loading ? "§fLoading..." : "§fRefresh");
   }

   private int menuX;

   private static String label(PvProfile p) {
      return p.cute + switch (p.mode) {
         case "ironman" -> " (Ironman)";
         case "island" -> " (Stranded)";
         case "bingo" -> " (Bingo)";
         default -> "";
      };
   }

   private void field(EditBox b, String hint) {
      this.ui.fill(b.getX() - 6, b.getY() - 4, b.getWidth() + 12, 16, Math.min(5, Theme.radius()), b.isFocused() ? 0x26FFFFFF : 0x12FFFFFF);
      if (b.getValue().isEmpty() && !b.isFocused()) {
         this.ui.text(hint, b.getX(), b.getY(), PvUi.FAINT, b.getWidth());
      }
   }

   private void content(float dt) {
      int cx = this.left(), cy = this.y + HEADER, cw = this.w - (cx - this.x) - 10, ch = this.h - HEADER - 8;
      if (this.shown == null) {
         this.empty(cx, cy, cw, ch);
         return;
      }
      PvProfile p = this.current();
      p.work();
      int max = Math.max(0, this.contentH - ch);
      this.scrollTo = Math.max(0, Math.min(max, this.scrollTo));
      this.scroll += (this.scrollTo - this.scroll) * Theme.lerp(dt, 20);
      if (Math.abs(this.scroll - this.scrollTo) < 0.5) {
         this.scroll = this.scrollTo;
      }
      float t = Theme.get().animations ? (System.nanoTime() - this.openedPage) / 1e9F : 1;
      this.ui.grow = VibeScreen.ease(t / 0.4F);
      int slide = Math.round((1 - VibeScreen.ease(t / 0.18F)) * 8);
      this.pages.query = this.find.visible ? this.find.getValue().trim().toLowerCase(Locale.ROOT) : "";
      this.ui.clip(cx, cy, cw, ch);
      try {
         this.contentH = this.pages.draw(page, this.shown, p, cx, cy - (int) Math.round(this.scroll) + slide, cw - (max > 0 ? 6 : 0), ch);
      } catch (Exception e) {
         // One odd value in someone's data shouldn't take the other pages with it.
         this.ui.text("Couldn't show this page", cx + 8, cy + 8, PvUi.DIM);
         String key = page + "|" + e;
         if (!key.equals(this.broken)) {
            this.broken = key;
            LoggerFactory.getLogger("vibeaddons").warn("Profile Viewer page {} failed", page, e);
         }
      }
      this.ui.unclip();
      if (max > 0) {
         int bar = Math.max(16, ch * ch / Math.max(1, this.contentH));
         this.ui.fill(this.x + this.w - 9, cy + (int) ((ch - bar) * this.scroll / max), 3, bar, 1, 0x40FFFFFF);
      }
   }

   /** Nothing to show yet: a pulsing outline of the page while loading, or what went wrong. */
   private void empty(int cx, int cy, int cw, int ch) {
      if (this.entry.loading) {
         float pulse = 0.6F + 0.4F * (float) Math.sin(System.nanoTime() / 2.5e8);
         int c = VibeScreen.alpha(0x16FFFFFF, Math.round(pulse * 16) / 16F), hero = cw / 4, tw = (cw - hero - 5 * PvUi.GAP) / 5;
         this.ui.fill(cx, cy, hero, ch, 6, c);
         for (int i = 0; i < 5; i++) {
            this.ui.fill(cx + hero + PvUi.GAP + i * (tw + PvUi.GAP), cy, tw, PvUi.TILE, 6, c);
         }
         this.ui.fill(cx + hero + PvUi.GAP, cy + PvUi.TILE + PvUi.GAP, cw - hero - PvUi.GAP, ch - PvUi.TILE - PvUi.GAP, 6, c);
         this.ui.center("Loading " + this.entry.name + "...", cx + hero + (cw - hero) / 2, cy + ch / 2, PvUi.DIM);
         return;
      }
      String e = this.entry.error == null ? "" : this.entry.error;
      String[] text = switch (e) {
         case "unknown player" -> new String[]{"No player called " + this.entry.name, "Check the spelling and search again"};
         case "no profiles" -> new String[]{this.entry.name + " has no SkyBlock profiles", ""};
         case "API key rejected" -> new String[]{"Hypixel rejected your API key", "Get a new one at developer.hypixel.net, then /vibe hypixelkey <key>"};
         case "no API key" -> new String[]{"The profile viewer needs your own Hypixel API key", "Get one at developer.hypixel.net, then /vibe hypixelkey <key>"};
         case "API limit reached" -> new String[]{"Too many lookups right now", "Try again in a minute"};
         default -> new String[]{"Couldn't load " + this.entry.name, e};
      };
      this.ui.center(text[0], cx + cw / 2, cy + ch / 2 - 16, PvUi.WHITE);
      this.ui.center(text[1], cx + cw / 2, cy + ch / 2 - 3, PvUi.DIM);
      this.ui.pill("Try again", false, cx + cw / 2 - 32, cy + ch / 2 + 12, 64, 16, () -> this.entry = PvData.get(this.entry.name, true));
   }

   /** The profile list and recent players, over everything else. */
   private void popups() {
      if (this.menuOpen && this.shown != null) {
         List<PvProfile> l = this.shown.profiles();
         int pw = 90;
         for (PvProfile p : l) {
            pw = Math.max(pw, this.ui.width(label(p)) + 30);
         }
         int py = this.y + 26;
         Theme.popup(this.ui.g, this.menuX, py, pw, l.size() * 16 + 6);
         for (int i = 0; i < l.size(); i++) {
            int idx = i;
            this.option(label(l.get(i)), i == this.profile, this.menuX + 3, py + 3 + i * 16, pw - 6, () -> {
               this.profile = idx;
               this.pages.reset();
               this.toTop();
            });
         }
      } else if (this.player.isFocused() && this.player.getValue().isEmpty()) {
         List<PvData.Entry> recent = PvData.recent();
         int px = this.player.getX() - 6, pw = this.player.getWidth() + 12, py = this.y + 26;
         Theme.popup(this.ui.g, px, py, pw, recent.size() * 16 + 18);
         this.ui.text(recent.isEmpty() ? "Type a name, then Enter" : "Recent", px + 7, py + 5, PvUi.FAINT, pw - 12);
         for (int i = 0; i < recent.size(); i++) {
            PvData.Entry e = recent.get(i);
            this.option(e.name, e == this.entry, px + 3, py + 15 + i * 16, pw - 6, () -> this.view(e.name));
         }
      }
   }

   private void option(String s, boolean on, int ox, int oy, int ow, Runnable run) {
      if (on || this.ui.over(ox, oy, ow, 15)) {
         this.ui.fill(ox, oy, ow, 15, 3, on ? Theme.accent(0.35F) : 0x20FFFFFF);
      }
      this.ui.text(s, ox + 5, oy + 4, on ? PvUi.WHITE : PvUi.DIM, ow - 10);
      this.ui.zone(ox, oy, ow, 15, run);
   }

   // ----- input -----
   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      if (Keys.button(e) != 0) {
         return super.mouseClicked(e, dbl);
      }
      boolean menu = this.menuOpen;
      if (this.ui.click(e.x(), e.y())) {
         if (menu) {
            this.menuOpen = false;
         }
         return true;
      }
      this.menuOpen = false;
      if (super.mouseClicked(e, dbl)) {
         return true;
      }
      this.setFocused(null);
      return true;
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scrollTo -= sy * 28;
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      int k = e.key();
      if (e.isEscape()) {
         this.onClose();
         return true;
      }
      if (this.player.isFocused()) {
         if (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER) {
            String n = this.player.getValue().trim();
            if (n.matches("[A-Za-z0-9_]{1,16}")) {
               this.view(n);
            }
            return true;
         }
      } else if (!this.find.isFocused()) {
         Page[] all = Page.values();
         if (k == InputConstants.KEY_DOWN || k == InputConstants.KEY_UP) {
            this.open(all[Math.floorMod(page.ordinal() + (k == InputConstants.KEY_DOWN ? 1 : -1), all.length)]);
            return true;
         }
         if (k == InputConstants.KEY_LEFT || k == InputConstants.KEY_RIGHT) {
            this.pages.side(page, k == InputConstants.KEY_RIGHT ? 1 : -1);
            return true;
         }
      }
      return super.keyPressed(e);
   }

   @Override
   public void removed() {
      if (this.typing) {
         this.typing = false;
         Compat.stopTextInput(this);
      }
      super.removed();
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(null);
   }
}
