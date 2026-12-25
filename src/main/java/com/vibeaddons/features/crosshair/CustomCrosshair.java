package com.vibeaddons.features.crosshair;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Keys;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Custom Crosshair: a shape with your own size, gap, thickness and colours, or one you draw on a grid. Drawn in real
 * screen pixels, so it stays sharp and the same size at every GUI scale.
 */
public final class CustomCrosshair extends Feature {
   public static final CustomCrosshair INSTANCE = new CustomCrosshair();
   static final String[] SHAPES = {"Cross", "Dot", "Circle", "Square", "T-shape", "X", "Chevron", "My drawing"};
   private static final int CROSS = 0;
   private static final int DOT = 1;
   private static final int CIRCLE = 2;
   private static final int SQUARE = 3;
   private static final int TEE = 4;
   private static final int EX = 5;
   private static final int CHEVRON = 6;
   static final int DRAWN = 7;
   static final int GRID = 15;

   private CustomCrosshair() {
      super("customcrosshair", "Custom Crosshair", "Pick a crosshair shape, size and colour, or draw your own", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✛";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.player.isSpectator()) {
            vanilla.extractRenderState(g, delta);
            return;
         }
         Config c = Config.get();
         if (!mc.options.getCameraType().isFirstPerson() && !c.thirdPerson) {
            return;
         }
         boolean target = c.targetColor && mc.crosshairPickEntity instanceof LivingEntity e && !(e instanceof ArmorStand) && e.isAlive();
         float px = 1.0F / mc.getWindow().getGuiScale();
         g.pose().pushMatrix();
         // Exact middle of the window in real pixels.
         g.pose().translate(mc.getWindow().getWidth() / 2 * px, mc.getWindow().getHeight() / 2 * px);
         g.pose().scale(px, px);
         draw(g, c, target);
         g.pose().popMatrix();
      });
   }

   /** Draws the crosshair around (0, 0); one unit is one pixel. */
   static void draw(GuiGraphicsExtractor g, Config c, boolean target) {
      int color = Palette.argb(target ? c.hitColor : c.color, 0.0F, c.opacity / 100.0F);
      if (c.outline) {
         shape(g, c, 1, Palette.argb(c.outlineColor, 0.0F, c.opacity / 100.0F));
      }
      shape(g, c, 0, color);
   }

   /** One pass of the shape, grown by grow pixels on every side (the outline is the same shape, one pixel fatter). */
   private static void shape(GuiGraphicsExtractor g, Config c, int grow, int color) {
      int len = c.length;
      int gap = c.gap;
      int t = c.thickness;
      // Odd and even thicknesses both sit on the middle pixel.
      int lo = -(t / 2);
      switch (c.shape) {
         case CROSS, TEE -> {
            box(g, -gap - len + lo + t, lo, len, t, grow, color);
            box(g, gap + lo, lo, len, t, grow, color);
            box(g, lo, gap + lo, t, len, grow, color);
            if (c.shape == CROSS) {
               box(g, lo, -gap - len + lo + t, t, len, grow, color);
            }
         }
         case CIRCLE -> ring(g, gap + len, t, grow, color);
         case SQUARE -> {
            int r = gap + len;
            box(g, -r + lo, -r + lo, 2 * r + t, t, grow, color);
            box(g, -r + lo, r + lo, 2 * r + t, t, grow, color);
            box(g, -r + lo, -r + lo + t, t, 2 * r - t, grow, color);
            box(g, r + lo, -r + lo + t, t, 2 * r - t, grow, color);
         }
         case EX -> {
            for (int i = gap; i < gap + len; i++) {
               for (int s = 0; s < 4; s++) {
                  box(g, ((s & 1) == 0 ? i : -i) + lo, ((s & 2) == 0 ? i : -i) + lo, t, t, grow, color);
               }
            }
         }
         case CHEVRON -> {
            for (int i = 0; i < len; i++) {
               box(g, i + lo, gap + i + lo, t, t, grow, color);
               box(g, -i + lo, gap + i + lo, t, t, grow, color);
            }
         }
         case DRAWN -> {
            int s = Math.max(1, t);
            int off = -GRID * s / 2;
            for (int y = 0; y < GRID; y++) {
               int row = c.drawing[y];
               for (int x = 0; x < GRID; x++) {
                  if ((row >> x & 1) != 0) {
                     int run = 1;
                     while (x + run < GRID && (row >> x + run & 1) != 0) {
                        run++;
                     }
                     box(g, off + x * s, off + y * s, run * s, s, grow, color);
                     x += run;
                  }
               }
            }
         }
         default -> {
         }
      }
      if (c.shape == DOT || c.dot && c.shape != DRAWN) {
         int d = c.shape == DOT ? Math.max(1, len) : t;
         box(g, -(d / 2), -(d / 2), d, d, grow, color);
      }
   }

   private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int grow, int color) {
      if (w > 0 && h > 0) {
         g.fill(x - grow, y - grow, x + w + grow, y + h + grow, color);
      }
   }

   private static void ring(GuiGraphicsExtractor g, int radius, int thick, int grow, int color) {
      double outer = radius + thick / 2.0 + grow;
      double inner = Math.max(0.0, radius - thick / 2.0 - grow);
      int n = (int)Math.ceil(outer);
      for (int y = -n; y <= n; y++) {
         double o = outer * outer - y * y;
         if (o < 0.0) {
            continue;
         }
         int xo = (int)Math.round(Math.sqrt(o));
         double i = inner * inner - y * y;
         if (i <= 0.0) {
            g.fill(-xo, y, xo + 1, y + 1, color);
         } else {
            int xi = (int)Math.round(Math.sqrt(i));
            if (xo >= xi) {
               g.fill(-xo, y, -xi + 1, y + 1, color);
               g.fill(xi, y, xo + 1, y + 1, color);
            }
         }
      }
   }

   public static final class Config {
      private static Config instance;
      public int shape = CROSS;
      public int length = 8;
      public int gap = 4;
      public int thickness = 2;
      public int color = 10;
      public int opacity = 100;
      public boolean dot = false;
      public boolean outline = true;
      public int outlineColor = 0;
      public boolean targetColor = true;
      public int hitColor = 12;
      public boolean thirdPerson = false;
      /** One bit mask per row of the drawing grid. */
      public int[] drawing = sample();

      private static int[] sample() {
         int[] d = new int[GRID];
         for (int i = 3; i < GRID - 3; i++) {
            if (i < 6 || i > 8) {
               d[i] |= 1 << 7;
               d[7] |= 1 << i;
            }
         }
         d[7] |= 1 << 7;
         return d;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("customcrosshair", Config.class, Config::new);
            instance.shape = Math.max(0, Math.min(SHAPES.length - 1, instance.shape));
            if (instance.drawing == null || instance.drawing.length != GRID) {
               instance.drawing = sample();
            }
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("customcrosshair", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      private static final int CARD_W = 150;
      private static final int CELL = 8;
      private int gridX;
      private int gridY;
      /** 1 while drawing, 0 while erasing, -1 when the mouse is up. */
      private int pen = -1;

      SettingsScreen(Screen parent) {
         super("Custom Crosshair", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Shape", SHAPES, () -> c.shape, v -> c.shape = v));
         this.rows.add(new Slider("Size", 1, 40, 1, () -> c.length, v -> c.length = (int)Math.round(v), v -> Math.round(v) + " px"));
         this.rows.add(new Slider("Gap", 0, 30, 1, () -> c.gap, v -> c.gap = (int)Math.round(v), v -> Math.round(v) + " px"));
         this.rows.add(new Slider("Thickness", 1, 10, 1, () -> c.thickness, v -> c.thickness = (int)Math.round(v), v -> Math.round(v) + " px"));
         this.rows.add(new Toggle("Dot in the middle", () -> c.dot, v -> c.dot = v));
         this.rows.add(new Header("Colours"));
         this.rows.add(new ColorPicker("Colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Opacity", 10, 100, 5, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new ColorPicker("Outline colour", () -> c.outlineColor, v -> c.outlineColor = v));
         this.rows.add(new Toggle("Change colour on mobs", () -> c.targetColor, v -> c.targetColor = v));
         this.rows.add(new ColorPicker("Colour on mobs", () -> c.hitColor, v -> c.hitColor = v));
         this.rows.add(new Header("Other"));
         this.rows.add(new Toggle("Show in third person", () -> c.thirdPerson, v -> c.thirdPerson = v));
         this.rows.add(new Action("Clear my drawing", () -> java.util.Arrays.fill(c.drawing, 0)));
      }

      @Override
      protected int cardWidth() {
         return CARD_W;
      }

      @Override
      protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
         Config c = Config.get();
         // Preview over a bright and a dark half, so you can see it works on both.
         int top = y + 8;
         int ph = Math.max(40, Math.min(70, h - GRID * CELL - 50));
         g.fill(x + 8, top, x + w / 2, top + ph, 0xFF6FA8DC);
         g.fill(x + w / 2, top, x + w - 8, top + ph, 0xFF20242E);
         float px = 1.0F / Minecraft.getInstance().getWindow().getGuiScale();
         g.enableScissor(x + 8, top, x + w - 8, top + ph);
         g.pose().pushMatrix();
         g.pose().translate(x + w / 2.0F, top + ph / 2.0F);
         g.pose().scale(px, px);
         draw(g, c, false);
         g.pose().popMatrix();
         g.disableScissor();
         int gy = top + ph + 18;
         Fonts.text(g, this.font, c.shape == DRAWN ? "Draw your crosshair" : "Draw your own", x + 8, gy - 12, TEXT_DIM, false);
         this.gridX = x + (w - GRID * CELL) / 2;
         this.gridY = gy;
         g.fill(this.gridX - 1, gy - 1, this.gridX + GRID * CELL, gy + GRID * CELL, 0x30FFFFFF);
         int on = Palette.argb(c.color);
         for (int r = 0; r < GRID; r++) {
            for (int col = 0; col < GRID; col++) {
               boolean set = (c.drawing[r] >> col & 1) != 0;
               boolean mid = r == GRID / 2 || col == GRID / 2;
               int cx = this.gridX + col * CELL;
               int cy = gy + r * CELL;
               g.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, set ? on : mid ? 0xFF2C2C38 : 0xFF1A1A22);
            }
         }
         int hc = Math.floorDiv(mx - this.gridX, CELL);
         int hr = Math.floorDiv(my - gy, CELL);
         if (hc >= 0 && hc < GRID && hr >= 0 && hr < GRID) {
            Draw.roundOutline(g, this.gridX + hc * CELL - 1, gy + hr * CELL - 1, CELL + 1, CELL + 1, 1, 0xFFFFFFFF);
         }
      }

      /** Sets the cell under the mouse to the pen; the first cell clicked decides between drawing and erasing. */
      private boolean paint(double mx, double my, boolean start) {
         if (this.shownGrid() && mx >= this.gridX && my >= this.gridY) {
            int col = (int)((mx - this.gridX) / CELL);
            int r = (int)((my - this.gridY) / CELL);
            if (col < GRID && r < GRID) {
               Config c = Config.get();
               if (start) {
                  this.pen = (c.drawing[r] >> col & 1) == 0 ? 1 : 0;
                  c.shape = DRAWN;
               }
               c.drawing[r] = this.pen == 1 ? c.drawing[r] | 1 << col : c.drawing[r] & ~(1 << col);
               return true;
            }
         }
         return false;
      }

      private boolean shownGrid() {
         return this.gridX > 0 && this.openDropdown == null;
      }

      @Override
      public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
         return Keys.button(e) == 0 && this.paint(e.x(), e.y(), true) || super.mouseClicked(e, doubleClick);
      }

      @Override
      public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
         if (this.pen >= 0) {
            this.paint(e.x(), e.y(), false);
            return true;
         }
         return super.mouseDragged(e, dx, dy);
      }

      @Override
      public boolean mouseReleased(MouseButtonEvent e) {
         this.pen = -1;
         return super.mouseReleased(e);
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
