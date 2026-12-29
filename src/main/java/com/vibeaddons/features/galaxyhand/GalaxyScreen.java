package com.vibeaddons.features.galaxyhand;

import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Galaxy Hand settings: pictures of every design and colour, for your hand or your items, with a live preview card.
 * What few people change sits under "More options".
 */
public class GalaxyScreen extends VibeScreen {
   private static final int CARD_W = 150;
   /** Size of the picture behind the panels in pixels. It lies under a dark tint, so it need not be sharp. */
   private static final int BACK_W = 800;
   private static final int BACK_H = 450;
   private static final int HAND = 0;
   private static final int BODY = 1;
   private static final int ITEM = 2;
   private static final String[] LINES = {"Off", "Thin", "Glow", "Flow"};
   /** Which tab is open, and whether the rest of the options is shown. Kept while the game runs. */
   private static boolean items;
   private static boolean more;

   private final GalaxySettings s = GalaxySettings.get();
   private Pictures designs;
   private Pictures colours;
   private int mx;
   private int my;
   private long last = System.nanoTime();
   private double seconds = 20.0;
   private double phase = 20.0;
   /** What the card shows, what it showed before, and how far it has changed (0..1). */
   private int shape = -1;
   private int shapeBefore;
   private float change = 1.0F;

   public GalaxyScreen(Screen parent) {
      super("Galaxy", parent);
   }

   @Override
   protected void buildRows() {
      GalaxySettings s = this.s;
      this.rows.add(new Toggle("Enabled", GalaxyHandFeature.INSTANCE::isEnabled, GalaxyHandFeature.INSTANCE::setEnabled));
      this.rows.add(new Choice("Editing", new String[]{"Hand", "Items"}, () -> items ? 1 : 0, v -> {
         items = v == 1;
         this.rebuild();
      }));
      if (items) {
         this.rows.add(new Toggle("Same as hand", () -> !s.itemOwn, v -> s.itemOwn = !v));
      }
      this.designs = new Pictures("Design", GalaxySettings.LOOKS, 4, 55, 0.44, true, () -> s.lookOf(items), v -> {
         if (items) {
            this.ownItems();
            s.itemLook = v;
         } else {
            s.look = v;
         }
         // Some options only belong to some designs.
         this.rebuild();
      });
      this.colours = new Pictures("Colour", GalaxySettings.STYLE_NAMES, 9, 24, 0.62, false, () -> s.styleOf(items), v -> {
         if (items) {
            this.ownItems();
            s.itemStyle = v;
         } else {
            s.style = v;
         }
      });
      this.rows.add(this.designs);
      this.rows.add(this.colours);
      this.rows.add(new Choice("Outline", LINES, () -> s.outline ? s.lineStyle + 1 : 0, v -> {
         s.outline = v > 0;
         s.bodyOutline = v > 0;
         if (v > 0) {
            s.lineStyle = v - 1;
         }
      }));
      this.rows.add(new Slider("Speed", 0.0, 3.0, () -> s.vaporSpeed, v -> s.vaporSpeed = (float)v, v -> String.format("%.1fx", v)));
      this.rows.add(new Slider("See-through", 0.0, 0.8, () -> s.transparency, v -> s.transparency = (float)v, GalaxyScreen::percent));
      this.rows.add(new Toggle("Whole body (F5)", () -> s.wholeBody, v -> s.wholeBody = v));
      this.rows.add(new More());
      if (more) {
         this.rows.add(new Slider("Outline strength", 0.0, 2.0, () -> s.outlineBrightness, v -> s.outlineBrightness = (float)v, GalaxyScreen::percent));
         this.rows.add(new Slider("Brightness", 0.2, 3.0, () -> s.brightness, v -> s.brightness = (float)v, GalaxyScreen::percent));
         if (GalaxySettings.hasStars(s.look) || GalaxySettings.hasStars(s.lookOf(true))) {
            this.rows.add(new Slider("Stars", 0.0, 0.5, () -> s.starDensity, v -> s.starDensity = (float)v, v -> percent(v * 2.0)));
         }
         this.rows.add(new Dropdown("Flow direction", GalaxySettings.VAPOR_DIRECTIONS, () -> s.vaporDirection, v -> s.vaporDirection = v));
         this.rows.add(new Toggle("Moves when you look around", () -> s.backgroundMode == 0, v -> s.backgroundMode = v ? 0 : 1));
         this.rows.add(new Toggle("Whole body: on cape too", () -> s.galaxyCape, v -> s.galaxyCape = v));
         this.rows.add(new Toggle("Show other players' galaxy", () -> s.showOthers, v -> s.showOthers = v));
         this.rows.add(new WhitelistRow());
      }
   }

