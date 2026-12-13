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
 * Drag to move, scroll to scale, right click to reset one. Esc saves.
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
   }

   /** Whether this element matches the search (everything does while it's empty). */
   private static boolean shown(Movable m) {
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
      Movable hover = this.dragging != null ? this.dragging : this.at(mx, my);
      boolean searching = !query.isBlank();
      int matches = 0;
      for (Movable m : HudLayout.all()) {
         if (!shown(m)) {
            continue;
         }
         matches++;
         int[] b = this.box(m);
         boolean h = m == hover || searching;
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
         Draw.title("§dDrag §fto move   §dScroll §fto scale   §dRight Click §fto reset   §dShift §fno snap   §7Esc to save")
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
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      if (this.search.isMouseOver(e.x(), e.y())) {
         return super.mouseClicked(e, doubleClick);
      }
      this.search.setFocused(false);
      Movable m = this.at(e.x(), e.y());
      if (m != null) {
         if (Keys.button(e) == 1) {
            m.reset();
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
               if (o == m) {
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
      this.dragging = null;
      this.guideX = Double.NaN;
      this.guideY = Double.NaN;
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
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
      this.minecraft.gui.setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
