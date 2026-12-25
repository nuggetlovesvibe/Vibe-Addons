package com.vibeaddons.core.ui;

import com.vibeaddons.core.util.Keys;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureManager;
import com.vibeaddons.core.update.Updater;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Main menu (/vibe). A rounded window in the theme from the Settings tab (accent, background, opacity). The sidebar lists every
 * category with an on/total count; the content shows the selected category's modules as cards. A card is a
 * button: click it to turn the module on or off (switch on the right), click its gear (or right-click) for settings.
 * Search looks across all categories and matches module names, descriptions and setting names. A module found by
 * one of its settings shows that setting on its card; clicking the card opens the settings with it highlighted.
 */
public class VibeMenuScreen extends VibeBaseScreen {
   private static final int SIDEBAR_W = 136;
   private static final int HEADER_H = 34;
   private static final int FOOTER_H = 16;
   private static final int CARD_MIN_W = 180;
   private static final int CARD_H = 50;
   private int cardH = CARD_H;
   private static final int GAP = 10;
   private static final int CAT_TOP = 46;
   /** Default and smallest window size; drag an edge or corner to resize (saved in menu.json). */
   private static final int DEFAULT_W = 720;
   private static final int DEFAULT_H = 420;
   private static final int MIN_W = 460;
   private static final int MIN_H = 280;
   private static final int LABEL = 0xFF6E6680;

   /** Remembered between openings. */
   private static Category selected;

   private final Screen parent;
   private int wx;
   private int wy;
   private int ww;
   private int wh;
   private int cx;
   private int cy;
   private int cw;
   private int ch;
   private int rowH;
   private int updateY;
   private EditBox search;
   private String query = "";
   private double scroll = Theme.lastScroll();
   /** Scroll of the category list from before a search, to go back to when the search is cleared. */
   private double browseScroll;
   private int contentH;
   private long lastFrame = System.nanoTime();
   private float dt;
   private final List<Card> cards = new ArrayList<>();
   /** Setting labels per module, read once per menu opening on the first search. */
   private final Map<Feature, List<String>> settingLabels = new HashMap<>();
   private final float[] catHover = new float[Category.values().length];
   /** Edges being dragged to resize: 1 left, 2 right, 4 top, 8 bottom. */
   private int resizing;
   private double resizeX;
   private double resizeY;
   private int resizeW;
   private int resizeH;

   /** Opens the menu in the layout chosen in Settings. */
   public static Screen open(Screen parent) {
      return Theme.layout() == Theme.TABS ? new VibeTabsScreen(parent) : new VibeMenuScreen(parent);
   }

   public VibeMenuScreen(Screen parent) {
      super(Component.literal(VibeAddons.NAME), parent);
      this.parent = parent;
      if (selected == null) {
         Category last = Theme.lastCategory();
         selected = last != null && !FeatureManager.in(last).isEmpty() ? last : null;
      }
      if (selected == null) {
         selected = Category.values()[0];
         for (Category c : Category.values()) {
            if (!FeatureManager.in(c).isEmpty()) {
               selected = c;
               break;
            }
         }
      }
   }

   @Override
   protected void init() {
      this.search = new EditBox(this.font, 0, 0, 100, 12, Component.literal("Search"));
      this.search.setHint(Component.literal("§8Search modules & settings..."));
      this.search.setBordered(false);
      this.search.setValue(this.query);
      this.search.setResponder(v -> {
         if (!this.searching()) {
            this.browseScroll = this.scroll;
         }
         this.query = v;
         this.scroll = this.searching() ? 0.0 : this.browseScroll;
         this.layout();
      });
      this.addRenderableWidget(this.search);
      this.place();
   }

   /** Window size and position: the saved size, centred, clamped to the screen. */
   private void place() {
      Theme.Config t = Theme.get();
      this.ww = Math.max(Math.min(MIN_W, this.width - 16), Math.min(this.width - 16, t.menuW > 0 ? t.menuW : DEFAULT_W));
      this.wh = Math.max(Math.min(MIN_H, this.height - 16), Math.min(this.height - 16, t.menuH > 0 ? t.menuH : DEFAULT_H));
      this.wx = (this.width - this.ww) / 2;
      this.wy = (this.height - this.wh) / 2;
      this.cx = this.wx + SIDEBAR_W + 12;
      this.cy = this.wy + HEADER_H + 10;
      this.cw = this.ww - SIDEBAR_W - 24;
      this.ch = this.wh - HEADER_H - 14 - FOOTER_H;
      // Category rows shrink on small windows so the buttons at the bottom never overlap them.
      this.rowH = Math.max(11, Math.min(18, (this.wh - CAT_TOP - 86 - 36) / Category.values().length));
      int sw = Math.min(160, this.cw / 2 - 10);
      this.search.setX(this.wx + this.ww - sw - 14);
      this.search.setY(this.wy + 12);
      this.search.setWidth(sw);
      this.layout();
   }