   /** Picking something for items ends "Same as hand", starting from what the hand has. */
   private void ownItems() {
      if (!this.s.itemOwn) {
         this.s.itemLook = this.s.look;
         this.s.itemStyle = this.s.style;
         this.s.itemOwn = true;
      }
   }

   private static String percent(double v) {
      return Math.round(v * 100.0) + "%";
   }

   /** Menu search also finds what is under "More options", and opens it. */
   @Override
   public List<String> rowLabels() {
      boolean was = more;
      more = true;
      try {
         return super.rowLabels();
      } finally {
         more = was;
      }
   }

   @Override
   public VibeScreen highlight(String label) {
      more = true;
      return super.highlight(label);
   }

   @Override
   protected int cardWidth() {
      return CARD_W;
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      this.s.copyFrom(new GalaxySettings());
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      this.s.save();
      GalaxySync.share();
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      this.mx = mx;
      this.my = my;
      super.extractRenderState(g, mx, my, partialTick);
   }

   @Override
   protected void drawScreenBackground(GuiGraphicsExtractor g) {
      long now = System.nanoTime();
      double dt = Math.min(0.25, (now - this.last) / 1.0E9);
      this.last = now;
      this.seconds += dt;
      this.phase += dt * this.s.vaporSpeed;
      int wanted = items ? ITEM : this.s.wholeBody ? BODY : HAND;
      if (this.shape < 0) {
         this.shape = wanted;
      } else if (this.shape != wanted && this.change >= 1.0F) {
         this.shapeBefore = this.shape;
         this.shape = wanted;
         this.change = 0.0F;
      }
      this.change = Math.min(1.0F, this.change + (float)(dt / 0.6));
      super.drawScreenBackground(g);
   }

   /** The view in the pictures sways a little, as if you were looking around. */
   private GalaxyPainter.Moment moment() {
      return new GalaxyPainter.Moment(this.seconds, this.phase, 0.13 + 0.012 * Math.sin(this.seconds * 0.35));
   }

   private static int pixels(int size) {
      return size * Math.max(1, (int)Minecraft.getInstance().getWindow().getGuiScale());
   }

   /** The design and colour being edited, or the one under the mouse. */
   private int shownLook() {
      int over = this.designs.hovered();
      return over >= 0 ? over : this.s.lookOf(items);
   }

   private int shownStyle() {
      int over = this.colours.hovered();
      return over >= 0 ? over : this.s.styleOf(items);
   }

