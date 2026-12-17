package com.vibeaddons.core.hud;

import com.vibeaddons.core.util.Keys;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Edit GUI: every registered on-screen element at once, over the game.
 * Drag to move, scroll to scale, right click to reset one, double-click to open its module's settings. Esc saves.
 * Solid category panels sit above the elements and list each category's HUDs that are on, with a switch to show or
 * hide them in this view only (the module itself stays on); panels can be dragged by their title bar and hidden with "–" (hidden ones wait as buttons in the bottom left).
 * While dragging, elements snap to the screen's centre lines and to the edges and centres of other elements
 * (hold Shift to place freely), with a guide line showing what they snapped to.
 */
public class HudEditorScreen extends Screen {
   private final Screen parent;
   private Movable dragging;
   private double grabX;
   private double grabY;
   private static final double SNAP = 4.0;
   /** Active snap guide lines while dragging (screen coordinates), NaN = none. */
   private double guideX = Double.NaN;
   private double guideY = Double.NaN;
   private static String query = "";
   private EditBox search;

   private static final int PANEL_W = 124;
   private static final int PANEL_HEAD = 16;
   private static final int PANEL_ROW = 14;
   /** "All on / All off" bar under each panel title. */
   private static final int PANEL_BAR = 14;
   private static final int PANEL_BODY = 0xFF15151B;
   private static final int PANEL_TOP = 0xFF1E1E27;
   /** Category panels, rebuilt each frame from the registered elements. */
   private final java.util.List<Panel> panels = new java.util.ArrayList<>();
   private Panel draggingPanel;
   private double panelGrabX;
   private double panelGrabY;
   /** Module whose elements flash after its name is clicked in a panel. */
   private com.vibeaddons.core.Feature flash;
   private long flashAt;

   /** One category's panel: the modules (and core elements) in it that have something on screen. */
   private static final class Panel {
      final String id;
      final String title;
      final String icon;
      final int color;
      final java.util.List<com.vibeaddons.core.Feature> features = new java.util.ArrayList<>();
      /** Core elements with no module (e.g. the message line). */
      final java.util.List<Movable> loose = new java.util.ArrayList<>();
      HudConfig.Panel state;
      int x;
      int y;

      Panel(String id, String title, String icon, int color) {
         this.id = id;
         this.title = title;
         this.icon = icon;
         this.color = color;
      }

      int rows() {
         return this.features.size() + this.loose.size();
      }

      int h() {
         return PANEL_HEAD + PANEL_BAR + this.rows() * PANEL_ROW + 4;
      }
   }

   public HudEditorScreen(Screen parent) {
      super(Component.literal("Edit GUI"));
      this.parent = parent;
   }

   @Override
   protected void init() {
      int sw = 150;
      this.search = new EditBox(this.font, (this.width - sw) / 2 + 6, 36, sw - 12, 12, Component.literal("Search"));
      this.search.setHint(Component.literal("§8Search HUDs..."));
      this.search.setBordered(false);
      this.search.setValue(query);
      this.search.setResponder(v -> query = v);
      this.addRenderableWidget(this.search);
      this.panels.clear();
   }