   /** Window edges under the mouse: 1 left, 2 right, 4 top, 8 bottom (corners combine two). */
   private int edgeAt(double mx, double my) {
      int e = 0;
      boolean inY = my >= this.wy - 4 && my <= this.wy + this.wh + 4;
      boolean inX = mx >= this.wx - 4 && mx <= this.wx + this.ww + 4;
      if (inY && Math.abs(mx - this.wx) <= 4) {
         e |= 1;
      }
      if (inY && Math.abs(mx - (this.wx + this.ww)) <= 4) {
         e |= 2;
      }
      if (inX && Math.abs(my - this.wy) <= 3) {
         e |= 4;
      }
      if (inX && Math.abs(my - (this.wy + this.wh)) <= 4) {
         e |= 8;
      }
      return e;
   }

   private boolean searching() {
      return !this.query.isBlank();
   }

   private boolean nameMatches(Feature f) {
      String q = this.query.toLowerCase(Locale.ROOT).trim();
      return f.name.toLowerCase(Locale.ROOT).contains(q) || f.description.toLowerCase(Locale.ROOT).contains(q)
         || f.category.displayName.toLowerCase(Locale.ROOT).contains(q);
   }

   private List<String> settingsOf(Feature f) {
      return this.settingLabels.computeIfAbsent(f, k -> {
         try {
            return k.createSettingsScreen(null) instanceof VibeScreen vs ? vs.rowLabels() : List.of();
         } catch (Throwable t) {
            return List.of();
         }
      });
   }

   /** First setting of this module whose name contains the query, or null. */
   private String settingMatch(Feature f) {
      String q = this.query.toLowerCase(Locale.ROOT).trim();
      if (q.isEmpty()) {
         return null;
      }
      for (String l : this.settingsOf(f)) {
         if (l.toLowerCase(Locale.ROOT).contains(q) || Draw.title(l).toLowerCase(Locale.ROOT).contains(q)) {
            return l;
         }
      }
      return null;
   }

   private List<Feature> shown() {
      if (!this.searching()) {
         return FeatureManager.in(selected);
      }
      // Name matches first, then modules found only through a setting.
      List<Feature> out = new ArrayList<>();
      List<Feature> bySetting = new ArrayList<>();
      for (Category c : Category.values()) {
         if (c == Category.ALL) {
            continue;
         }
         for (Feature f : FeatureManager.in(c)) {
            if (this.nameMatches(f)) {
               out.add(f);
            } else if (this.settingMatch(f) != null) {
               bySetting.add(f);
            }
         }
      }
      out.addAll(bySetting);
      return out;
   }

   /** Positions in content space (0,0 = top-left of the scroll area). Keeps each card's animation state. */
   private void layout() {
      List<Card> old = new ArrayList<>(this.cards);
      this.cards.clear();
      boolean list = Theme.layout() == Theme.LIST;
      this.cardH = list ? 26 : (Theme.get().descriptions ? CARD_H : 28);
      int cols = list ? 1 : Math.max(1, (this.cw + GAP) / (CARD_MIN_W + GAP));
      int cardW = (this.cw - (cols - 1) * GAP) / cols;
      List<Feature> fs = this.shown();
      for (int i = 0; i < fs.size(); i++) {
         Feature f = fs.get(i);
         Card c = new Card(f, i % cols * (cardW + GAP), i / cols * (this.cardH + GAP), cardW);
         if (this.searching()) {
            c.setting = this.settingMatch(f);
            c.settingOnly = c.setting != null && !this.nameMatches(f);
         }
         for (Card o : old) {
            if (o.feature == f) {
               c.lit = o.lit;
               c.hover = o.hover;
            }
         }
         this.cards.add(c);
      }
      int rows = (fs.size() + cols - 1) / cols;
      this.contentH = Math.max(0, rows * (this.cardH + GAP) - GAP);
      this.clampScroll();
   }

   private void clampScroll() {
      this.scroll = Math.max(0.0, Math.min(this.scroll, Math.max(0, this.contentH - this.ch)));
   }

   private int sy(int contentY) {
      return this.cy + contentY - (int)Math.round(this.scroll);
   }

   private boolean inContent(double mx, double my) {
      return mx >= this.cx && mx < this.cx + this.cw && my >= this.cy && my < this.cy + this.ch;
   }

   private int catY(int i) {
      return this.wy + CAT_TOP + i * this.rowH;
   }