   /** Panels show the design being edited (live), instead of the random menu backdrop. */
   @Override
   protected void panelBackdrop(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      Identifier id = GalaxyPainter.backdrop(BACK_W, BACK_H, this.s, this.shownLook(), this.shownStyle(), this.moment());
      if (id == null) {
         super.panelBackdrop(g, x, y, w, h);
         return;
      }
      float part = Math.min(1.0F, w * 9.0F / (h * 16.0F));
      int from = Math.round(BACK_W * (1.0F - part) / 2.0F);
      g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, from, 0.0F, w, h, Math.round(BACK_W * part), BACK_H, BACK_W, BACK_H);
      g.fill(x, y, x + w, y + h, 0xC4000000);
   }

   @Override
   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      Fonts.text(g, this.font, "Preview", x + PAD + 1, y + PAD, -1, false);
      int pw = 140;
      int ph = 180;
      Identifier id = GalaxyPainter.model(pixels(pw), pixels(ph), this.s, this.shownLook(), this.shownStyle(), this.moment(), this.shapeBefore, this.shape, this.change);
      if (id != null) {
         // The arm comes in from below, the others float in the middle.
         int top = this.shape == HAND ? y + h - ph - 2 : y + HEADER + (h - HEADER - ph) / 2;
         g.enableScissor(x + 2, y + HEADER, x + w - 2, y + h - 2);
         g.blit(RenderPipelines.GUI_TEXTURED, id, x + 5, top, 0.0F, 0.0F, pw, ph, pw, ph, pw, ph);
         g.disableScissor();
      }
   }

   /** Every design or every colour as a small moving picture. */
   private final class Pictures extends Row {
      private static final int TOP = 18;
      private static final int SPACE = 3;
      private final String[] names;
      private final int most;
      private final int narrowest;
      private final double tall;
      /** Name under each picture. Otherwise the name is at the top right. */
      private final boolean named;
      private final IntSupplier get;
      private final IntConsumer set;
      private boolean mouseOver;

      Pictures(String label, String[] names, int most, int narrowest, double tall, boolean named, IntSupplier get, IntConsumer set) {
         super(label);
         this.names = names;
         this.most = most;
         this.narrowest = narrowest;
         this.tall = tall;
         this.named = named;
         this.get = get;
         this.set = set;
      }

      private int cols(int width) {
         return Math.max(1, Math.min(this.most, (width - 8 + SPACE) / (this.narrowest + SPACE)));
      }

      private int cellW(int width) {
         int c = this.cols(width);
         return (width - 8 - (c - 1) * SPACE) / c;
      }

      private int pictureH(int width) {
         return (int)Math.round(this.cellW(width) * this.tall);
      }

      private int stepY(int width) {
         return this.pictureH(width) + (this.named ? 12 : 0) + SPACE;
      }

      @Override
      protected int heightFor(int width) {
         int c = this.cols(width);
         return TOP + (this.names.length + c - 1) / c * this.stepY(width) + 1;
      }

      private int cellAt(double mx, double my) {
         double cx = mx - this.x - 4;
         double cy = my - this.y - TOP;
         int c = this.cols(this.w);
         int stepX = this.cellW(this.w) + SPACE;
         if (cx < 0 || cy < 0 || cx >= c * stepX) {
            return -1;
         }
         int i = (int)(cy / this.stepY(this.w)) * c + (int)(cx / stepX);
         return i < this.names.length ? i : -1;
      }

      int hovered() {
         return this.mouseOver ? this.cellAt(GalaxyScreen.this.mx, GalaxyScreen.this.my) : -1;
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void tickHover(boolean hover) {
         this.mouseOver = hover;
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
         var font = GalaxyScreen.this.font;
         Draw.roundFill(g, this.x, this.y, this.w, this.h, Theme.radius(), ROW);
         Fonts.text(g, font, Draw.title(this.label), this.x + 7, this.y + 6, TEXT, false);
         int chosen = this.get.getAsInt();
         int over = this.hovered();
         if (!this.named) {
            String name = Draw.title(this.names[over >= 0 ? over : chosen]);
            Fonts.text(g, font, name, this.x + this.w - 7 - Fonts.width(font, name), this.y + 6, over >= 0 ? TEXT : TEXT_DIM, false);
         }
         int cols = this.cols(this.w);
         int rows = (this.names.length + cols - 1) / cols;
         int cw = this.cellW(this.w);
         int ph = this.pictureH(this.w);
         int stepY = this.stepY(this.w);
         int iw = cw - 2;
         int ih = ph - 2;
         float round = pixels(2);
         Identifier id = this.named
            ? GalaxyPainter.designs(pixels(iw * cols), pixels(ih * rows), cols, rows, round, GalaxyScreen.this.s, GalaxyScreen.this.shownStyle(), GalaxyScreen.this.moment())
            : GalaxyPainter.colours(pixels(iw * cols), pixels(ih * rows), cols, rows, round, GalaxyScreen.this.s, GalaxyScreen.this.moment());
         for (int i = 0; i < this.names.length; i++) {
            int cx = this.x + 4 + i % cols * (cw + SPACE);
            int cy = this.y + TOP + i / cols * stepY;
            boolean on = i == chosen;
            int ch = this.named ? stepY - SPACE : ph;
            if (this.named) {
               Draw.roundFill(g, cx, cy, cw, ch, 3, on ? Theme.accent(0.35F) : i == over ? HOVER : 0x30000000);
            }
            if (id != null) {
               g.blit(RenderPipelines.GUI_TEXTURED, id, cx + 1, cy + 1, i % cols * iw, i / cols * ih, iw, ih, iw, ih, iw * cols, ih * rows);
            }
            if (on || i == over) {
               Draw.roundOutline(g, cx, cy, cw, ch, 3, on ? Theme.accent() : 0x90FFFFFF);
            }
            if (this.named) {
               String name = this.names[i];
               Fonts.text(g, font, name, cx + (cw - Fonts.width(font, name)) / 2, cy + ph + 1, on || i == over ? TEXT : TEXT_DIM, false);
            }
         }
      }
   }

   /** Shows or hides the options most people never touch. */
   private final class More extends Row {
      More() {
         super("More options");
      }

      @Override
      protected String value() {
         return more ? "▴" : "▾";
      }

      @Override
      protected void click(double mx, double my) {
         more = !more;
         GalaxyScreen.this.rebuild();
      }
   }

   private final class WhitelistRow extends Dropdown {
      WhitelistRow() {
         super("Items without galaxy", () -> GalaxyScreen.this.s.whitelistNames.stream().map(n -> "✕  " + n).toArray(String[]::new), () -> -1, GalaxyWhitelist::remove);
      }

      @Override
      protected String current() {
         return "";
      }

      @Override
      protected String value() {
         this.options = this.optionsSupplier.get();
         int n = this.options.length;
         return n == 0 ? "none (set key in Controls)" : n + (n == 1 ? " item" : " items") + (GalaxyScreen.this.openDropdown == this ? "  ▴" : "  ▾");
      }
   }
}