   /** Groups every registered element into its module's category panel, keeping saved positions. */
   private void buildPanels() {
      this.panels.clear();
      java.util.Map<com.vibeaddons.core.Category, Panel> byCat = new java.util.EnumMap<>(com.vibeaddons.core.Category.class);
      for (Movable m : HudLayout.all()) {
         com.vibeaddons.core.Feature f = HudLayout.owner(m);
         com.vibeaddons.core.Category c = f == null ? com.vibeaddons.core.Category.MISC : f.category;
         Panel p = byCat.computeIfAbsent(c, k -> new Panel(k.name(), k.displayName, k.icon, k.color));
         if (f == null) {
            if (!p.loose.contains(m)) {
               p.loose.add(m);
            }
         } else if (!p.features.contains(f)) {
            p.features.add(f);
         }
      }
      HudConfig hc = HudConfig.get();
      if (hc.panelLayout < 2) {
         // New default layout: forget old default spots once.
         for (HudConfig.Panel st : hc.editorPanels.values()) {
            st.x = -1;
            st.y = -1;
         }
         hc.panelLayout = 2;
         hc.save();
      }
      java.util.List<Panel> unplaced = new java.util.ArrayList<>();
      for (Panel p : byCat.values()) {
         p.features.sort(java.util.Comparator.comparing(f -> f.name, String.CASE_INSENSITIVE_ORDER));
         p.state = hc.panel(p.id);
         if (p.state.x < 0 || p.state.y < 0) {
            unplaced.add(p);
         }
      }
      // Default spots: tidy columns along the left and right edges (the middle stays free for the HUDs),
      // tallest panels first, each going into the shortest column.
      if (!unplaced.isEmpty()) {
         unplaced.sort((p1, p2) -> Integer.compare(p2.h(), p1.h()));
         int top = 30;
         int cols = Math.max(1, (this.width - 16 + 6) / (PANEL_W + 6));
         int[] colX = new int[cols];
         int[] colY = new int[cols];
         for (int i = 0; i < cols; i++) {
            // Alternate left / right edges: 0 = far left, 1 = far right, 2 = second left...
            int k = i / 2;
            colX[i] = i % 2 == 0 ? 8 + k * (PANEL_W + 6) : this.width - 8 - PANEL_W - k * (PANEL_W + 6);
            colY[i] = top;
         }
         for (Panel p : unplaced) {
            int best = 0;
            for (int i = 1; i < cols; i++) {
               if (colY[i] + p.h() <= this.height - 26 && colY[i] < colY[best] - 20) {
                  best = i;
               }
            }
            p.state.x = colX[best];
            p.state.y = colY[best];
            colY[best] += p.h() + 6;
         }
      }
      for (Panel p : byCat.values()) {
         p.x = Math.max(0, Math.min(this.width - PANEL_W, p.state.x));
         p.y = Math.max(0, Math.min(this.height - PANEL_HEAD, p.state.y));
         this.panels.add(p);
      }
   }

   private boolean inPanel(Panel p, double mx, double my) {
      return !p.state.hidden && mx >= p.x && mx < p.x + PANEL_W && my >= p.y && my < p.y + p.h();
   }

   /** Top-most shown panel under the mouse, or null. */
   private Panel panelAt(double mx, double my) {
      for (int i = this.panels.size() - 1; i >= 0; i--) {
         if (this.inPanel(this.panels.get(i), mx, my)) {
            return this.panels.get(i);
         }
      }
      return null;
   }

   /** Bottom-left buttons for hidden panels: {x, y, w, h} by panel. */
   private java.util.Map<Panel, int[]> hiddenButtons() {
      java.util.Map<Panel, int[]> out = new java.util.LinkedHashMap<>();
      int x = 6;
      int y = this.height - 22;
      for (Panel p : this.panels) {
         if (!p.state.hidden) {
            continue;
         }
         String label = "+ " + p.title;
         int w = this.font.width(label) + 14;
         if (x + w > this.width - 6 && x > 6) {
            x = 6;
            y -= 20;
         }
         out.put(p, new int[]{x, y, w, 16});
         x += w + 4;
      }
      return out;
   }