   private int catAt(double mx, double my) {
      if (mx < this.wx + 5 || mx >= this.wx + SIDEBAR_W - 5) {
         return -1;
      }
      for (int i = 0; i < Category.values().length; i++) {
         int y = this.catY(i);
         if (my >= y && my < y + this.rowH) {
            return i;
         }
      }
      return -1;
   }

   private static int onCount(List<Feature> fs) {
      int n = 0;
      for (Feature f : fs) {
         if (f.isEnabled()) {
            n++;
         }
      }
      return n;
   }

   // ---------------------------------------------------------------- drawing

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      long now = System.nanoTime();
      this.dt = Math.min(0.1F, (now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
      // Window in the chosen background, a slightly darker sidebar, thin separators.
      Theme.panel(g, this.wx, this.wy, this.ww, this.wh);
      Draw.roundFill(g, this.wx + 4, this.wy + 4, SIDEBAR_W - 8, this.wh - 8, Theme.radius() + 1, 0x1E000000);
      g.fill(this.wx + SIDEBAR_W, this.wy + 8, this.wx + SIDEBAR_W + 1, this.wy + this.wh - 8, 0x14FFFFFF);
      g.fill(this.wx + SIDEBAR_W + 10, this.wy + HEADER_H, this.wx + this.ww - 10, this.wy + HEADER_H + 1, 0x14FFFFFF);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      this.drawSidebar(g, mx, my);
      this.drawHeader(g);
      super.extractRenderState(g, mx, my, partialTick);
      this.drawContent(g, mx, my);
      this.drawResize(g, mx, my);
   }

   /** Accent marks on the edges you can drag to resize, and a grip in the bottom-right corner. */
   private void drawResize(GuiGraphicsExtractor g, int mx, int my) {
      int e = this.resizing != 0 ? this.resizing : this.edgeAt(mx, my);
      int col = Theme.accent(0.85F);
      int r = Theme.radius() + 4;
      if ((e & 1) != 0) {
         g.fill(this.wx, this.wy + r, this.wx + 1, this.wy + this.wh - r, col);
      }
      if ((e & 2) != 0) {
         g.fill(this.wx + this.ww - 1, this.wy + r, this.wx + this.ww, this.wy + this.wh - r, col);
      }
      if ((e & 4) != 0) {
         g.fill(this.wx + r, this.wy, this.wx + this.ww - r, this.wy + 1, col);
      }
      if ((e & 8) != 0) {
         g.fill(this.wx + r, this.wy + this.wh - 1, this.wx + this.ww - r, this.wy + this.wh, col);
      }
      int gx = this.wx + this.ww - 5;
      int gy = this.wy + this.wh - 5;
      int gc = e != 0 ? col : 0x40FFFFFF;
      for (int i = 0; i < 3; i++) {
         for (int j = 0; j <= i; j++) {
            g.fill(gx - j * 3, gy - (i - j) * 3, gx - j * 3 + 1, gy - (i - j) * 3 + 1, gc);
         }
      }
   }

   private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
      Font f = this.font;
      int x = this.wx + 10;
      Draw.roundFill(g, x, this.wy + 13, 7, 7, 3, Theme.accent());
      Fonts.text(g, f, "Vibe Addons", x + 11, this.wy + 13, -1, false);
      Fonts.text(g, f, "CATEGORIES", x, this.wy + CAT_TOP - 12, LABEL, false);
      int hovered = this.catAt(mx, my);
      Category[] cats = Category.values();
      for (int i = 0; i < cats.length; i++) {
         Category c = cats[i];
         int y = this.catY(i);
         boolean sel = c == selected && !this.searching();
         this.catHover[i] += ((i == hovered ? 1.0F : 0.0F) - this.catHover[i]) * Theme.lerp(this.dt, 18.0F);
         int rx = this.wx + 5;
         int rw = SIDEBAR_W - 10;
         if (sel) {
            Draw.roundFill(g, rx, y, rw, this.rowH - 1, Theme.radius(), Theme.accent(0.22F));
            Draw.roundFill(g, rx + 1, y + 3, 2, this.rowH - 7, 1, Theme.accent());
         } else if (this.catHover[i] > 0.01F) {
            Draw.roundFill(g, rx, y, rw, this.rowH - 1, Theme.radius(), VibeScreen.alpha(0x14FFFFFF, this.catHover[i]));
         }
         List<Feature> fs = FeatureManager.in(c);
         int ty = y + (this.rowH - 1 - 8) / 2;
         boolean icons = Theme.get().categoryIcons;
         if (icons) {
            Fonts.text(g, f, c.icon, x, ty, fs.isEmpty() && !sel ? VibeScreen.alpha(c.color, 0.45F) : c.color, false);
         }
         Fonts.text(g, f, c.displayName, icons ? x + 12 : x + 2, ty, sel || i == hovered ? VibeScreen.TEXT : (fs.isEmpty() ? LABEL : VibeScreen.TEXT_DIM), false);
         if (Theme.get().categoryCounts) {
            String count = onCount(fs) + "/" + fs.size();
            Fonts.text(g, f, count, this.wx + SIDEBAR_W - 10 - Fonts.width(f, count), ty, sel ? VibeScreen.ACCENT : LABEL, false);
         }
      }
      int y = this.catY(cats.length) + 8;
      Fonts.text(g, f, "CONFIGURATION", x, y, LABEL, false);
      y += 12;
      this.updateY = y;
      boolean hu = mx >= this.wx + 5 && mx < this.wx + SIDEBAR_W - 5 && my >= y - 3 && my < y + 10;
      drawUpdateButton(g, f, this.wx + 6, y - 4, SIDEBAR_W - 12, 16, hu);
      // Changelog, Settings and Edit GUI buttons, above the version.
      int ly = this.wy + this.wh - 86;
      boolean hl = this.overChangelog(mx, my);
      Draw.roundFill(g, this.wx + 6, ly, SIDEBAR_W - 12, 20, Theme.radius(), hl ? VibeScreen.HOVER : 0x14FFFFFF);
      Fonts.text(g, f, "≡", this.wx + 13, ly + 6, hl ? VibeScreen.ACCENT : VibeScreen.TEXT_DIM, false);
      Fonts.text(g, f, "Changelog", this.wx + 27, ly + 6, hl ? VibeScreen.TEXT : VibeScreen.TEXT_DIM, false);
      int sy = this.wy + this.wh - 62;
      boolean hs = this.overSettings(mx, my);
      Draw.roundFill(g, this.wx + 6, sy, SIDEBAR_W - 12, 20, Theme.radius(), hs ? VibeScreen.HOVER : 0x14FFFFFF);
      Fonts.text(g, f, "⚙", this.wx + 13, sy + 6, hs ? VibeScreen.ACCENT : VibeScreen.TEXT_DIM, false);
      Fonts.text(g, f, "Settings", this.wx + 27, sy + 6, hs ? VibeScreen.TEXT : VibeScreen.TEXT_DIM, false);
      int by = this.wy + this.wh - 38;
      boolean he = this.overEditGui(mx, my);
      Draw.roundFill(g, this.wx + 6, by, SIDEBAR_W - 12, 20, Theme.radius(), he ? VibeScreen.HOVER : 0x14FFFFFF);
      drawEditIcon(g, this.wx + 11, by + 5, he);
      Fonts.text(g, f, "Edit GUI", this.wx + 27, by + 6, he ? VibeScreen.TEXT : VibeScreen.TEXT_DIM, false);
      Fonts.text(g, f, "V" + VibeAddons.version(), x, this.wy + this.wh - 15, LABEL, false);
   }

