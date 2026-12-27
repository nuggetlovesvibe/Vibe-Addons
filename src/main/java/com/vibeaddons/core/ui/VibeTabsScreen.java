package com.vibeaddons.core.ui;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * "Tabs" menu layout: category tabs across the top, a filter row under them, the module list on the left and the
 * selected module's details on the right, Edit HUDs at the bottom left. Left-click a module to toggle it,
 * right-click to show it on the right.
 */
public class VibeTabsScreen extends VibeBaseScreen {
   private static final int TOP_H = 28;
   private static final int SUB_H = 22;
   private static final int LIST_W = 150;
   private static final int ROW_H = 16;
   private static final int LABEL = 0xFF6E6680;
   private static final String[] FILTERS = {"All", "Enabled", "Disabled"};

   private static Category selected;
   private static int filter;
   private static Feature focused;
   private static String query = "";

   private final Screen parent;
   private int wx;
   private int wy;
   private int ww;
   private int wh;
   private int listTop;
   private int listH;
   private double scroll = query.isBlank() ? Theme.lastScroll() : 0.0;
   /** Scroll of the category list from before a search, to go back to when the search is cleared. */
   private double browseScroll = Theme.lastScroll();
   private List<Feature> shown = List.of();
   private final List<int[]> tabBoxes = new ArrayList<>();
   private final List<int[]> filterBoxes = new ArrayList<>();
   private long lastFrame = System.nanoTime();
   private Feature tipFeature;
   private long tipSince;
   private Feature tipLinesFor;
   private List<String> tipLines = List.of();
   /** The focused module's settings, drawn in the right panel. */
   private VibeScreen embed;
   private Feature descFor;
   private List<String> descLines = List.of();
   private float dt;
   private EditBox search;
   /** Setting labels per module, read once per menu opening on the first search. */
   private final Map<Feature, List<String>> settingLabels = new HashMap<>();

   public VibeTabsScreen(Screen parent) {
      super(Component.literal(VibeAddons.NAME), parent);
      this.parent = parent;
      if (selected == null) {
         Category last = Theme.lastCategory();
         selected = last == null ? Category.ALL : last;
      }
   }

   @Override
   protected void init() {
      this.ww = Math.min(this.width - 20, 680);
      this.wh = Math.min(this.height - 20, 380);
      this.wx = (this.width - this.ww) / 2;
      this.wy = (this.height - this.wh) / 2;
      this.listTop = this.wy + TOP_H + SUB_H + 4;
      this.listH = this.wh - TOP_H - SUB_H - 4 - 70;
      int sw = Math.min(130, (this.ww - 260) / 2);
      this.search = new EditBox(this.font, this.wx + this.ww - sw - 16, this.wy + TOP_H + 6, sw, 12, Component.literal("Search"));
      this.search.setHint(Component.literal("§8Search modules & settings..."));
      this.search.setBordered(false);
      this.search.setValue(query);
      this.search.setResponder(v -> {
         if (!this.searching()) {
            this.browseScroll = this.scroll;
         }
         query = v;
         this.scroll = this.searching() ? 0.0 : this.browseScroll;
         this.refresh();
      });
      this.addRenderableWidget(this.search);
      this.refresh();
      this.focus(focused);
   }