   private void drawPanels(GuiGraphicsExtractor g, int mx, int my) {
      int r = Math.min(6, com.vibeaddons.core.ui.Theme.radius());
      com.vibeaddons.core.Feature hoverF = null;
      long now = System.currentTimeMillis();
      for (Panel p : this.panels) {
         if (p.state.hidden) {
            continue;
         }
         int x = p.x;
         int y = p.y;
         int h = p.h();
         Draw.roundFill(g, x, y, PANEL_W, h, r, PANEL_BODY);
         Draw.roundFill(g, x, y, PANEL_W, PANEL_HEAD, r, PANEL_TOP);
         g.fill(x, y + PANEL_HEAD - Math.min(r, PANEL_HEAD / 2), x + PANEL_W, y + PANEL_HEAD, PANEL_TOP);
         g.fill(x, y + PANEL_HEAD, x + PANEL_W, y + PANEL_HEAD + 1, p.color | 0xFF000000);
         Draw.roundOutline(g, x, y, PANEL_W, h, r, this.draggingPanel == p ? com.vibeaddons.core.ui.Theme.accent() : 0xFF2C2C38);
         int on = 0;
         for (com.vibeaddons.core.Feature f : p.features) {
            if (!HudConfig.get().editorHidden(f.id)) {
               on++;
            }
         }
         for (Movable m : p.loose) {
            if (!HudConfig.get().editorHidden(looseKey(m))) {
               on++;
            }
         }
         g.text(this.font, p.icon, x + 6, y + 4, p.color | 0xFF000000, false);
         g.text(this.font, p.title, x + 17, y + 4, 0xFFFFFFFF, false);
         String count = on + "/" + p.rows();
         boolean hideHover = mx >= x + PANEL_W - 15 && mx < x + PANEL_W - 2 && my >= y + 2 && my < y + PANEL_HEAD - 2;
         g.text(this.font, count, x + PANEL_W - 18 - this.font.width(count), y + 4, 0xFF8A8A9A, false);
         if (hideHover) {
            Draw.roundFill(g, x + PANEL_W - 15, y + 2, 12, 12, 3, 0x30FFFFFF);
         }
         g.text(this.font, "–", x + PANEL_W - 12, y + 4, hideHover ? 0xFFFFFFFF : 0xFFA0A0B0, false);
         int by = y + PANEL_HEAD + 3;
         int bw = (PANEL_W - 12) / 2;
         boolean onHov = my >= by && my < by + 11 && mx >= x + 4 && mx < x + 4 + bw;
         boolean offHov = my >= by && my < by + 11 && mx >= x + 8 + bw && mx < x + 8 + 2 * bw;
         Draw.roundFill(g, x + 4, by, bw, 11, 3, onHov ? 0xFF34343F : 0xFF24242E);
         Draw.roundFill(g, x + 8 + bw, by, bw, 11, 3, offHov ? 0xFF34343F : 0xFF24242E);
         g.text(this.font, "All on", x + 4 + (bw - this.font.width("All on")) / 2, by + 2, onHov ? 0xFFFFFFFF : 0xFFB8E0B8, false);
         g.text(this.font, "All off", x + 8 + bw + (bw - this.font.width("All off")) / 2, by + 2, offHov ? 0xFFFFFFFF : 0xFFE0B0B0, false);
         int ry = y + PANEL_HEAD + PANEL_BAR + 3;
         for (com.vibeaddons.core.Feature f : p.features) {
            boolean en = !HudConfig.get().editorHidden(f.id);
            boolean hov = mx >= x + 2 && mx < x + PANEL_W - 2 && my >= ry && my < ry + PANEL_ROW;
            if (hov) {
               Draw.roundFill(g, x + 2, ry, PANEL_W - 4, PANEL_ROW, 3, 0x1CFFFFFF);
               hoverF = f;
            }
            boolean flashing = f == this.flash && now - this.flashAt < 1500L;
            String name = Draw.title(f.name);
            int maxW = PANEL_W - 34;
            if (this.font.width(name) > maxW) {
               name = this.font.plainSubstrByWidth(name, maxW - this.font.width("...")) + "...";
            }
            g.text(this.font, name, x + 7, ry + 3, flashing ? com.vibeaddons.core.ui.Theme.accentLight() : en ? 0xFFEDE8F5 : 0xFF6E6E7E, false);
            int sw = 16;
            int sx = x + PANEL_W - 8 - sw;
            Draw.roundFill(g, sx, ry + 3, sw, 8, 4, en ? com.vibeaddons.core.ui.Theme.accent() | 0xFF000000 : 0xFF3A3A46);
            Draw.roundFill(g, en ? sx + sw - 7 : sx + 1, ry + 4, 6, 6, 3, 0xFFFFFFFF);
            ry += PANEL_ROW;
         }
         for (Movable m : p.loose) {
            boolean en = !HudConfig.get().editorHidden(looseKey(m));
            g.text(this.font, Draw.title(m.name()), x + 7, ry + 3, en ? 0xFFEDE8F5 : 0xFF6E6E7E, false);
            int sw = 16;
            int sx = x + PANEL_W - 8 - sw;
            Draw.roundFill(g, sx, ry + 3, sw, 8, 4, en ? com.vibeaddons.core.ui.Theme.accent() | 0xFF000000 : 0xFF3A3A46);
            Draw.roundFill(g, en ? sx + sw - 7 : sx + 1, ry + 4, 6, 6, 3, 0xFFFFFFFF);
            ry += PANEL_ROW;
         }
      }
      for (java.util.Map.Entry<Panel, int[]> e : this.hiddenButtons().entrySet()) {
         int[] b = e.getValue();
         boolean hov = mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
         Draw.roundFill(g, b[0], b[1], b[2], b[3], Math.min(6, com.vibeaddons.core.ui.Theme.radius()), hov ? 0xFF2A2A36 : PANEL_TOP);
         Draw.roundOutline(g, b[0], b[1], b[2], b[3], Math.min(6, com.vibeaddons.core.ui.Theme.radius()), hov ? com.vibeaddons.core.ui.Theme.accent() : (e.getKey().color | 0xFF000000));
         g.text(this.font, "+ " + e.getKey().title, b[0] + 7, b[1] + 4, 0xFFFFFFFF, false);
      }
      if (hoverF != null) {
         String tip = "Switch shows or hides it here (the module stays on) · double-click for settings";
         g.text(this.font, tip, (this.width - this.font.width(tip)) / 2, this.height - 12, 0xFFB0B0C0, true);
      }
   }