   /** Update status as a button, shared by every menu layout. */
   static void drawUpdateButton(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, boolean hover) {
      boolean attention = Updater.state() == Updater.State.AVAILABLE || Updater.state() == Updater.State.READY;
      String upd = switch (Updater.state()) {
         case AVAILABLE -> "Update to V" + Updater.latestVersion();
         case DOWNLOADING -> "Downloading...";
         case READY -> "Restart to update";
         case CHECKING -> "Checking...";
         case UP_TO_DATE -> "Up to date";
         case FAILED -> "Check failed, retry";
         default -> "Check for updates";
      };
      int bg = attention ? Theme.accent(hover ? 0.55F : 0.35F) : hover ? VibeScreen.HOVER : 0x14FFFFFF;
      Draw.roundFill(g, x, y, w, h, Theme.radius(), bg);
      if (attention) {
         Draw.roundOutline(g, x, y, w, h, Theme.radius(), Theme.accent());
      }
      int col = attention ? 0xFFFFFFFF : Updater.state() == Updater.State.FAILED ? 0xFFFF7777 : hover ? VibeScreen.TEXT : VibeScreen.TEXT_DIM;
      String label = "↻ " + upd;
      while (label.length() > 3 && Fonts.width(f, label) > w - 8) {
         label = label.substring(0, label.length() - 1);
      }
      Fonts.text(g, f, label, x + (w - Fonts.width(f, label)) / 2, y + (h - 8) / 2, col, false);
   }

   static void clickUpdate() {
      switch (Updater.state()) {
         case AVAILABLE -> Updater.downloadAndInstallAsync();
         case READY -> Updater.restartNow();
         case CHECKING, DOWNLOADING -> {
         }
         default -> Updater.checkAsync();
      }
   }