   private boolean searching() {
      return !query.isBlank();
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

   /** First setting of this module whose name contains the search, or null. */
   private String settingMatch(Feature f) {
      String q = query.toLowerCase(Locale.ROOT).trim();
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

   private boolean matches(Feature f) {
      String q = query.toLowerCase(Locale.ROOT).trim();
      return f.name.toLowerCase(Locale.ROOT).contains(q) || f.description.toLowerCase(Locale.ROOT).contains(q)
         || f.category.displayName.toLowerCase(Locale.ROOT).contains(q) || this.settingMatch(f) != null;
   }

   private void refresh() {
      List<Feature> out = new ArrayList<>();
      // A search looks across every category.
      for (Feature f : this.searching() ? FeatureManager.all() : FeatureManager.in(selected)) {
         if ((filter == 0 || (filter == 1) == f.isEnabled()) && (!this.searching() || this.matches(f))) {
            out.add(f);
         }
      }
      this.shown = out;
      this.scroll = Math.max(0.0, Math.min(this.scroll, Math.max(0, this.shown.size() * ROW_H - this.listH)));
   }

   private int rowAt(double mx, double my) {
      if (mx < this.wx + 4 || mx >= this.wx + LIST_W || my < this.listTop || my >= this.listTop + this.listH) {
         return -1;
      }
      int i = (int)((my - this.listTop + this.scroll) / ROW_H);
      return i >= 0 && i < this.shown.size() ? i : -1;
   }

   private boolean in(int[] b, double mx, double my) {
      return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
   }

   private int[] editBox() {
      return new int[]{this.wx + 8, this.wy + this.wh - 24, LIST_W - 16, 16};
   }

   private int[] changelogBox() {
      return new int[]{this.wx + 8, this.wy + this.wh - 64, LIST_W - 16, 16};
   }

   private int[] updateBox() {
      return new int[]{this.wx + 8, this.wy + this.wh - 44, LIST_W - 16, 16};
   }

   private int[] settingsBox() {
      return new int[]{this.wx + this.ww - 26, this.wy + 6, 18, 16};
   }

   private int[] toggleBox() {
      return new int[]{this.wx + this.ww - 34, this.wy + TOP_H + SUB_H + 14, 16, 9};
   }

   private boolean inDetails(double mx, double my) {
      return mx >= this.wx + LIST_W + 6 && my >= this.wy + TOP_H + SUB_H;
   }

   /** Shows a module's settings inside the right panel (or just its description when it has none). */
   private void focus(Feature fe) {
      this.focus(fe, false);
   }

   private void focus(Feature fe, boolean clicked) {
      if (this.embed != null) {
         this.embed.save();
      }
      focused = fe;
      this.embed = null;
      Screen s = fe == null ? null : fe.createSettingsScreen(this);
      if (s instanceof VibeScreen vs) {
         int top = this.wy + TOP_H + SUB_H + 30;
         int x = this.wx + LIST_W + 12;
         int right = this.wx + this.ww - 8;
         if (vs.cardWouldNotFit(x, right)) {
            if (!clicked || this.minecraft == null) {
               return;
            }
            // Screens with a side card (cape wardrobe, galaxy preview) need the room: open them full size.
            this.minecraft.gui.setScreen(s);
            return;
         }
         String hit = this.searching() ? this.settingMatch(fe) : null;
         if (hit != null) {
            vs.highlight(hit);
         }
         vs.embed(this, x, top, this.wy + this.wh - 6 - top, right);
         this.embed = vs;
      }
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      long now = System.nanoTime();
      this.dt = Math.min(0.1F, (now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      Theme.refresh();
      Theme.dim(g, this.width, this.height);
      Theme.panel(g, this.wx, this.wy, this.ww, this.wh);
      g.fill(this.wx + 8, this.wy + TOP_H, this.wx + this.ww - 8, this.wy + TOP_H + 1, 0x18FFFFFF);
      g.fill(this.wx + 8, this.wy + TOP_H + SUB_H, this.wx + this.ww - 8, this.wy + TOP_H + SUB_H + 1, 0x18FFFFFF);
      g.fill(this.wx + LIST_W + 4, this.wy + TOP_H + SUB_H + 6, this.wx + LIST_W + 5, this.wy + this.wh - 8, 0x18FFFFFF);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      int embedMx = mx;
      int embedMy = my;
      if (this.embed != null && this.embed.overDropdown(mx, my)) {
         // Nothing under an open list lights up or shows its description.
         mx = -1000;
         my = -1000;
      }
      super.extractRenderState(g, mx, my, partialTick);
      Font f = this.font;
      int r = Theme.radius();
      // Top tabs: icon + label pills, the active one tinted. Labels drop to icons when space is short.
      Category[] cats = Category.values();
      this.tabBoxes.clear();
      int avail = this.ww - 50;
      boolean icons = Theme.get().categoryIcons;
      int iconW = icons ? 11 : 0;
      int full = 0;
      for (Category c : cats) {
         full += Fonts.width(f, c.displayName.toUpperCase(java.util.Locale.ROOT)) + 15 + iconW;
      }
      // Without icons the labels always show (squeezed if needed), since there's nothing else to click.
      boolean labels = full <= avail || !icons;
      int total = 0;
      for (Category c : cats) {
         total += (labels ? Fonts.width(f, c.displayName.toUpperCase(java.util.Locale.ROOT)) + 11 + iconW : 18) + 4;
      }
      int tx = this.wx + Math.max(8, (this.ww - 30 - total) / 2);
      for (Category c : cats) {
         int w = labels ? Fonts.width(f, c.displayName.toUpperCase(java.util.Locale.ROOT)) + 11 + iconW : 18;
         int[] b = {tx, this.wy + 6, w, 16};
         this.tabBoxes.add(b);
         boolean sel = c == selected;
         boolean hov = this.in(b, mx, my);
         if (sel) {
            Draw.roundFill(g, b[0], b[1], b[2], b[3], r + 2, Theme.accent(0.28F));
         } else if (hov) {
            Draw.roundFill(g, b[0], b[1], b[2], b[3], r + 2, 0x14FFFFFF);
         }
         if (icons) {
            Fonts.text(g, f, c.icon, tx + 6, b[1] + 4, sel ? Theme.accentLight() : c.color, false);
         }
         if (labels) {
            Fonts.text(g, f, c.displayName.toUpperCase(java.util.Locale.ROOT), tx + 6 + iconW, b[1] + 4, sel ? 0xFFFFFFFF : VibeScreen.TEXT_DIM, false);
         }
         tx += w + 4;
      }
      int[] sb = this.settingsBox();
      boolean hs = this.in(sb, mx, my);
      if (hs) {
         Draw.roundFill(g, sb[0], sb[1], sb[2], sb[3], r + 2, 0x20FFFFFF);
      }
      Fonts.text(g, f, "⚙", sb[0] + 5, sb[1] + 4, hs ? Theme.accentLight() : VibeScreen.TEXT_DIM, false);
      // Filter row.
      this.filterBoxes.clear();
      int fw = 0;
      for (String s : FILTERS) {
         fw += Fonts.width(f, s) + 16 + 6;
      }
      int fx = this.wx + Math.max(8, (this.search.getX() - 24 - this.wx - fw) / 2);
      int bx = this.search.getX() - 6;
      Draw.roundFill(g, bx - 4, this.wy + TOP_H + 3, this.search.getWidth() + 14, 16, 8, 0x1AFFFFFF);
      Draw.roundOutline(g, bx - 4, this.wy + TOP_H + 3, this.search.getWidth() + 14, 16, 8, this.search.isFocused() ? Theme.accent(0.8F) : 0x1FFFFFFF);
      for (int i = 0; i < FILTERS.length; i++) {
         int w = Fonts.width(f, FILTERS[i]) + 16;
         int[] b = {fx, this.wy + TOP_H + 3, w, 15};
         this.filterBoxes.add(b);
         boolean sel = i == filter;
         if (sel || this.in(b, mx, my)) {
            Draw.roundFill(g, b[0], b[1], b[2], b[3], r + 2, sel ? Theme.accent(0.20F) : 0x12FFFFFF);
         }
         Fonts.text(g, f, FILTERS[i], fx + 8, b[1] + 4, sel ? 0xFFFFFFFF : VibeScreen.TEXT_DIM, false);
         fx += w + 6;
      }
      // Module list.
      g.enableScissor(this.wx + 2, this.listTop, this.wx + LIST_W + 2, this.listTop + this.listH);
      int hov = this.rowAt(mx, my);
      for (int i = 0; i < this.shown.size(); i++) {
         Feature fe = this.shown.get(i);
         int y = this.listTop + i * ROW_H - (int)Math.round(this.scroll);
         if (y + ROW_H < this.listTop || y > this.listTop + this.listH) {
            continue;
         }
         boolean on = fe.isEnabled();
         if (fe == focused) {
            Draw.roundFill(g, this.wx + 4, y, LIST_W - 6, ROW_H - 1, r, Theme.accent(0.18F));
         } else if (on) {
            Draw.roundFill(g, this.wx + 4, y, LIST_W - 6, ROW_H - 1, r, Theme.accent(0.16F));
         }
         if (i == hov) {
            Draw.roundFill(g, this.wx + 4, y, LIST_W - 6, ROW_H - 1, r, 0x16FFFFFF);
         }
         if (on) {
            g.fill(this.wx + 4, y, this.wx + 6, y + ROW_H - 1, Theme.accent());
         }
         String name = Draw.title(fe.name);
         while (name.length() > 1 && Fonts.width(f, name) > LIST_W - 26) {
            name = name.substring(0, name.length() - 1);
         }
         Fonts.text(g, f, name, this.wx + 10, y + 4, on ? 0xFFFFFFFF : 0xFF6E6E7A, false);
         // Status dot: accent when on, hollow grey when off.
         if (on) {
            Draw.roundFill(g, this.wx + LIST_W - 13, y + 5, 6, 6, 3, Theme.accent());
         } else {
            Draw.roundOutline(g, this.wx + LIST_W - 13, y + 5, 6, 6, 3, 0xFF55555F);
         }
      }
      // Full description after hovering a row for a second.
      Feature hf = hov >= 0 ? this.shown.get(hov) : null;
      if (hf != this.tipFeature) {
         this.tipFeature = hf;
         this.tipSince = System.currentTimeMillis();
      }
      if (this.shown.isEmpty()) {
         Fonts.text(g, f, this.searching() ? "No matches" : "No modules here", this.wx + 10, this.listTop + 4, LABEL, false);
      }
      g.disableScissor();
      // Edit HUDs.
      int[] eb = this.editBox();
      boolean he = this.in(eb, mx, my);
      g.fill(eb[0], eb[1] - 5, eb[0] + eb[2], eb[1] - 4, 0x18FFFFFF);
      if (he) {
         Draw.roundFill(g, eb[0], eb[1], eb[2], eb[3], r + 2, 0x16FFFFFF);
      }
      String edit = "+ Edit HUDs";
      Fonts.text(g, f, edit, eb[0] + (eb[2] - Fonts.width(f, edit)) / 2, eb[1] + 4, he ? 0xFFFFFFFF : VibeScreen.TEXT_DIM, false);
      int[] cb = this.changelogBox();
      boolean hc = this.in(cb, mx, my);
      Draw.roundFill(g, cb[0], cb[1], cb[2], cb[3], r + 2, hc ? 0x20FFFFFF : 0x10FFFFFF);
      String log = "Changelog";
      Fonts.text(g, f, log, cb[0] + (cb[2] - Fonts.width(f, log)) / 2, cb[1] + 4, hc ? 0xFFFFFFFF : VibeScreen.TEXT_DIM, false);
      int[] ub = this.updateBox();
      VibeMenuScreen.drawUpdateButton(g, f, ub[0], ub[1], ub[2], ub[3], this.in(ub, mx, my));
      // Details.
      int dx = this.wx + LIST_W + 16;
      int dy = this.wy + TOP_H + SUB_H + 14;
      int dw = this.ww - LIST_W - 32;
      this.drawTip(g, mx, my);
      if (focused == null) {
         String hint = "Click a module to view its settings";
         Fonts.text(g, f, hint, dx + (dw - Fonts.width(f, hint)) / 2, this.wy + this.wh / 2 + 10, LABEL, false);
         return;
      }
      Fonts.text(g, f, Draw.title(focused.name), dx, dy, 0xFFFFFFFF, true);
      Fonts.text(g, f, focused.category.displayName, dx, dy + 12, VibeScreen.alpha(focused.category.color, 0.8F), false);
      // On/off switch next to the name.
      int[] tb = this.toggleBox();
      boolean on = focused.isEnabled();
      Draw.roundFill(g, tb[0], tb[1], tb[2], tb[3], 4, on ? Theme.accent() : 0x33FFFFFF);
      Draw.roundFill(g, on ? tb[0] + tb[2] - 8 : tb[0] + 1, tb[1] + 1, 7, 7, 3, 0xFFFFFFFF);
      if (this.embed != null) {
         this.embed.extractBackground(g, embedMx, embedMy, partialTick);
         this.embed.extractRenderState(g, embedMx, embedMy, partialTick);
         return;
      }
      int ly = dy + 28;
      if (this.descFor != focused) {
         this.descFor = focused;
         this.descLines = this.wrap(Draw.title(focused.description), dw, 3);
      }
      for (String line : this.descLines) {
         Fonts.text(g, f, line, dx, ly, VibeScreen.TEXT_DIM, false);
         ly += 10;
      }
   }

   private void drawTip(GuiGraphicsExtractor g, int mx, int my) {
      if (this.tipFeature == null || System.currentTimeMillis() - this.tipSince < 1000L || this.tipFeature.description.isBlank()) {
         return;
      }
      if (this.tipFeature != this.tipLinesFor) {
         this.tipLinesFor = this.tipFeature;
         this.tipLines = this.wrap(Draw.title(this.tipFeature.description), 180, 8);
      }
      int tw = 0;
      for (String ln : this.tipLines) {
         tw = Math.max(tw, Fonts.width(this.font, ln));
      }
      int th = this.tipLines.size() * 10 + 8;
      int tx = Math.min(mx + 10, this.width - tw - 14);
      int ty = Math.min(my + 10, this.height - th - 4);
      g.nextStratum();
      Draw.roundFill(g, tx, ty, tw + 12, th, 5, 0xF0101016);
      Draw.roundOutline(g, tx, ty, tw + 12, th, 5, Theme.accent(0.6F));
      for (int i = 0; i < this.tipLines.size(); i++) {
         Fonts.text(g, this.font, this.tipLines.get(i), tx + 6, ty + 5 + i * 10, VibeScreen.TEXT, false);
      }
   }

   private List<String> wrap(String text, int width, int maxLines) {
      List<String> out = new ArrayList<>();
      String line = "";
      for (String w : text.split(" ")) {
         String next = line.isEmpty() ? w : line + " " + w;
         if (Fonts.width(this.font, next) <= width) {
            line = next;
         } else {
            out.add(line);
            line = w;
            if (out.size() == maxLines) {
               return out;
            }
         }
      }
      if (!line.isEmpty() && out.size() < maxLines) {
         out.add(line);
      }
      return out;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      if (this.embed != null) {
         // An open list can cover the tabs, filters and search box: it gets the click, not what is under it.
         if (this.embed.overDropdown(mx, my)) {
            this.setFocused(null);
            return this.embed.mouseClicked(e, doubleClick);
         }
         if (!this.inDetails(mx, my)) {
            this.embed.closeDropdown();
         }
      }
      if (super.mouseClicked(e, doubleClick)) {
         return true;
      }
      // On the screen, not just the box: otherwise the screen still counts it as focused and ignores the next click on it.
      this.setFocused(null);
      for (int i = 0; i < this.tabBoxes.size(); i++) {
         if (this.in(this.tabBoxes.get(i), mx, my)) {
            selected = Category.values()[i];
            this.scroll = 0.0;
            this.browseScroll = 0.0;
            if (this.searching()) {
               this.search.setValue("");
            } else {
               this.refresh();
            }
            return true;
         }
      }
      for (int i = 0; i < this.filterBoxes.size(); i++) {
         if (this.in(this.filterBoxes.get(i), mx, my)) {
            filter = i;
            this.refresh();
            return true;
         }
      }
      if (this.in(this.settingsBox(), mx, my)) {
         this.minecraft.gui.setScreen(new MenuSettingsScreen(this));
         return true;
      }
      if (this.in(this.changelogBox(), mx, my)) {
         this.minecraft.gui.setScreen(new ChangelogScreen(this));
         return true;
      }
      if (this.in(this.updateBox(), mx, my)) {
         VibeMenuScreen.clickUpdate();
         return true;
      }
      if (this.in(this.editBox(), mx, my)) {
         this.minecraft.gui.setScreen(new com.vibeaddons.core.hud.HudEditorScreen(this));
         return true;
      }
      if (focused != null && this.in(this.toggleBox(), mx, my)) {
         focused.setEnabled(!focused.isEnabled());
         if (filter != 0) {
            this.refresh();
         }
         return true;
      }
      if (this.embed != null && this.inDetails(mx, my)) {
         return this.embed.mouseClicked(e, doubleClick);
      }
      int row = this.rowAt(mx, my);
      if (row >= 0) {
         this.focus(this.shown.get(row), true);
         return true;
      }
      return false;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      return this.embed != null ? this.embed.mouseDragged(e, dx, dy) : super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.embed != null) {
         this.embed.mouseReleased(e);
      }
      return super.mouseReleased(e);
   }

   @Override
   public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
      if (this.search.isFocused()) {
         if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            this.setFocused(null);
            return true;
         }
         return super.keyPressed(e);
      }
      if (this.embed != null && e.key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && this.embed.keyPressed(e)) {
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
      if (this.search.isFocused()) {
         return super.charTyped(e);
      }
      return this.embed != null && this.embed.charTyped(e) || super.charTyped(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.embed != null && (this.inDetails(mx, my) || this.embed.overDropdown(mx, my))) {
         return this.embed.mouseScrolled(mx, my, sx, sy);
      }
      if (mx < this.wx + LIST_W) {
         this.scroll = Math.max(0.0, Math.min(Math.max(0, this.shown.size() * ROW_H - this.listH), this.scroll - sy * ROW_H * 2));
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
      if (this.embed != null) {
         this.embed.save();
      }
      this.minecraft.gui.setScreen(this.parent);
   }
}