   /** Saves every element's spot and opens a module's settings, coming back here after. */
   private void openSettings(com.vibeaddons.core.Feature f) {
      if (f == null) {
         return;
      }
      Screen s = f.createSettingsScreen(this);
      if (s != null) {
         for (Movable m : HudLayout.all()) {
            m.save();
         }
         HudConfig.get().save();
         this.minecraft.gui.setScreen(s);
      }
   }

   /** Panel clicks: drag by the title bar, "–" hides, the switch shows/hides a module, double-click opens settings. */
   private boolean clickPanels(double mx, double my, boolean doubleClick) {
      for (java.util.Map.Entry<Panel, int[]> e : this.hiddenButtons().entrySet()) {
         int[] b = e.getValue();
         if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
            e.getKey().state.hidden = false;
            HudConfig.get().save();
            return true;
         }
      }
      Panel p = this.panelAt(mx, my);
      if (p == null) {
         return false;
      }
      // Bring to the front.
      this.panels.remove(p);
      this.panels.add(p);
      if (my < p.y + PANEL_HEAD) {
         if (mx >= p.x + PANEL_W - 15) {
            p.state.hidden = true;
            HudConfig.get().save();
         } else {
            this.draggingPanel = p;
            this.panelGrabX = mx - p.x;
            this.panelGrabY = my - p.y;
         }
         return true;
      }
      if (my < p.y + PANEL_HEAD + PANEL_BAR + 2) {
         int bw = (PANEL_W - 12) / 2;
         boolean allOn = mx < p.x + 6 + bw;
         HudConfig hc = HudConfig.get();
         for (com.vibeaddons.core.Feature f : p.features) {
            if (hc.editorHidden(f.id) == allOn) {
               hc.toggleEditorHidden(f.id);
            }
         }
         for (Movable m : p.loose) {
            if (hc.editorHidden(looseKey(m)) == allOn) {
               hc.toggleEditorHidden(looseKey(m));
            }
         }
         hc.save();
         return true;
      }
      int i = (int)((my - (p.y + PANEL_HEAD + PANEL_BAR + 3)) / PANEL_ROW);
      if (i >= p.features.size() && i < p.rows() && mx >= p.x + PANEL_W - 28) {
         HudConfig.get().toggleEditorHidden(looseKey(p.loose.get(i - p.features.size())));
         HudConfig.get().save();
      }
      if (i >= 0 && i < p.features.size()) {
         com.vibeaddons.core.Feature f = p.features.get(i);
         if (mx >= p.x + PANEL_W - 28) {
            HudConfig.get().toggleEditorHidden(f.id);
            HudConfig.get().save();
         } else if (doubleClick) {
            this.openSettings(f);
         } else {
            this.flash = f;
            this.flashAt = System.currentTimeMillis();
         }
      }
      return true;
   }

   private static String looseKey(Movable m) {
      return "el:" + m.name();
   }

   /** Whether an element was switched off in a panel (hidden from this view, still on in game). */
   private static boolean editorHidden(Movable m) {
      com.vibeaddons.core.Feature f = HudLayout.owner(m);
      return HudConfig.get().editorHidden(f != null ? f.id : looseKey(m));
   }

   /** Whether this element is shown: not switched off in a panel, and matching the search (all do while it's empty). */
   private static boolean shown(Movable m) {
      if (editorHidden(m)) {
         return false;
      }
      String q = query.trim().toLowerCase(java.util.Locale.ROOT);
      return q.isEmpty() || m.name().toLowerCase(java.util.Locale.ROOT).contains(q);
   }

   private int[] box(Movable m) {
      int x = m.x(this.width, this.height);
      int y = m.y(this.width, this.height);
      int w = Math.round(m.baseWidth() * m.scale());
      int h = Math.round(m.baseHeight() * m.scale());
      return new int[]{x, y, w, h};
   }

   private Movable at(double mx, double my) {
      Movable hit = null;
      for (Movable m : HudLayout.all()) {
         if (!shown(m)) {
            continue;
         }
         int[] b = this.box(m);
         if (mx >= b[0] - 3 && mx < b[0] + b[2] + 3 && my >= b[1] - 3 && my < b[1] + b[3] + 3) {
            hit = m; // last drawn wins
         }
      }
      return hit;
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      g.fill(0, 0, this.width, this.height, 0x70000000);
      // Faint grid to line things up against.
      for (int x = 0; x < this.width; x += 20) {
         g.fill(x, 0, x + 1, this.height, 0x10FFFFFF);
      }
      for (int y = 0; y < this.height; y += 20) {
         g.fill(0, y, this.width, y + 1, 0x10FFFFFF);
      }
      g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0x20F6D6FA);
      g.fill(0, this.height / 2, this.width, this.height / 2 + 1, 0x20F6D6FA);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      super.extractRenderState(g, mx, my, partialTick);
      if (this.panels.isEmpty()) {
         this.buildPanels();
      }
      boolean overPanel = this.dragging == null && (this.panelAt(mx, my) != null || this.draggingPanel != null);
      Movable hover = this.dragging != null ? this.dragging : overPanel ? null : this.at(mx, my);
      boolean searching = !query.isBlank();
      int matches = 0;
      for (Movable m : HudLayout.all()) {
         if (!shown(m)) {
            continue;
         }
         matches++;
         int[] b = this.box(m);
         boolean h = m == hover || searching
            || this.flash != null && HudLayout.owner(m) == this.flash && System.currentTimeMillis() - this.flashAt < 1500L;
         if (!com.vibeaddons.core.ui.Theme.styleDef().glow()) {
            Draw.roundFill(g, b[0] - 3, b[1] - 3, b[2] + 6, b[3] + 6, com.vibeaddons.core.ui.Theme.radius(), h ? VibeScreen.HOVER : 0x30FFFFFF);
            Draw.roundOutline(g, b[0] - 3, b[1] - 3, b[2] + 6, b[3] + 6, com.vibeaddons.core.ui.Theme.radius(), h ? com.vibeaddons.core.ui.Theme.accent() : 0x80FFFFFF);
         } else {
         // Bubble: dark translucent box, soft light outline, faint glow (accent when hovered).
         Draw.roundFill(g, b[0] - 4, b[1] - 4, b[2] + 8, b[3] + 8, 5, 0x90101014);
         Draw.roundOutline(g, b[0] - 5, b[1] - 5, b[2] + 10, b[3] + 10, 6, h ? com.vibeaddons.core.ui.Theme.accent(0.25F) : 0x14FFFFFF);
         Draw.roundOutline(g, b[0] - 4, b[1] - 4, b[2] + 8, b[3] + 8, 5, h ? com.vibeaddons.core.ui.Theme.accent() : 0x60FFFFFF);
         }
         g.pose().pushMatrix();
         g.pose().translate(b[0], b[1]);
         g.pose().scale(m.scale(), m.scale());
         m.drawPreview(g);
         g.pose().popMatrix();
         String label = Draw.title(m.name()) + " §7" + Math.round(m.scale() * 100) + "%";
         int ly = b[1] - 14 < 0 ? b[1] + b[3] + 5 : b[1] - 14;
         g.text(this.font, label, b[0] - 2, ly, h ? VibeScreen.ACCENT : VibeScreen.TEXT_DIM, true);
      }
      if (this.dragging != null) {
         int gc = com.vibeaddons.core.ui.Theme.accent();
         if (!Double.isNaN(this.guideX)) {
            int gx = (int)Math.round(this.guideX);
            g.fill(gx, 0, gx + 1, this.height, gc);
         }
         if (!Double.isNaN(this.guideY)) {
            int gy = (int)Math.round(this.guideY);
            g.fill(0, gy, this.width, gy + 1, gc);
         }
      }
      String[] help = {
         Draw.title("§d✎ Edit GUI"),
         Draw.title("§dDrag §fto move   §dScroll §fto scale   §dRight Click §fto reset   §dDouble-Click §ffor settings   §dShift §fno snap   §7Esc to save")
      };
      for (int i = 0; i < help.length; i++) {
         g.text(this.font, help[i], (this.width - this.font.width(help[i])) / 2, 8 + i * 11, -1, true);
      }
      int sx = this.search.getX() - 6;
      int sw = this.search.getWidth() + 12;
      Draw.roundFill(g, sx, 32, sw, 16, 8, 0xC0101014);
      Draw.roundOutline(g, sx, 32, sw, 16, 8, this.search.isFocused() ? com.vibeaddons.core.ui.Theme.accent(0.8F) : 0x40FFFFFF);
      if (searching) {
         String n = matches == 0 ? "§cNo HUDs match" : "§7" + matches + " match" + (matches == 1 ? "" : "es");
         g.text(this.font, n, (this.width - this.font.width(n)) / 2, 52, -1, true);
      }
      // Category panels go on top of everything, fully opaque.
      g.nextStratum();
      this.drawPanels(g, mx, my);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      if (this.search.isMouseOver(e.x(), e.y())) {
         return super.mouseClicked(e, doubleClick);
      }
      this.search.setFocused(false);
      if (Keys.button(e) == 0 && this.clickPanels(e.x(), e.y(), doubleClick)) {
         return true;
      }
      if (this.panelAt(e.x(), e.y()) != null) {
         return true;
      }
      Movable m = this.at(e.x(), e.y());
      if (m != null) {
         if (Keys.button(e) == 1) {
            m.reset();
         } else if (doubleClick && HudLayout.owner(m) != null && HudLayout.owner(m).createSettingsScreen(null) != null) {
            this.openSettings(HudLayout.owner(m));
         } else {
            this.dragging = m;
            this.grabX = e.x() - m.x(this.width, this.height);
            this.grabY = e.y() - m.y(this.width, this.height);
         }
         return true;
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.draggingPanel != null) {
         Panel p = this.draggingPanel;
         p.x = (int)Math.round(Math.max(0, Math.min(this.width - PANEL_W, e.x() - this.panelGrabX)));
         p.y = (int)Math.round(Math.max(0, Math.min(this.height - PANEL_HEAD, e.y() - this.panelGrabY)));
         p.state.x = p.x;
         p.state.y = p.y;
         return true;
      }
      if (this.dragging != null) {
         Movable m = this.dragging;
         int[] b = this.box(m);
         double rx = Math.max(0, Math.min(this.width - b[2], e.x() - this.grabX));
         double ry = Math.max(0, Math.min(this.height - b[3], e.y() - this.grabY));
         this.guideX = Double.NaN;
         this.guideY = Double.NaN;
         if ((e.modifiers() & GLFW.GLFW_MOD_SHIFT) == 0) {
            // Lines to snap to: screen centre, plus the left/centre/right (top/middle/bottom) of every other element.
            java.util.List<Double> xs = new java.util.ArrayList<>();
            java.util.List<Double> ys = new java.util.ArrayList<>();
            xs.add(this.width / 2.0);
            ys.add(this.height / 2.0);
            for (Movable o : HudLayout.all()) {
               if (o == m || editorHidden(o)) {
                  continue;
               }
               int[] ob = this.box(o);
               xs.add((double)ob[0]);
               xs.add(ob[0] + ob[2] / 2.0);
               xs.add((double)(ob[0] + ob[2]));
               ys.add((double)ob[1]);
               ys.add(ob[1] + ob[3] / 2.0);
               ys.add((double)(ob[1] + ob[3]));
            }
            double[] sx = snap(rx, b[2], xs, this.width);
            double[] sy = snap(ry, b[3], ys, this.height);
            if (sx != null) {
               rx = sx[0];
               this.guideX = sx[1];
            }
            if (sy != null) {
               ry = sy[0];
               this.guideY = sy[1];
            }
         }
         int x = (int)Math.round(Math.max(0, Math.min(this.width - b[2], rx)));
         int y = (int)Math.round(Math.max(0, Math.min(this.height - b[3], ry)));
         m.set(x, y, m.scale(), this.width, this.height);
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   /** Closest line within SNAP of the element's start, middle or end: {new start, line}, or null. */
   private static double[] snap(double pos, int size, java.util.List<Double> lines, int screen) {
      double[] offs = {0.0, size / 2.0, size};
      double best = SNAP + 0.001;
      double[] out = null;
      for (double line : lines) {
         for (double off : offs) {
            double d = Math.abs(pos + off - line);
            if (d < best && line - off >= 0 && line - off + size <= screen) {
               best = d;
               out = new double[]{line - off, line};
            }
         }
      }
      return out;
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.draggingPanel != null) {
         this.draggingPanel = null;
         HudConfig.get().save();
      }
      this.dragging = null;
      this.guideX = Double.NaN;
      this.guideY = Double.NaN;
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.panelAt(mx, my) != null) {
         return true;
      }
      Movable m = this.dragging != null ? this.dragging : this.at(mx, my);
      if (m != null) {
         // Scale around the mouse so the point under the cursor stays put.
         float old = m.scale();
         float next = Math.max(0.5F, Math.min(3.0F, Math.round((old + (float)sy * 0.1F) * 10.0F) / 10.0F));
         int x = m.x(this.width, this.height);
         int y = m.y(this.width, this.height);
         double lx = (mx - x) / old;
         double ly = (my - y) / old;
         m.set((int)Math.round(mx - lx * next), (int)Math.round(my - ly * next), next, this.width, this.height);
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
      if (this.search.isFocused() && e.key() == GLFW.GLFW_KEY_ESCAPE) {
         this.search.setFocused(false);
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public void onClose() {
      for (Movable m : HudLayout.all()) {
         m.save();
      }
      HudConfig.get().save();
      this.minecraft.gui.setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