   private boolean overChangelog(double mx, double my) {
      int ly = this.wy + this.wh - 86;
      return mx >= this.wx + 6 && mx < this.wx + SIDEBAR_W - 6 && my >= ly && my < ly + 20;
   }

   private boolean overSettings(double mx, double my) {
      int sy = this.wy + this.wh - 62;
      return mx >= this.wx + 6 && mx < this.wx + SIDEBAR_W - 6 && my >= sy && my < sy + 20;
   }

   private boolean overEditGui(double mx, double my) {
      int by = this.wy + this.wh - 38;
      return mx >= this.wx + 6 && mx < this.wx + SIDEBAR_W - 6 && my >= by && my < by + 20;
   }

   /** 11x11 blueprint grid with a pencil drawing across it. */
   private void drawEditIcon(GuiGraphicsExtractor g, int x, int y, boolean hover) {
      int grid = hover ? 0xFF6FA8DC : 0xFF4A78A8;
      g.fill(x, y, x + 11, y + 11, hover ? 0xFF1C3A5E : 0xFF14283F);
      for (int i = 0; i <= 10; i += 5) {
         g.fill(x + i, y, x + i + 1, y + 11, grid);
         g.fill(x, y + i, x + 11, y + i + 1, grid);
      }
      // Pencil: diagonal body from bottom-left to top-right, pink eraser at the end, dark tip.
      int body = hover ? 0xFFFFD866 : 0xFFE8C14F;
      for (int i = 0; i < 7; i++) {
         g.fill(x + 2 + i, y + 8 - i, x + 4 + i, y + 9 - i, body);
      }
      g.fill(x + 9, y + 1, x + 11, y + 2, 0xFFF08CB4);
      g.fill(x + 1, y + 9, x + 2, y + 10, 0xFF202020);
   }

   private void drawHeader(GuiGraphicsExtractor g) {
      int x = this.wx + SIDEBAR_W + 12;
      int y = this.wy + 13;
      String title = this.searching() ? "Search" : selected.displayName;
      Fonts.text(g, this.font, title, x, y, -1, true);
      int sep = x + Fonts.width(this.font, title) + 8;
      g.fill(sep, y - 1, sep + 1, y + 9, 0x40FFFFFF);
      int on = 0;
      for (Card c : this.cards) {
         if (c.feature.isEnabled()) {
            on++;
         }
      }
      String sub = this.cards.size() + (this.cards.size() == 1 ? " module" : " modules") + " · " + on + " on";
      Fonts.text(g, this.font, sub, sep + 8, y, VibeScreen.TEXT_DIM, false);
      int bx = this.search.getX() - 6;
      Draw.roundFill(g, bx - 10, this.wy + 9, this.search.getWidth() + 18, 16, 8, 0x1AFFFFFF);
      Draw.roundOutline(g, bx - 10, this.wy + 9, this.search.getWidth() + 18, 16, 8, this.search.isFocused() ? Theme.accent(0.8F) : 0x1FFFFFFF);
      Fonts.text(g, this.font, "⌕", bx - 6, this.wy + 13, VibeScreen.TEXT_DIM, false);
   }

   private static int mix(int a, int b, float t) {
      return Theme.mix(a, b, t);
   }

