package com.vibeaddons.core.ui;

import com.vibeaddons.core.util.Keys;

import com.vibeaddons.VibeAddons;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Shared look for every Vibe Addons screen: a rounded panel of rows (toggles, sliders, dropdowns, links)
 * with Reset/Done buttons at the bottom and an optional card on the right (e.g. a live preview).
 * Module settings screens extend this and add their rows in {@link #buildRows()}.
 */
public abstract class VibeScreen extends VibeBaseScreen {
   public static final int PANEL = 0xF0000000;
   public static final int BORDER = 0x40FFFFFF;
   public static final int ROW = 0x14FFFFFF;
   /** Theme-driven; updated every frame by {@link Theme#refresh()}. */
   public static int HOVER = 0x4D845EF7;
   public static int ENABLED = 0x29845EF7;
   public static final int TEXT = 0xFFEDE8F5;
   public static final int TEXT_DIM = 0xFFA89DB8;
   public static int ACCENT = 0xFFC9BCFB;
   public static final int BG = 0xFF050A0C;

   /** Panel width; set from Menu Settings' saved size each time a screen lays out (drag the panel's edge to change it). */
   protected static int PANEL_W = 270;
   protected static final int DEFAULT_W = 270;
   protected static final int DEFAULT_H = 340;
   protected static final int ROW_H = 20;
   protected static final int GAP = 4;
   protected static final int PAD = 9;
   protected static final int HEADER = 26;
   protected static final int CARD_GAP = 12;

   protected final Screen parent;
   protected final List<Row> rows = new ArrayList<>();
   private Buttons buttons;
   protected Dropdown openDropdown;
   private Dropdown closingDropdown;
   private float openAnim;
   private float closeAnim;
   private Row dragging;
   private long lastFrame = System.nanoTime();
   protected float dt;
   private double mouseX;
   private double mouseY;
   protected int px;
   protected int py;
   protected int panelH;
   protected int cardX;
   private int listTop;
   private int listH;
   private int contentH;
   private double scroll;
   /** Edge being dragged to resize the panel: bit 1 = left/right, bit 2 = bottom; sign of the drag in resizeDir. */
   private int resizing;
   private int resizeDirX;
   private double resizeX;
   private double resizeY;
   private int resizeW;
   private int resizeH;

   protected VibeScreen(String title, Screen parent) {
      super(Component.literal(title), parent);
      this.parent = parent;
   }

   /** Row label to point out when the screen opens (set by menu search), or null. */
   private String highlight;
   private boolean highlightScrolled;
   private long highlightAt;

   /** Scrolls to the row with this label when the screen opens and pulses an outline around it. */
   public VibeScreen highlight(String label) {
      this.highlight = label;
      this.highlightScrolled = false;
      return this;
   }

   /** Labels of this screen's rows, built without showing it. Used by menu search. */
   public List<String> rowLabels() {
      List<String> out = new ArrayList<>();
      try {
         this.rows.clear();
         this.buildRows();
         for (Row r : this.rows) {
            String l = r.label == null ? "" : r.label.trim();
            if (!l.isEmpty() && !l.equalsIgnoreCase("Enabled") && !out.contains(l)) {
               out.add(l);
            }
         }
      } catch (Throwable ignored) {
         // Some screens need the game state to build; search just skips what it can't read.
      }
      this.rows.clear();
      return out;
   }

   /** Add this screen's rows with {@code rows.add(...)}. The button row is added after. */
   protected abstract void buildRows();

   /** Width of the card on the right, or 0 for none. */
   protected int cardWidth() {
      return 0;
   }

   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
   }

   protected String headerHint() {
      return "V" + VibeAddons.version();
   }

   /** Called when the screen closes, and shortly after each edit (see autoSave). Save settings here. */
   protected void save() {
   }

   /** Return false if save() does more than write files (e.g. uploads), so it only runs on close. */
   protected boolean autoSave() {
      return true;
   }

   /** Time of the last edit not yet written to the config folder, or 0. */
   private long editedAt;

   private void edited() {
      if (this.autoSave()) {
         this.editedAt = net.minecraft.util.Util.getMillis();
      }
   }

   private void flushEdits() {
      if (this.editedAt != 0L && this.dragging == null && this.typing == null && net.minecraft.util.Util.getMillis() - this.editedAt > 400L) {
         this.editedAt = 0L;
         this.save();
      }
   }

   /** Restores defaults. Return false (the default) to hide the Reset button. */
   protected boolean reset() {
      return false;
   }

   protected boolean canReset() {
      return false;
   }

   /** Rebuilds the rows, e.g. after Reset swapped out the objects they point at. */
   protected void rebuild() {
      this.init();
   }

   /** Set when shown inside another screen (Tabs layout): drawn at embedX/embedY, no dim, no backdrop, no card. */
   boolean embedded;
   int embedX;
   int embedY;
   int embedH;
   /** Right edge of the host's area; the card (e.g. the cape wardrobe) is drawn there when it fits. */
   int embedRight;

   /** Width of the card as drawn now: embedded screens keep it only when it fits beside the panel. */
   int shownCard() {
      int card = this.cardWidth();
      if (!this.embedded || card <= 0) {
         return card;
      }
      return this.embedX + PANEL_W + CARD_GAP + card <= this.embedRight ? card : 0;
   }

   /** True when this screen has a card that would not fit in the given embedded area. */
   boolean cardWouldNotFit(int x, int right) {
      int card = this.cardWidth();
      return card > 0 && x + PANEL_W + CARD_GAP + card > right;
   }

   /** Lays this screen out inside a parent screen's area. */
   void embed(Screen host, int x, int y, int h, int right) {
      this.embedded = true;
      this.embedX = x;
      this.embedY = y;
      this.embedH = h;
      this.embedRight = right;
      this.width = host.width;
      this.height = host.height;
      this.init();
   }

   /** Behind the panels: a light tint so the game stays visible around the window. */
   protected void drawScreenBackground(GuiGraphicsExtractor g) {
      if (this.embedded) {
         return;
      }
      Theme.dim(g, this.width, this.height);
   }

   /** Fills a panel's area with the menu background chosen in Settings. */
   protected void panelBackdrop(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Theme.panel(g, x, y, w, h);
   }

   @Override
   protected void init() {
      this.rows.clear();
      this.openDropdown = null;
      this.closingDropdown = null;
      this.buildRows();
      this.buttons = new Buttons();
      this.place();
      this.scroll = Math.max(0.0, Math.min(this.scroll, this.contentH - this.listH));
      if (this.highlight != null && !this.highlightScrolled) {
         this.highlightScrolled = true;
         this.highlightAt = System.currentTimeMillis();
         for (int i = 0; i < this.rows.size(); i++) {
            if (this.rows.get(i).label != null && this.rows.get(i).label.trim().equalsIgnoreCase(this.highlight)) {
               double target = -(this.listH - this.rows.get(i).h) / 2.0;
               for (Row above : this.rows.subList(0, i)) {
                  target += above.h + GAP;
               }
               this.scroll = Math.max(0.0, Math.min(target, Math.max(0, this.contentH - this.listH)));
               break;
            }
         }
      }
      this.layout();
   }

   /** Panel size and position from the saved size; the panel grows around the screen's centre. */
   private void place() {
      Theme.Config tc = Theme.get();
      int card = Math.max(this.shownCard(), this.cardWidth());
      int cardSpace = card > 0 ? CARD_GAP + card : 0;
      PANEL_W = Math.max(220, Math.min(Math.min(520, this.width - 8 - cardSpace), tc.settingsW > 0 ? tc.settingsW : DEFAULT_W));
      int targetH = tc.settingsH > 0 ? tc.settingsH : DEFAULT_H;
      this.contentH = 0;
      for (Row r : this.rows) {
         r.h = r.heightFor(PANEL_W - 2 * PAD);
         this.contentH += r.h + GAP;
      }
      int avail = this.embedded ? this.embedH : Math.min(this.height - 20, Math.max(140, targetH));
      int maxList = Math.max(ROW_H + GAP, avail - HEADER - (ROW_H + GAP + 5) - PAD - 2);
      this.listH = Math.min(this.contentH, maxList);
      this.panelH = HEADER + this.listH + (ROW_H + GAP + 5) + PAD + 2;
      // Fixed anchor: the panel's top-left never moves when rows are added/removed or the side card shows/hides.
      int total = PANEL_W + cardSpace;
      this.px = Math.max(4, (this.width - total) / 2);
      int fullH = HEADER + maxList + (ROW_H + GAP + 5) + PAD + 2;
      this.py = Math.max(4, Math.min((this.height - fullH) / 2, this.height - this.panelH - 4));
      if (this.embedded) {
         this.px = this.embedX;
         this.py = this.embedY;
      }
      this.cardX = this.px + PANEL_W + CARD_GAP;
      this.listTop = this.py + HEADER;
      this.buttons.x = this.px + PAD;
      this.buttons.y = this.listTop + this.listH + 5;
      this.buttons.w = PANEL_W - 2 * PAD;
   }

   /** Which panel edges are under the mouse (bit 1 = left/right edge, bit 2 = bottom edge), 0 = none. */
   private int edgeAt(double mx, double my) {
      if (this.embedded || this.openDropdown != null) {
         return 0;
      }
      int e = 0;
      boolean rows = my >= this.py && my <= this.py + this.panelH + 3;
      if (rows && (Math.abs(mx - (this.px + PANEL_W)) <= 3 || Math.abs(mx - this.px) <= 3)) {
         e |= 1;
      }
      boolean canGrowH = this.contentH > this.listH || Theme.get().settingsH > 0;
      if (canGrowH && mx >= this.px - 3 && mx <= this.px + PANEL_W + 3 && Math.abs(my - (this.py + this.panelH)) <= 3) {
         e |= 2;
      }
      return e;
   }

   /** Thin accent marks on the edges you can drag, plus a grip in the bottom-right corner. */
   private void drawResize(GuiGraphicsExtractor g, int mx, int my) {
      if (this.embedded) {
         return;
      }
      int e = this.resizing != 0 ? this.resizing : this.edgeAt(mx, my);
      int col = Theme.accent(0.85F);
      if ((e & 1) != 0) {
         int ex = this.resizing != 0 ? (this.resizeDirX > 0 ? this.px + PANEL_W - 1 : this.px) : (Math.abs(mx - this.px) <= 3 ? this.px : this.px + PANEL_W - 1);
         g.fill(ex, this.py + 6, ex + 1, this.py + this.panelH - 6, col);
      }
      if ((e & 2) != 0) {
         g.fill(this.px + 6, this.py + this.panelH - 1, this.px + PANEL_W - 6, this.py + this.panelH, col);
      }
      int gx = this.px + PANEL_W - 4;
      int gy = this.py + this.panelH - 4;
      int gc = e != 0 ? col : 0x40FFFFFF;
      for (int i = 0; i < 3; i++) {
         for (int j = 0; j <= i; j++) {
            g.fill(gx - j * 3, gy - (i - j) * 3, gx - j * 3 + 1, gy - (i - j) * 3 + 1, gc);
         }
      }
   }

   private void layout() {
      int y = this.listTop - (int)Math.round(this.scroll);
      for (Row r : this.rows) {
         r.x = this.px + PAD;
         r.y = y;
         r.w = PANEL_W - 2 * PAD;
         y += r.h + GAP;
      }
   }

   /** The row under the mouse, or null. */
   protected Row rowAt(double mx, double my) {
      if (this.inList(mx, my)) {
         for (Row r : this.rows) {
            if (r.contains(mx, my)) {
               return r;
            }
         }
      }
      return null;
   }

   private boolean inList(double mx, double my) {
      return my >= this.listTop && my < this.listTop + this.listH;
   }

   public static int alpha(int argb, float a) {
      int al = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, a)));
      return al << 24 | argb & 0xFFFFFF;
   }

   public static float ease(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      float u = 1.0F - t;
      return 1.0F - u * u * u;
   }

   protected void openDropdownNow(Dropdown d) {
      if (this.openDropdown != null) {
         this.closingDropdown = this.openDropdown;
         this.closeAnim = this.openAnim;
      }
      this.openDropdown = d;
      this.openAnim = 0.0F;
   }

   /** True when the mouse is on an open list or colour picker, which may reach outside this screen's own area. */
   boolean overDropdown(double mx, double my) {
      Dropdown d = this.openDropdown;
      return d != null && mx >= d.listX() && mx < d.listX() + d.listW() && my >= d.listY() && my < d.listY() + d.listH();
   }

   protected void closeDropdown() {
      if (this.openDropdown != null) {
         this.closingDropdown = this.openDropdown;
         this.closeAnim = this.openAnim;
         this.openDropdown = null;
      }
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      long now = System.nanoTime();
      this.dt = Math.min(0.1F, (float)(now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      Theme.refresh();
      this.drawScreenBackground(g);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      this.mouseX = mx;
      this.mouseY = my;
      this.flushEdits();
      super.extractRenderState(g, mx, my, partialTick);
      if (this.openDropdown != null) {
         this.openAnim = Math.min(1.0F, this.openAnim + this.dt / 0.18F);
      }
      if (this.closingDropdown != null) {
         this.closeAnim -= this.dt / 0.14F;
         if (this.closeAnim <= 0.0F) {
            this.closingDropdown = null;
         }
      }

      if (!this.embedded) {
         this.panelBackdrop(g, this.px, this.py, PANEL_W, this.panelH);
      }
      Fonts.text(g, this.font, Draw.title(this.title.getString()), this.px + PAD + 1, this.py + PAD, -1, false);
      g.fill(this.px + PAD, this.py + HEADER - 5, this.px + PANEL_W - PAD, this.py + HEADER - 4, 0x14FFFFFF);
      String hint = this.headerHint();
      Fonts.text(g, this.font, hint, this.px + PANEL_W - PAD - 1 - Fonts.width(this.font, hint), this.py + PAD, TEXT_DIM, false);

      boolean overList = this.openDropdown != null && this.openDropdown.hoveredItem(mx, my) >= 0;
      this.layout();
      g.enableScissor(this.px, this.listTop, this.px + PANEL_W, this.listTop + this.listH);
      for (Row r : this.rows) {
         boolean hover = this.dragging == r || this.dragging == null && !overList && this.inList(mx, my) && r.contains(mx, my);
         r.tickHover(hover && !r.locked.getAsBoolean());
         if (r.y + r.h >= this.listTop && r.y < this.listTop + this.listH) {
            r.draw(g);
            if (r.locked.getAsBoolean()) {
               Draw.roundFill(g, r.x, r.y, r.w, r.h, Theme.radius(), 0xA0101014);
            }
            this.drawHighlight(g, r);
         }
      }
      g.disableScissor();

      if (this.contentH > this.listH) {
         int trackX = this.px + PANEL_W - 4;
         int thumbH = Math.max(12, this.listH * this.listH / this.contentH);
         int thumbY = this.listTop + (int)Math.round((this.listH - thumbH) * (this.scroll / (this.contentH - this.listH)));
         Draw.roundFill(g, trackX, thumbY, 2, thumbH, 1, Theme.accent(0.6F));
      }

      this.buttons.tickHover(false);
      this.buttons.draw(g);
      this.drawResize(g, mx, my);

      int card = this.shownCard();
      if (card > 0) {
         this.panelBackdrop(g, this.cardX, this.py, card, this.panelH);
         this.drawCard(g, this.cardX, this.py, card, this.panelH, mx, my);
      }

      if (this.closingDropdown != null || this.openDropdown != null) {
         g.nextStratum();
      }
      if (this.closingDropdown != null) {
         this.closingDropdown.drawList(g, this.closeAnim, mx, my, false);
      }
      if (this.openDropdown != null) {
         this.openDropdown.drawList(g, this.openAnim, mx, my, true);
      }
   }

   /** Pulsing accent outline on the row menu search pointed at, fading out after a few seconds. */
   private void drawHighlight(GuiGraphicsExtractor g, Row r) {
      if (this.highlight == null || r.label == null || !r.label.trim().equalsIgnoreCase(this.highlight)) {
         return;
      }
      long age = System.currentTimeMillis() - this.highlightAt;
      if (age > 4000L) {
         return;
      }
      float fade = age < 3000L ? 1.0F : 1.0F - (age - 3000L) / 1000.0F;
      float pulse = 0.55F + 0.45F * (float)Math.abs(Math.sin(age / 250.0));
      Draw.roundFill(g, r.x, r.y, r.w, r.h, Theme.radius(), Theme.accent(0.18F * fade));
      Draw.roundOutline(g, r.x, r.y, r.w, r.h, Theme.radius(), Theme.accent(pulse * fade));
   }

   /** Keybind row waiting for a key, or null. */
   protected Keybind listening;

   /** Text row being typed into, or null. */
   protected TextInput typing;

   /**
    * 26.3 (SDL3) only sends typed characters while text input is switched on, which vanilla does for its own edit
    * boxes only. Turn it on while one of our text rows (or a colour hex field) is focused, off otherwise.
    */
   @Override
   public void tick() {
      super.tick();
      this.syncTextInput();
   }

   void syncTextInput() {
      if (this.minecraft == null) {
         return;
      }
      boolean want = this.typing != null || this.openDropdown instanceof ColorPicker cp && cp.hexFocused;
      if (want) {
         com.vibeaddons.core.util.Compat.startTextInput(this);
      } else {
         com.vibeaddons.core.util.Compat.stopTextInput(this);
      }
   }

   @Override
   public void removed() {
      if (this.minecraft != null) {
         com.vibeaddons.core.util.Compat.stopTextInput(this);
      }
      super.removed();
   }

   @Override
   public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
      this.edited();
      if (this.openDropdown instanceof ColorPicker cp && cp.hexFocused) {
         cp.typeHex(e.codepoint());
         return true;
      }
      if (this.typing != null) {
         this.typing.type(e.codepoint());
         return true;
      }
      return super.charTyped(e);
   }

   @Override
   public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
      if (this.openDropdown instanceof ColorPicker cp && cp.hexFocused) {
         int k = e.key();
         if (k == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE) {
            cp.backspaceHex();
         } else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || k == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || k == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            cp.hexFocused = false;
         }
         return true;
      }
      if (this.typing != null) {
         this.edited();
         int k = e.key();
         if (e.isPaste()) {
            this.typing.paste(this.minecraft.keyboardHandler.getClipboard());
         } else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE) {
            this.typing.backspace();
         } else if (k == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || k == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || k == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            this.typing = null;
         }
         return true;
      }
      if (this.listening != null) {
         this.edited();
         Keybind k = this.listening;
         this.listening = null;
         k.bind(e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE ? com.mojang.blaze3d.platform.InputConstants.UNKNOWN : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(e.key()));
         return true;
      }
      return super.keyPressed(e);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      if (this.typing != null && !this.typing.contains(mx, my)) {
         this.typing = null;
      }
      int edge = Keys.button(e) == 0 ? this.edgeAt(mx, my) : 0;
      if (edge != 0) {
         this.resizing = edge;
         this.resizeDirX = Math.abs(mx - this.px) <= 3 ? -1 : 1;
         this.resizeX = mx;
         this.resizeY = my;
         this.resizeW = PANEL_W;
         this.resizeH = HEADER + this.listH + (ROW_H + GAP + 5) + PAD + 2;
         return true;
      }
      if (this.listening != null && Keys.button(e) > 1) {
         Keybind k = this.listening;
         this.listening = null;
         k.bind(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(e.button()));
         return true;
      }
      if (this.openDropdown instanceof ColorPicker cp && cp.clickInside(mx, my)) {
         return true;
      }
      if (this.openDropdown != null) {
         Dropdown d = this.openDropdown;
         boolean handled = d.clickList(mx, my) || d.contains(mx, my);
         this.closeDropdown();
         if (handled) {
            return true;
         }
      }
      if (this.buttons.contains(mx, my)) {
         this.buttons.click(mx, my);
         return true;
      }
      if (this.inList(mx, my)) {
         for (Row r : this.rows) {
            if (r.contains(mx, my)) {
               if (!r.locked.getAsBoolean()) r.click(mx, my);
               return true;
            }
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.resizing != 0) {
         Theme.Config tc = Theme.get();
         // The panel stays centred, so it grows by twice the drag to keep the edge under the mouse.
         if ((this.resizing & 1) != 0) {
            tc.settingsW = Math.max(220, Math.min(520, this.resizeW + (int)Math.round((e.x() - this.resizeX) * 2 * this.resizeDirX)));
         }
         if ((this.resizing & 2) != 0) {
            int needed = HEADER + this.contentH + (ROW_H + GAP + 5) + PAD + 2;
            tc.settingsH = Math.max(140, Math.min(Math.min(this.height - 20, needed), this.resizeH + (int)Math.round((e.y() - this.resizeY) * 2)));
         }
         this.place();
         this.layout();
         return true;
      }
      if (this.dragging != null) {
         this.dragging.drag(e.x());
         return true;
      }
      if (this.openDropdown instanceof ColorPicker cp && cp.dragPart != 0) {
         cp.dragTo(e.x(), e.y(), false);
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      if (this.resizing != 0) {
         this.resizing = 0;
         Theme.save();
         // Re-wrap text rows for the new width.
         this.init();
         return true;
      }
      this.edited();
      this.dragging = null;
      if (this.openDropdown instanceof ColorPicker cp) {
         cp.dragPart = 0;
      }
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (this.contentH > this.listH && this.openDropdown == null) {
         this.scroll = Math.max(0.0, Math.min(this.contentH - this.listH, this.scroll - sy * (ROW_H + GAP)));
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   @Override
   public void added() {
      // Opened as a real screen (e.g. back from a Link): lay out normally again.
      if (this.embedded) {
         this.embedded = false;
      }
      super.added();
   }

   @Override
   public void onClose() {
      this.save();
      this.minecraft.gui.setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   // ---------------------------------------------------------------- rows

   public abstract class Row {
      protected final String label;
      public int x;
      public int y;
      public int w;
      public int h = ROW_H;
      protected float hoverAnim;
      /** Greyed out and can't be clicked while this is true. */
      public java.util.function.BooleanSupplier locked = () -> false;

      protected Row(String label) {
         this.label = label;
      }

      public boolean contains(double mx, double my) {
         return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
      }

      /** Row height for a list this wide. */
      protected int heightFor(int width) {
         return ROW_H;
      }

      protected boolean enabled() {
         return false;
      }

      protected abstract String value();

      protected void click(double mx, double my) {
      }

      protected void drag(double mx) {
      }

      protected void tickHover(boolean hover) {
         float target = hover ? 1.0F : 0.0F;
         this.hoverAnim += (target - this.hoverAnim) * Theme.lerp(VibeScreen.this.dt, 18.0F);
      }

      protected void draw(GuiGraphicsExtractor g) {
         Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), ROW);
         if (this.enabled()) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), ENABLED);
         }
         if (this.hoverAnim > 0.01F) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), alpha(HOVER, this.hoverAnim));
         }
         int ty = this.y + (this.h - 8) / 2;
         Fonts.text(g, VibeScreen.this.font, Draw.title(this.label), this.x + 7, ty, TEXT, false);
         String v = Draw.title(this.value());
         Fonts.text(g, VibeScreen.this.font, v, this.x + this.w - 7 - Fonts.width(VibeScreen.this.font, v), ty, this.hoverAnim > 0.5F ? TEXT : TEXT_DIM, false);
      }
   }

   /** Section heading inside the list. */
   public class Header extends Row {
      public Header(String label) {
         super(label);
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void tickHover(boolean hover) {
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         int ty = this.y + this.h - 10;
         Fonts.text(g, VibeScreen.this.font, Draw.title(this.label), this.x + 2, ty, ACCENT, false);
         g.fill(this.x + 4 + Fonts.width(VibeScreen.this.font, Draw.title(this.label)), ty + 4, this.x + this.w, ty + 5, 0x30FFFFFF);
      }
   }

   public class Slider extends Row {
      final double min;
      final double max;
      final DoubleSupplier get;
      final DoubleConsumer set;
      final DoubleFunction<String> fmt;
      final double step;

      public Slider(String label, double min, double max, DoubleSupplier get, DoubleConsumer set, DoubleFunction<String> fmt) {
         this(label, min, max, 0.0, get, set, fmt);
      }

      /** step &gt; 0 snaps the value to multiples of step. */
      public Slider(String label, double min, double max, double step, DoubleSupplier get, DoubleConsumer set, DoubleFunction<String> fmt) {
         super(label);
         this.step = step;
         this.min = min;
         this.max = max;
         this.get = get;
         this.set = set;
         this.fmt = fmt;
      }

      @Override
      protected String value() {
         return this.fmt.apply(this.get.getAsDouble());
      }

      double frac() {
         return (this.get.getAsDouble() - this.min) / (this.max - this.min);
      }

      @Override
      protected void click(double mx, double my) {
         VibeScreen.this.dragging = this;
         this.drag(mx);
      }

      @Override
      protected void drag(double mx) {
         double f = Math.max(0.0, Math.min(1.0, (mx - this.x - 4.0) / (this.w - 8)));
         double v = this.min + (this.max - this.min) * f;
         if (this.step > 0.0) {
            v = Math.max(this.min, Math.min(this.max, Math.round(v / this.step) * this.step));
         }
         this.set.accept(v);
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         int ty = this.y + this.h - 4;
         int tw = this.w - 8;
         Draw.roundFill(g, this.x + 4, ty, tw, 2, 1, 0x26FFFFFF);
         int fw = (int)Math.round(tw * this.frac());
         Draw.roundFill(g, this.x + 4, ty, Math.max(2, fw), 2, 1, this.hoverAnim > 0.5F ? ACCENT : Theme.accent());
      }
   }

   public class Toggle extends Row {
      final BooleanSupplier get;
      final Consumer<Boolean> set;
      float fillAnim;

      public Toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
         super(label);
         this.get = get;
         this.set = set;
         this.fillAnim = get.getAsBoolean() ? 1.0F : 0.0F;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected boolean enabled() {
         return this.get.getAsBoolean();
      }

      @Override
      protected void click(double mx, double my) {
         this.set.accept(!this.get.getAsBoolean());
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         this.drawBox(g, this.x + this.w - 7 - 10);
      }

      protected void drawBox(GuiGraphicsExtractor g, int bx) {
         this.fillAnim += ((this.get.getAsBoolean() ? 1.0F : 0.0F) - this.fillAnim) * Theme.lerp(VibeScreen.this.dt, 16.0F);
         float e = ease(this.fillAnim);
         int sw = 16;
         int sh = 9;
         int sx = bx + 10 - sw;
         int sy = this.y + (this.h - sh) / 2;
         Draw.roundFill(g, sx, sy, sw, sh, sh / 2, Theme.mix(0x33FFFFFF, Theme.accent(), e));
         int knob = sh - 2;
         int kx = sx + 1 + Math.round((sw - 2 - knob) * e);
         Draw.roundFill(g, kx, sy + 1, knob, knob, knob / 2, this.hoverAnim > 0.5F ? 0xFFFFFFFF : 0xFFE6E6EE);
      }
   }

   /** A few options side by side, for choices short enough not to need a list. */
   public class Choice extends Row {
      final String[] options;
      final IntSupplier get;
      final IntConsumer set;

      public Choice(String label, String[] options, IntSupplier get, IntConsumer set) {
         super(label);
         this.options = options;
         this.get = get;
         this.set = set;
      }

      private int widthOf(int i) {
         return Fonts.width(VibeScreen.this.font, Draw.title(this.options[i])) + 12;
      }

      /** Left edge of the first option: they end at the right side of the row. */
      private int left() {
         int left = this.x + this.w - 3;
         for (int i = 0; i < this.options.length; i++) {
            left -= this.widthOf(i);
         }
         return left;
      }

      private int optionAt(double mx, double my) {
         int left = this.left();
         for (int i = 0; i < this.options.length; i++) {
            int right = left + this.widthOf(i);
            if (mx >= left && mx < right && my >= this.y && my < this.y + this.h) {
               return i;
            }
            left = right;
         }
         return -1;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void click(double mx, double my) {
         int i = this.optionAt(mx, my);
         if (i >= 0) {
            this.set.accept(i);
         }
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         int left = this.left();
         Draw.roundFill(g, left, this.y + 3, this.x + this.w - 3 - left, this.h - 6, Theme.radius(), 0x40000000);
         int over = this.hoverAnim > 0.5F ? this.optionAt(VibeScreen.this.mouseX, VibeScreen.this.mouseY) : -1;
         for (int i = 0; i < this.options.length; i++) {
            int width = this.widthOf(i);
            boolean on = i == this.get.getAsInt();
            if (on || i == over) {
               Draw.roundFill(g, left, this.y + 3, width, this.h - 6, Theme.radius(), on ? Theme.accent(0.75F) : HOVER);
            }
            Fonts.text(g, VibeScreen.this.font, Draw.title(this.options[i]), left + 6, this.y + (this.h - 8) / 2, on || i == over ? TEXT : TEXT_DIM, false);
            left += width;
         }
      }
   }

   /** Row that rebinds a key mapping. Click, then press a key (Esc clears it). */
   public class Keybind extends Row {
      final net.minecraft.client.KeyMapping mapping;

      public Keybind(String label, net.minecraft.client.KeyMapping mapping) {
         super(label);
         this.mapping = mapping;
      }

      @Override
      protected String value() {
         if (VibeScreen.this.listening == this) {
            return "> Press A Key <";
         }
         return this.mapping.getTranslatedKeyMessage().getString();
      }

      @Override
      protected boolean enabled() {
         return VibeScreen.this.listening == this;
      }

      @Override
      protected void click(double mx, double my) {
         VibeScreen.this.listening = VibeScreen.this.listening == this ? null : this;
      }

      protected void bind(com.mojang.blaze3d.platform.InputConstants.Key key) {
         this.mapping.setKey(key);
         net.minecraft.client.KeyMapping.resetMapping();
         VibeScreen.this.minecraft.options.save();
      }
   }

   /** Key picker that stores a raw key code (keyboard keys; -1 = none, Esc clears) instead of a game KeyMapping. */
   public class KeyCapture extends Keybind {
      final java.util.function.IntSupplier get;
      final java.util.function.IntConsumer set;

      public KeyCapture(String label, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
         super(label, null);
         this.get = get;
         this.set = set;
      }

      @Override
      protected String value() {
         if (VibeScreen.this.listening == this) {
            return "> Press A Key <";
         }
         int k = this.get.getAsInt();
         return k < 0 ? "None" : com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(k).getDisplayName().getString();
      }

      @Override
      protected void bind(com.mojang.blaze3d.platform.InputConstants.Key key) {
         boolean keyboard = key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM;
         this.set.accept(keyboard && key != com.mojang.blaze3d.platform.InputConstants.UNKNOWN ? key.getValue() : -1);
      }
   }

   /** Single-line text field. Click to type, Enter/Esc or click elsewhere to finish. */
   public class TextInput extends Row {
      final Supplier<String> get;
      final Consumer<String> set;
      final String placeholder;
      final int max;
      /** Lets "§" through, for boxes that take Minecraft colour codes. */
      boolean allowSection;

      public TextInput(String label, String placeholder, int max, Supplier<String> get, Consumer<String> set) {
         super(label);
         this.placeholder = placeholder;
         this.max = max;
         this.get = get;
         this.set = set;
      }

      /** This box takes Minecraft colour / format codes: "§" may be typed or pasted too. */
      public TextInput codes() {
         this.allowSection = true;
         return this;
      }

      boolean focused() {
         return VibeScreen.this.typing == this;
      }

      @Override
      protected String value() {
         return this.get.get();
      }

      @Override
      protected boolean enabled() {
         return this.focused();
      }

      @Override
      protected void click(double mx, double my) {
         VibeScreen.this.typing = this.focused() ? null : this;
         VibeScreen.this.syncTextInput();
      }

      void type(int codepoint) {
         String v = this.get.get();
         if (codepoint >= 32 && codepoint != 127 && (codepoint != 0xA7 || this.allowSection) && v.length() < this.max) {
            this.set.accept(v + new String(Character.toChars(codepoint)));
         }
      }

      /** Ctrl+V: appends the clipboard text (one line, no colour codes) up to the length limit. */
      void paste(String clip) {
         if (clip == null) {
            return;
         }
         StringBuilder add = new StringBuilder();
         String v = this.get.get();
         clip.codePoints().filter(c -> c >= 32 && c != 127 && (c != 0xA7 || this.allowSection)).forEach(add::appendCodePoint);
         String out = v + add;
         if (out.length() > this.max) {
            out = out.substring(0, this.max);
         }
         this.set.accept(out);
      }

      void backspace() {
         String v = this.get.get();
         if (!v.isEmpty()) {
            this.set.accept(v.substring(0, v.offsetByCodePoints(v.length(), -1)));
         }
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), ROW);
         if (this.focused()) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), ENABLED);
         }
         if (this.hoverAnim > 0.01F) {
            Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), alpha(HOVER, this.hoverAnim));
         }
         int ty = this.y + (this.h - 8) / 2;
         String label = Draw.title(this.label);
         Fonts.text(g, VibeScreen.this.font, label, this.x + 7, ty, TEXT, false);
         String v = this.get.get();
         boolean empty = v.isEmpty();
         String shown = empty && !this.focused() ? this.placeholder : v;
         if (this.focused() && System.currentTimeMillis() / 500L % 2L == 0L) {
            shown = shown + "_";
         }
         int room = this.w - 21 - Fonts.width(VibeScreen.this.font, label);
         while (shown.length() > 1 && Fonts.width(VibeScreen.this.font, shown) > room) {
            shown = shown.substring(1);
         }
         int col = empty && !this.focused() ? TEXT_DIM : TEXT;
         Fonts.text(g, VibeScreen.this.font, shown, this.x + this.w - 7 - Fonts.width(VibeScreen.this.font, shown), ty, col, false);
      }
   }

   /** Row that runs something when clicked. */
   public class Action extends Row {
      final Runnable run;

      public Action(String label, Runnable run) {
         super(label);
         this.run = run;
      }

      @Override
      protected String value() {
         return "↺";
      }

      @Override
      protected void click(double mx, double my) {
         this.run.run();
      }
   }

   /** Row that opens another screen when clicked. */
   public class Link extends Row {
      final Supplier<Screen> target;
      final Supplier<String> value;

      public Link(String label, Supplier<String> value, Supplier<Screen> target) {
         super(label);
         this.value = value;
         this.target = target;
      }

      @Override
      protected String value() {
         return this.value.get() + "  ›";
      }

      @Override
      protected void click(double mx, double my) {
         Screen s = this.target.get();
         if (s != null) {
            VibeScreen.this.save();
            VibeScreen.this.minecraft.gui.setScreen(s);
         }
      }
   }

   public class Dropdown extends Row {
      protected final Supplier<String[]> optionsSupplier;
      final IntSupplier get;
      final IntConsumer set;
      protected String[] options;
      static final int ITEM_H = 15;

      public Dropdown(String label, String[] options, IntSupplier get, IntConsumer set) {
         this(label, () -> options, get, set);
      }

      public Dropdown(String label, Supplier<String[]> options, IntSupplier get, IntConsumer set) {
         super(label);
         this.optionsSupplier = options;
         this.get = get;
         this.set = set;
         this.options = options.get();
      }

      protected String current() {
         int i = this.get.getAsInt();
         return i >= 0 && i < this.options.length ? this.options[i] : "Custom";
      }

      @Override
      protected String value() {
         this.options = this.optionsSupplier.get();
         return this.current() + (VibeScreen.this.openDropdown == this ? "  ▴" : "  ▾");
      }

      @Override
      protected boolean enabled() {
         return VibeScreen.this.openDropdown == this;
      }

      @Override
      protected void click(double mx, double my) {
         this.options = this.optionsSupplier.get();
         if (VibeScreen.this.openDropdown == this) {
            VibeScreen.this.closeDropdown();
         } else if (this.options.length > 0) {
            VibeScreen.this.openDropdownNow(this);
         }
      }

      /** Columns the open list uses: a long list (like the font list) wraps into more columns instead of running off screen. */
      int cols() {
         int fit = Math.max(1, (VibeScreen.this.height - 8 - 4) / ITEM_H);
         int maxCols = Math.max(1, (VibeScreen.this.width - 8) / Math.max(1, this.w));
         return Math.max(1, Math.min(maxCols, (this.options.length + fit - 1) / fit));
      }

      int rows() {
         int c = this.cols();
         return (this.options.length + c - 1) / c;
      }

      int listW() {
         return this.w * this.cols();
      }

      /** Left edge of the open list: a wide (multi-column) list is moved left so it stays on screen. */
      int listX() {
         return Math.max(4, Math.min(this.x, VibeScreen.this.width - 4 - this.listW()));
      }

      int listY() {
         // Open upwards (or as high as needed) when a long list would run off the bottom of the screen.
         int below = this.y + this.h + 2;
         int bottom = VibeScreen.this.height - 4;
         if (below + this.listH() <= bottom) {
            return below;
         }
         int above = this.y - 2 - this.listH();
         return above >= 4 ? above : Math.max(4, bottom - this.listH());
      }

      int listH() {
         return this.rows() * ITEM_H + 4;
      }

      public int hoveredItem(double mx, double my) {
         int ly = this.listY() + 2;
         int lx = this.listX();
         if (mx < lx || mx >= lx + this.listW() || my < ly || my >= ly + this.rows() * ITEM_H) {
            return -1;
         }
         int i = (int)((mx - lx) / this.w) * this.rows() + (int)((my - ly) / ITEM_H);
         return i < this.options.length ? i : -1;
      }

      void drawList(GuiGraphicsExtractor g, float anim, int mx, int my, boolean interactive) {
         float e = ease(anim);
         int vis = Math.max(1, Math.round(this.listH() * e));
         int ly = this.listY();
         int lx = this.listX();
         int lw = this.listW();
         int rows = this.rows();
         int slide = Math.round((1.0F - e) * -6.0F);
         Draw.roundFill(g, lx, ly, lw, vis, Theme.radius(), alpha(0xF60E0E14, e));
         Draw.roundOutline(g, lx, ly, lw, vis, Theme.radius(), alpha(0x30FFFFFF, e));
         g.enableScissor(lx, ly, lx + lw, ly + vis);
         int hov = interactive ? this.hoveredItem(mx, my) : -1;
         for (int i = 0; i < this.options.length; i++) {
            int ix = lx + i / rows * this.w;
            int iy = ly + 2 + i % rows * ITEM_H + slide;
            boolean sel = i == this.get.getAsInt();
            if (sel) {
               Draw.roundFill(g, ix + 2, iy, this.w - 4, ITEM_H, 3, alpha(ENABLED, e));
            }
            if (i == hov) {
               Draw.roundFill(g, ix + 2, iy, this.w - 4, ITEM_H, 3, alpha(HOVER, e));
            }
            Fonts.text(g, VibeScreen.this.font, Draw.title(this.options[i]), ix + 10, iy + 4, alpha(!sel && i != hov ? TEXT_DIM : TEXT, e), false);
         }
         g.disableScissor();
      }

      boolean clickList(double mx, double my) {
         int i = this.hoveredItem(mx, my);
         if (i >= 0 && i < this.options.length) {
            this.set.accept(i);
            return true;
         }
         return false;
      }
   }

   /** Draws all cells' pictures at once: cell i's square starts at (x + i % cols * stepX, y + i / cols * stepY). */
   public interface CellPainter {
      void draw(GuiGraphicsExtractor g, int x, int y, int cols, int stepX, int stepY, int size);
   }

   /** A choice shown as a grid of pictures instead of a list. The name of the hovered (or chosen) one is at the top right. */
   public class PictureGrid extends Row {
      static final int CELL = 35;
      static final int PICTURE = 32;
      static final int TOP = 18;
      final String[] names;
      final IntSupplier get;
      final IntConsumer set;
      final CellPainter painter;
      private boolean hovered;

      public PictureGrid(String label, String[] names, IntSupplier get, IntConsumer set, CellPainter painter) {
         super(label);
         this.names = names;
         this.get = get;
         this.set = set;
         this.painter = painter;
      }

      private int cols(int width) {
         return Math.max(1, (width - 4) / CELL);
      }

      @Override
      protected int heightFor(int width) {
         int c = this.cols(width);
         return TOP + (this.names.length + c - 1) / c * CELL + 2;
      }

      private int cellAt(double mx, double my) {
         int c = this.cols(this.w);
         int step = (this.w - 4) / c;
         double cx = mx - this.x - 2;
         double cy = my - this.y - TOP;
         if (cx < 0 || cy < 0 || cx >= step * c) {
            return -1;
         }
         int i = (int)(cy / CELL) * c + (int)(cx / step);
         return i < this.names.length ? i : -1;
      }

      @Override
      protected String value() {
         int i = this.hovered ? this.cellAt(VibeScreen.this.mouseX, VibeScreen.this.mouseY) : -1;
         return this.names[i >= 0 ? i : this.get.getAsInt()];
      }

      @Override
      protected void tickHover(boolean hover) {
         this.hovered = hover;
      }

      @Override
      protected void click(double mx, double my) {
         int i = this.cellAt(mx, my);
         if (i >= 0) {
            this.set.accept(i);
         }
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), ROW);
         Fonts.text(g, VibeScreen.this.font, Draw.title(this.label), this.x + 7, this.y + 6, TEXT, false);
         String v = Draw.title(this.value());
         Fonts.text(g, VibeScreen.this.font, v, this.x + this.w - 7 - Fonts.width(VibeScreen.this.font, v), this.y + 6, this.hovered ? TEXT : TEXT_DIM, false);
         int c = this.cols(this.w);
         int step = (this.w - 4) / c;
         int sel = this.get.getAsInt();
         int hov = this.hovered ? this.cellAt(VibeScreen.this.mouseX, VibeScreen.this.mouseY) : -1;
         this.cell(g, sel, c, step, ENABLED);
         Draw.roundOutline(g, this.x + 3 + sel % c * step, this.y + TOP + 1 + sel / c * CELL, step - 2, CELL - 2, 3, Theme.accent());
         if (hov >= 0) {
            this.cell(g, hov, c, step, HOVER);
         }
         this.painter.draw(g, this.x + 2 + (step - PICTURE) / 2, this.y + TOP + (CELL - PICTURE) / 2, c, step, CELL, PICTURE);
      }

      private void cell(GuiGraphicsExtractor g, int i, int c, int step, int color) {
         Draw.roundFill(g, this.x + 3 + i % c * step, this.y + TOP + 1 + i / c * CELL, step - 2, CELL - 2, 3, color);
      }
   }

   /**
    * Colour choice: preset swatches from the shared {@link Palette}, plus a colour wheel with a brightness bar
    * and a hex code box for any custom colour. get/set use Palette values (see {@link Palette#custom(int)}).
    * Pass chroma=false for things that can't animate.
    */
   public class ColorPicker extends Dropdown {
      static final int COLS = 8;
      static final int CELL_H = 14;
      static final int WHEEL = 56;
      static final int WHEEL_AREA = WHEEL + 10;
      final boolean chroma;
      float hue;
      float sat;
      float val = 1.0F;
      /** 0 = none, 1 = wheel, 2 = brightness bar. */
      int dragPart;
      boolean hexFocused;
      String hex = "";

      public ColorPicker(String label, IntSupplier get, IntConsumer set) {
         this(label, true, get, set);
      }

      public ColorPicker(String label, boolean chroma, IntSupplier get, IntConsumer set) {
         super(label, chroma ? Palette.NAMES : java.util.Arrays.copyOf(Palette.NAMES, Palette.CHROMA), get, set);
         this.chroma = chroma;
      }

      @Override
      protected String current() {
         return Palette.name(this.get.getAsInt());
      }

      @Override
      protected void click(double mx, double my) {
         boolean opening = VibeScreen.this.openDropdown != this;
         super.click(mx, my);
         if (opening) {
            this.syncFromValue();
         }
      }

      void syncFromValue() {
         int rgb = Palette.rgb(this.get.getAsInt());
         float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
         this.hue = hsb[0];
         this.sat = hsb[1];
         this.val = hsb[2];
         this.hex = Palette.hex(rgb).substring(1);
         this.hexFocused = false;
      }

      void applyHsv() {
         int rgb = java.awt.Color.HSBtoRGB(this.hue, this.sat, this.val) & 0xFFFFFF;
         this.set.accept(Palette.custom(rgb));
         this.hex = Palette.hex(rgb).substring(1);
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         String v = Draw.title(this.value());
         int sx = this.x + this.w - 7 - Fonts.width(VibeScreen.this.font, v) - 12;
         int sy = this.y + (this.h - 8) / 2;
         Draw.roundFill(g, sx, sy, 8, 8, 4, Palette.argb(this.get.getAsInt()));
         Draw.roundOutline(g, sx, sy, 8, 8, 4, 0x40FFFFFF);
      }

      int cellW() {
         return (this.w - 8) / COLS;
      }

      int gridRows() {
         return (this.options.length + COLS - 1) / COLS;
      }

      int gridH() {
         return this.gridRows() * CELL_H + 4;
      }

      @Override
      int listH() {
         return this.gridH() + 4 + WHEEL_AREA + 4;
      }

      /** Opens upward when there isn't room below. */
      @Override
      int listY() {
         int below = this.y + this.h + 2;
         return below + this.listH() > VibeScreen.this.height - 4 ? Math.max(4, this.y - this.listH() - 2) : below;
      }

      int wheelX() {
         return this.x + 8;
      }

      int wheelY() {
         return this.listY() + this.gridH() + 8;
      }

      int barX() {
         return this.wheelX() + WHEEL + 8;
      }

      int hexX() {
         return this.barX() + 16;
      }

      boolean overHex(double mx, double my) {
         int hy = this.wheelY() + 22;
         return mx >= this.hexX() && mx < this.x + this.w - 6 && my >= hy && my < hy + 14;
      }

      @Override
      public int hoveredItem(double mx, double my) {
         int gx = this.x + 4;
         int gy = this.listY() + 4;
         if (mx < gx || mx >= gx + COLS * this.cellW() || my < gy || my >= gy + this.gridRows() * CELL_H) {
            return -1;
         }
         int i = (int)((my - gy) / CELL_H) * COLS + (int)((mx - gx) / this.cellW());
         return i < this.options.length ? i : -1;
      }

      @Override
      boolean clickList(double mx, double my) {
         int i = this.hoveredItem(mx, my);
         if (i >= 0) {
            this.set.accept(i);
            return true;
         }
         return false;
      }

      /** Clicks in the wheel, bar or hex box keep the picker open. */
      boolean clickInside(double mx, double my) {
         int ly = this.listY();
         if (mx < this.x || mx >= this.x + this.w || my < ly + this.gridH() || my >= ly + this.listH()) {
            return false;
         }
         this.hexFocused = this.overHex(mx, my);
         if (!this.hexFocused) {
            this.dragTo(mx, my, true);
         }
         return true;
      }

      void dragTo(double mx, double my, boolean start) {
         double cx = this.wheelX() + WHEEL / 2.0;
         double cy = this.wheelY() + WHEEL / 2.0;
         if (start) {
            boolean inWheel = Math.hypot(mx - cx, my - cy) <= WHEEL / 2.0 + 2;
            boolean inBar = mx >= this.barX() - 2 && mx < this.barX() + 10 && my >= this.wheelY() - 2 && my < this.wheelY() + WHEEL + 2;
            this.dragPart = inWheel ? 1 : (inBar ? 2 : 0);
         }
         if (this.dragPart == 1) {
            double dx = mx - cx;
            double dy = my - cy;
            this.hue = (float)((Math.atan2(dy, dx) / (2 * Math.PI) + 1.0) % 1.0);
            this.sat = (float)Math.min(1.0, Math.hypot(dx, dy) / (WHEEL / 2.0));
            if (this.val < 0.05F) {
               this.val = 1.0F;
            }
            this.applyHsv();
         } else if (this.dragPart == 2) {
            this.val = (float)Math.max(0.0, Math.min(1.0, 1.0 - (my - this.wheelY()) / WHEEL));
            this.applyHsv();
         }
      }

      void typeHex(int cp) {
         char c = Character.toUpperCase((char)cp);
         if (c == '#') {
            return;
         }
         if (this.hex.length() < 6 && (c >= '0' && c <= '9' || c >= 'A' && c <= 'F')) {
            this.hex = this.hex + c;
            this.applyHex();
         }
      }

      void backspaceHex() {
         if (!this.hex.isEmpty()) {
            this.hex = this.hex.substring(0, this.hex.length() - 1);
         }
      }

      void applyHex() {
         if (this.hex.length() == 6) {
            int rgb = Integer.parseInt(this.hex, 16);
            this.set.accept(Palette.custom(rgb));
            float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
            this.hue = hsb[0];
            this.sat = hsb[1];
            this.val = hsb[2];
         }
      }

      /** Wheel pixel colours (0 = outside the circle), recomputed only when the brightness changes. */
      private int[] wheel;
      private float wheelVal = Float.NaN;

      int[] wheelColors() {
         if (this.wheel == null || Float.floatToIntBits(this.wheelVal) != Float.floatToIntBits(this.val)) {
            int[] out = this.wheel != null ? this.wheel : new int[WHEEL * WHEEL];
            float rad = WHEEL / 2.0F;
            for (int py = 0; py < WHEEL; py++) {
               float dy = py + 0.5F - rad;
               for (int px = 0; px < WHEEL; px++) {
                  float dx = px + 0.5F - rad;
                  float d = (float)Math.sqrt(dx * dx + dy * dy);
                  if (d > rad) {
                     out[py * WHEEL + px] = 0;
                     continue;
                  }
                  float h = (float)((Math.atan2(dy, dx) / (2 * Math.PI) + 1.0) % 1.0);
                  out[py * WHEEL + px] = 0xFF000000 | java.awt.Color.HSBtoRGB(h, d / rad, this.val) & 0xFFFFFF;
               }
            }
            this.wheel = out;
            this.wheelVal = this.val;
         }
         return this.wheel;
      }

      @Override
      void drawList(GuiGraphicsExtractor g, float anim, int mx, int my, boolean interactive) {
         float e = ease(anim);
         int vis = Math.max(1, Math.round(this.listH() * e));
         int ly = this.listY();
         Draw.roundFill(g, this.x, ly, this.w, vis, 6, alpha(0xF80E0E14, e));
         Draw.roundOutline(g, this.x, ly, this.w, vis, 6, alpha(0x30FFFFFF, e));
         g.enableScissor(this.x, ly, this.x + this.w, ly + vis);
         int hov = interactive ? this.hoveredItem(mx, my) : -1;
         int sel = this.get.getAsInt();
         int cw = this.cellW();
         for (int i = 0; i < this.options.length; i++) {
            int cx = this.x + 4 + i % COLS * cw;
            int cy = ly + 4 + i / COLS * CELL_H;
            int sw = Math.min(cw - 4, CELL_H - 4);
            int sx = cx + (cw - sw) / 2;
            int sy = cy + 2;
            if (i == sel || i == hov) {
               Draw.roundOutline(g, sx - 2, sy - 2, sw + 4, sw + 4, (sw + 4) / 2, alpha(i == sel ? 0xFFFFFFFF : 0x90FFFFFF, e));
            }
            Draw.roundFill(g, sx, sy, sw, sw, sw / 2, alpha(Palette.argb(i, i * 0.04F), e));
         }
         g.fill(this.x + 6, ly + this.gridH() + 3, this.x + this.w - 6, ly + this.gridH() + 4, alpha(0x18FFFFFF, e));
         // Colour wheel (hue around, saturation outward) at the current brightness.
         int wx = this.wheelX();
         int wy = this.wheelY();
         float rad = WHEEL / 2.0F;
         int[] wheel = this.wheelColors();
         QuadBatch.Shape wb = new QuadBatch.Shape();
         for (int py = 0; py < WHEEL; py++) {
            for (int px = 0; px < WHEEL; px++) {
               int col = wheel[py * WHEEL + px];
               if (col != 0) {
                  wb.fill(wx + px, wy + py, wx + px + 1, wy + py + 1, alpha(col, e));
               }
            }
         }
         QuadBatch.submit(g, wb);
         double ang = this.hue * 2 * Math.PI;
         int kx = wx + (int)Math.round(rad + Math.cos(ang) * this.sat * rad);
         int ky = wy + (int)Math.round(rad + Math.sin(ang) * this.sat * rad);
         Draw.roundOutline(g, kx - 3, ky - 3, 6, 6, 3, alpha(0xFFFFFFFF, e));
         // Brightness bar.
         int bx = this.barX();
         int top = 0xFF000000 | java.awt.Color.HSBtoRGB(this.hue, this.sat, 1.0F) & 0xFFFFFF;
         Draw.roundGradient(g, bx, wy, 8, WHEEL, 4, alpha(top, e), alpha(0xFF000000, e));
         int vy = wy + Math.round((1.0F - this.val) * (WHEEL - 3));
         Draw.roundFill(g, bx - 1, vy, 10, 3, 1, alpha(0xFFFFFFFF, e));
         // Preview, hex box and name.
         int hx = this.hexX();
         int hw = this.x + this.w - 6 - hx;
         Draw.roundFill(g, hx, wy, hw, 16, 4, alpha(Palette.argb(sel), e));
         int hy = wy + 22;
         boolean hh = interactive && this.overHex(mx, my);
         Draw.roundFill(g, hx, hy, hw, 14, 4, alpha(this.hexFocused ? 0x30FFFFFF : (hh ? 0x22FFFFFF : 0x14FFFFFF), e));
         if (this.hexFocused) {
            Draw.roundOutline(g, hx, hy, hw, 14, 4, alpha(Theme.accent(), e));
         }
         String shown = "#" + this.hex + (this.hexFocused && System.currentTimeMillis() / 500L % 2L == 0L ? "_" : "");
         Fonts.text(g, VibeScreen.this.font, shown, hx + 5, hy + 3, alpha(this.hex.length() == 6 || this.hexFocused ? TEXT : TEXT_DIM, e), false);
         int shownIdx = hov >= 0 ? hov : sel;
         String name = Draw.title(Palette.name(shownIdx));
         Fonts.text(g, VibeScreen.this.font, name, hx, hy + 20, alpha(TEXT_DIM, e), false);
         Fonts.text(g, VibeScreen.this.font, "Type a hex code", hx, hy + 32, alpha(0xFF6E6680, e), false);
         g.disableScissor();
      }
   }

   /** Reset / Done (or just Done) at the bottom of the panel. */
   private class Buttons extends Row {
      float lh;
      float rh;

      Buttons() {
         super("");
      }

      @Override
      protected String value() {
         return "";
      }

      private int split() {
         return VibeScreen.this.canReset() ? this.w / 2 : 0;
      }

      @Override
      protected void click(double mx, double my) {
         if (mx < this.x + this.split()) {
            VibeScreen.this.reset();
            VibeScreen.this.closeDropdown();
         } else {
            VibeScreen.this.onClose();
         }
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         int half = this.split();
         boolean in = this.contains(VibeScreen.this.mouseX, VibeScreen.this.mouseY)
            && VibeScreen.this.dragging == null
            && VibeScreen.this.openDropdown == null;
         float k = Theme.lerp(VibeScreen.this.dt, 18.0F);
         this.lh += ((in && VibeScreen.this.mouseX < this.x + half ? 1.0F : 0.0F) - this.lh) * k;
         this.rh += ((in && VibeScreen.this.mouseX >= this.x + half ? 1.0F : 0.0F) - this.rh) * k;
         if (half > 0) {
            this.button(g, this.x, half - 2, "Reset", this.lh);
            this.button(g, this.x + half + 2, this.w - half - 2, "Done", this.rh);
         } else {
            this.button(g, this.x, this.w, "Done", this.rh);
         }
      }

      void button(GuiGraphicsExtractor g, int bx, int bw, String text, float hv) {
         Draw.roundFill(g, bx, this.y, bw, this.h, Theme.radius(), ROW);
         if (hv > 0.01F) {
            Draw.roundFill(g, bx, this.y, bw, this.h, Theme.radius(), alpha(HOVER, hv));
         }
         Fonts.text(g, VibeScreen.this.font, text, bx + (bw - Fonts.width(VibeScreen.this.font, text)) / 2, this.y + (this.h - 8) / 2, TEXT, false);
      }
   }
}