   private void drawContent(GuiGraphicsExtractor g, int mx, int my) {
      Font f = this.font;
      g.enableScissor(this.cx - 3, this.cy - 2, this.cx + this.cw + 3, this.cy + this.ch + 2);
      boolean inside = this.inContent(mx, my);
      float k = Theme.lerp(this.dt, 14.0F);
      Card tipCard = null;
      for (Card c : this.cards) {
         int x = this.cx + c.x;
         int y = this.sy(c.y);
         boolean on = c.feature.isEnabled();
         c.lit += ((on ? 1.0F : 0.0F) - c.lit) * k;
         if (y + this.cardH < this.cy - 2 || y > this.cy + this.ch + 2) {
            continue;
         }
         boolean hover = inside && mx >= x && mx < x + c.w && my >= y && my < y + this.cardH;
         boolean gearHover = hover && c.hasSettings && mx >= x + c.w - 41 && mx < x + c.w - 26 && my < y + 20;
         c.hover += ((hover ? 1.0F : 0.0F) - c.hover) * Theme.lerp(this.dt, 18.0F);
         if (hover) {
            if (c.hoverSince == 0L) {
               c.hoverSince = System.currentTimeMillis();
            }
            tipCard = c;
         } else {
            c.hoverSince = 0L;
         }
         float l = c.lit;
         int r = Theme.radius() + 2;
         Theme.StyleDef st = Theme.styleDef();
         int body = mix(mix(st.body(), st.bodyHover(), c.hover), mix(st.body(), Theme.accent(st.onAlpha()), st.onMix()), l);
         Draw.roundFill(g, x, y, c.w, this.cardH, r, body);
         // Hover highlight on top of the body, so it still shows when the module is on.
         if (c.hover > 0.02F) {
            Draw.roundFill(g, x, y, c.w, this.cardH, r, VibeScreen.alpha(0x16FFFFFF, c.hover));
         }
         if (st.glow() && (l > 0.02F || c.hover > 0.02F)) {
            Draw.roundOutline(g, x - 1, y - 1, c.w + 2, this.cardH + 2, r + 1, VibeScreen.alpha(l > 0.5F ? Theme.accent(0.30F) : 0x18FFFFFF, Math.max(l, c.hover)));
         }
         int outline = mix(mix(st.outline(), st.outlineHover(), c.hover), Theme.accent(st.outlineOn()), l);
         if (c.hover > 0.02F) {
            outline = mix(outline, l > 0.5F ? Theme.accentLight() : 0x70FFFFFF, c.hover * 0.6F);
         }
         if ((outline >>> 24) != 0) {
            Draw.roundOutline(g, x, y, c.w, this.cardH, r, outline);
         }
         if (l > 0.02F) {
            // On: accent outline and side bar in every style, so lit cards stand out clearly.
            Draw.roundOutline(g, x, y, c.w, this.cardH, r, Theme.accent(0.9F * l));
            g.fill(x + 1, y + Math.min(r, 3) + 1, x + 3, y + this.cardH - Math.min(r, 3) - 1, Theme.accent(l));
         }
         if (l < 0.98F) {
            // Off: dimmed.
            Draw.roundFill(g, x, y, c.w, this.cardH, r, VibeScreen.alpha(0x50000000, (1.0F - l) * (1.0F - c.hover * 0.5F)));
         }
         // Category dot.
         Draw.roundFill(g, x + 9, y + 9, 5, 5, 2, VibeScreen.alpha(c.feature.category.color, 0.55F + 0.45F * l));
         // On/off switch.
         int sw = 16;
         int sx = x + c.w - 8 - sw;
         Draw.roundFill(g, sx, y + 7, sw, 9, 4, mix(0x33FFFFFF, Theme.accent(), l));
         Draw.roundFill(g, sx + 1 + Math.round((sw - 9) * VibeScreen.ease(l)), y + 8, 7, 7, 3, 0xFFFFFFFF);
         int nameCol = mix(0xFF7E7E8C, 0xFFFFFFFF, Math.max(l, c.hover * 0.6F));
         int nameW = c.w - 20 - sw - 12 - (c.hasSettings ? 18 : 0);
         String name = Draw.title(c.feature.name);
         // While searching, the category sits on the title line: "Name || Category".
         String catTag = this.searching() ? " || " + c.feature.category.displayName : "";
         int catW = catTag.isEmpty() ? 0 : Fonts.width(f, catTag);
         if (catW > 0 && nameW - catW >= 30) {
            nameW -= catW;
         } else {
            catTag = "";
            catW = 0;
         }
         if (Fonts.width(f, name) > nameW) {
            while (name.length() > 1 && Fonts.width(f, name + "...") > nameW) {
               name = name.substring(0, name.length() - 1);
            }
            name = name.trim() + "...";
         }
         Fonts.text(g, f, name, x + 19, y + 8, nameCol, false);
         if (catW > 0) {
            Fonts.text(g, f, catTag, x + 19 + Fonts.width(f, name), y + 8, VibeScreen.alpha(c.feature.category.color, 0.55F + 0.45F * Math.max(l, c.hover)), false);
         }
         if (c.hasSettings) {
            int gx = sx - 15;
            if (gearHover) {
               Draw.roundFill(g, gx - 2, y + 5, 13, 13, 6, 0x24FFFFFF);
            }
            Fonts.text(g, f, "⚙", gx + 1, y + 8, gearHover ? VibeScreen.ACCENT : mix(0xFF707080, 0xFFD8D8E4, l), false);
         }
         if (c.setting != null && this.cardH >= CARD_H) {
            String line = "⚙ " + Draw.title(c.setting);
            int maxW = c.w - 16;
            while (line.length() > 3 && Fonts.width(f, line) > maxW) {
               line = line.substring(0, line.length() - 1);
            }
            Fonts.text(g, f, line, x + 9, y + 22, Theme.accentLight(), false);
         } else if (c.setting != null) {
            String line = "⚙ " + Draw.title(c.setting);
            int lx = x + 19 + Fonts.width(f, name) + catW + 10;
            int maxW = sx - (c.hasSettings ? 17 : 2) - 8 - lx;
            while (line.length() > 3 && Fonts.width(f, line) > maxW) {
               line = line.substring(0, line.length() - 1);
            }
            if (maxW > 20) {
               Fonts.text(g, f, line, lx, y + 8, Theme.accentLight(), false);
            }
         } else if (Theme.get().descriptions && this.cardH >= CARD_H) {
            int descCol = mix(LABEL, VibeScreen.TEXT_DIM, Math.max(l, c.hover));
            if (c.desc == null) {
               c.desc = wrap(Draw.title(c.feature.description), c.w - 16, 2);
            }
            List<String> desc = c.desc;
            for (int i = 0; i < desc.size(); i++) {
               Fonts.text(g, f, desc.get(i), x + 9, y + 22 + i * 10, descCol, false);
            }
         }
      }
      if (this.cards.isEmpty()) {
         String none = this.searching() ? "No modules or settings match \"" + this.query + "\"" : "No " + selected.displayName + " modules yet";
         Fonts.text(g, f, none, this.cx + (this.cw - Fonts.width(f, none)) / 2, this.cy + 24, VibeScreen.TEXT_DIM, false);
      }
      g.disableScissor();
      // Full description after hovering any card for a second.
      if (tipCard != null && System.currentTimeMillis() - tipCard.hoverSince >= 1000L) {
         String full = Draw.title(tipCard.feature.description);
         if (!full.isBlank()) {
            List<String> lines = this.wrap(full, 180, 8);
            int tw = 0;
            for (String ln : lines) {
               tw = Math.max(tw, Fonts.width(f, ln));
            }
            int th = lines.size() * 10 + 8;
            int tx = Math.min(mx + 10, this.width - tw - 14);
            int ty = Math.min(my + 10, this.height - th - 4);
            g.nextStratum();
            Draw.roundFill(g, tx, ty, tw + 12, th, 5, 0xF0101016);
            Draw.roundOutline(g, tx, ty, tw + 12, th, 5, Theme.accent(0.6F));
            for (int i = 0; i < lines.size(); i++) {
               Fonts.text(g, f, lines.get(i), tx + 6, ty + 5 + i * 10, VibeScreen.TEXT, false);
            }
         }
      }
      if (this.contentH > this.ch) {
         int thumbH = Math.max(14, this.ch * this.ch / this.contentH);
         int thumbY = this.cy + (int)Math.round((this.ch - thumbH) * (this.scroll / (this.contentH - this.ch)));
         Draw.roundFill(g, this.wx + this.ww - 5, thumbY, 2, thumbH, 1, Theme.accent(0.6F));
      }
      String hint = "Click to turn on or off  ·  ⚙ or right-click for settings  ·  Drag the edges to resize";
      if (Fonts.width(f, hint) > this.cw) {
         hint = "Click to toggle  ·  ⚙ = settings";
      }
      Fonts.text(g, f, hint, this.cx, this.wy + this.wh - FOOTER_H + 1, LABEL, false);
   }

   /** Word-wraps to at most maxLines, ending with "..." if cut. */
   private List<String> wrap(String text, int width, int maxLines) {
      List<String> out = new ArrayList<>();
      StringBuilder line = new StringBuilder();
      String[] words = text.split(" ");
      for (int i = 0; i < words.length; i++) {
         String next = line.isEmpty() ? words[i] : line + " " + words[i];
         if (Fonts.width(this.font, next) <= width) {
            line.setLength(0);
            line.append(next);
            continue;
         }
         if (out.size() == maxLines - 1) {
            String cut = line + " " + words[i];
            while (!cut.isEmpty() && Fonts.width(this.font, cut + "...") > width) {
               cut = cut.substring(0, cut.length() - 1);
            }
            out.add(cut.trim() + "...");
            return out;
         }
         out.add(line.toString());
         line.setLength(0);
         line.append(words[i]);
      }
      if (!line.isEmpty() && out.size() < maxLines) {
         out.add(line.toString());
      }
      return out;
   }

   // ---------------------------------------------------------------- input

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      int edge = Keys.button(e) == 0 ? this.edgeAt(mx, my) : 0;
      if (edge != 0) {
         this.resizing = edge;
         this.resizeX = mx;
         this.resizeY = my;
         this.resizeW = this.ww;
         this.resizeH = this.wh;
         return true;
      }
      // The whole drawn pill is the search bar, not just the (smaller) text box inside it.
      int bx = this.search.getX() - 16;
      if (mx >= bx && mx <= bx + this.search.getWidth() + 18 && my >= this.wy + 9 && my <= this.wy + 25) {
         this.setFocused(this.search);
         this.search.setFocused(true);
         if (mx >= this.search.getX()) {
            this.search.mouseClicked(e, doubleClick);
         }
         return true;
      }
      if (super.mouseClicked(e, doubleClick)) {
         return true;
      }
      this.search.setFocused(false);
      this.setFocused(null);
      if (this.overChangelog(mx, my)) {
         this.minecraft.gui.setScreen(new ChangelogScreen(this));
         return true;
      }
      if (this.overSettings(mx, my)) {
         this.minecraft.gui.setScreen(new MenuSettingsScreen(this));
         return true;
      }
      if (this.overEditGui(mx, my)) {
         this.minecraft.gui.setScreen(new com.vibeaddons.core.hud.HudEditorScreen(this));
         return true;
      }
      int cat = this.catAt(mx, my);
      if (cat >= 0) {
         selected = Category.values()[cat];
         this.scroll = 0.0;
         this.browseScroll = 0.0;
         if (this.searching()) {
            this.search.setValue("");
         } else {
            this.layout();
         }
         return true;
      }
      if (mx >= this.wx + 5 && mx < this.wx + SIDEBAR_W - 5 && my >= this.updateY - 4 && my < this.updateY + 12) {
         clickUpdate();
         return true;
      }
      if (this.inContent(mx, my)) {
         for (Card c : this.cards) {
            int x = this.cx + c.x;
            int y = this.sy(c.y);
            if (mx >= x && mx < x + c.w && my >= y && my < y + this.cardH) {
               Screen settings = c.hasSettings ? c.feature.createSettingsScreen(this) : null;
               if (settings instanceof VibeScreen vs && c.setting != null) {
                  vs.highlight(c.setting);
               }
               boolean gear = settings != null && mx >= x + c.w - 41 && mx < x + c.w - 26 && my < y + 20;
               // Found only through a setting: clicking the card (not its switch) goes straight to that setting.
               boolean toSetting = c.settingOnly && settings != null && mx < x + c.w - 8 - 16 - 2;
               if (gear || toSetting || (Keys.button(e) == 1 && settings != null)) {
                  this.minecraft.gui.setScreen(settings);
               } else if (Keys.button(e) == 0) {
                  c.feature.setEnabled(!c.feature.isEnabled());
               }
               return true;
            }
         }
      }
      return false;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.resizing != 0) {
         // The window stays centred, so it grows by twice the drag to keep the edge under the mouse.
         Theme.Config t = Theme.get();
         int ddx = (int)Math.round((e.x() - this.resizeX) * 2);
         int ddy = (int)Math.round((e.y() - this.resizeY) * 2);
         if ((this.resizing & 1) != 0) {
            t.menuW = this.resizeW - ddx;
         } else if ((this.resizing & 2) != 0) {
            t.menuW = this.resizeW + ddx;
         }
         if ((this.resizing & 4) != 0) {
            t.menuH = this.resizeH - ddy;
         } else if ((this.resizing & 8) != 0) {
            t.menuH = this.resizeH + ddy;
         }
         t.menuW = Math.max(MIN_W, Math.min(this.width - 16, t.menuW));
         t.menuH = Math.max(MIN_H, Math.min(this.height - 16, t.menuH));
         this.place();
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.resizing != 0) {
         this.resizing = 0;
         Theme.save();
         return true;
      }
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.inContent(mx, my)) {
         this.scroll -= sy * 24.0;
         this.clampScroll();
         return true;
      }
      int cat = this.catAt(mx, my);
      if (cat >= 0 && !this.searching()) {
         int n = Category.values().length;
         selected = Category.values()[Math.floorMod(selected.ordinal() + (sy < 0 ? 1 : -1), n)];
         this.scroll = 0.0;
         this.layout();
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public void removed() {
      Theme.rememberPlace(selected, this.searching() ? this.browseScroll : this.scroll);
      super.removed();
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }

   private static final class Card {
      final Feature feature;
      final int x;
      final int y;
      final int w;
      final boolean hasSettings;
      float hover;
      float lit;
      /** Wrapped description, worked out once instead of every frame. */
      List<String> desc;
      /** Setting that matched the search, or null. */
      String setting;
      /** True when the module was found only through {@link #setting}. */
      boolean settingOnly;
      /** When the mouse started hovering this card (0 = not hovered). */
      long hoverSince;

      Card(Feature feature, int x, int y, int w) {
         this.feature = feature;
         this.hasSettings = feature.createSettingsScreen(null) != null;
         this.x = x;
         this.y = y;
         this.w = w;
         this.lit = feature.isEnabled() ? 1.0F : 0.0F;
      }
   }
}
