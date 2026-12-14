package com.vibeaddons.features.cape;

import com.vibeaddons.core.util.Keys;

import com.vibeaddons.core.ui.Draw;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Cape wardrobe: your character from behind wearing the cape, arrows to flip through saved capes, Edit for the fit. */
public class CapeScreen extends CapeBaseScreen {
   private static final int CARD_W = 170;
   private static final int BTN = 16;
   private static final float DEG = (float)(Math.PI / 180.0);
   /** Body rotation of the preview; 0 shows the back. Drag to spin. */
   private float spin;
   private boolean spinning;
   private boolean changed;
   private int[] prevBtn = new int[4];
   private int[] nextBtn = new int[4];
   private int[] editBtn = new int[4];
   private int[] view = new int[4];

   public CapeScreen(Screen parent) {
      super("Cape", parent);
   }

   @Override
   protected void buildRows() {
      CapeConfig c = CapeConfig.get();
      this.rows.add(new Toggle("Enabled", CapeFeature.INSTANCE::isEnabled, CapeFeature.INSTANCE::setEnabled));
      this.rows.add(new Action("Paste link from clipboard", () -> "Click", () -> {
         String clip = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
         CapeFeature.INSTANCE.setCape(clip == null ? "" : clip.trim());
      }));
      this.rows.add(new Action("Save this cape", () -> c.url.isEmpty() ? "No cape" : c.savedIndex() >= 0 ? "Saved, click to update" : "Click", () -> {
         CapeFeature.INSTANCE.saveCurrent();
      }));
      this.rows.add(new Action("Delete from saved", () -> c.savedIndex() >= 0 ? "Click" : "Not saved", () -> {
         CapeFeature.INSTANCE.deleteCurrent();
      }));
      this.rows.add(new Action("Take cape off", () -> c.url.isEmpty() ? "No cape" : "Click", () -> {
         if (!c.url.isEmpty()) {
            CapeFeature.INSTANCE.setCape("");
            this.changed = false;
         }
      }));
      this.rows.add(new Action("Cape", CapeScreen::status, () -> {
         if (!c.url.isEmpty()) {
            CapeFeature.INSTANCE.retry(c.url);
         }
      }));
      this.rows.add(new Action("Sharing", () -> CapeFeature.INSTANCE.syncStatus.isEmpty() ? "-" : CapeFeature.INSTANCE.syncStatus, () -> {
      }));
      this.rows.add(new Header("Display"));
      this.rows.add(new Toggle("Show other players' capes", () -> c.showOthers, v -> c.showOthers = v));
      this.rows.add(new Toggle("Wavey Capes support (if installed)", () -> c.waveyCapes, v -> c.waveyCapes = v));
      this.rows.add(new Toggle("Animate GIFs", () -> c.animate, v -> c.animate = v));
      this.rows.add(new Slider("GIF speed", 0.25, 3.0, 0.25, () -> c.speed, v -> c.speed = (float)v, v -> String.format("%.2fx", v)));
   }

   private static String status() {
      CapeImage img = CapeFeature.INSTANCE.own();
      return img == null ? "None" : img.describe();
   }

   @Override
   protected String headerHint() {
      return "Copy a link, then Paste";
   }

   @Override
   protected boolean autoSave() {
      return false;
   }

   @Override
   protected void save() {
      if (this.changed) {
         this.changed = false;
         CapeFeature.INSTANCE.share();
      }
      CapeConfig.get().save();
   }

   // ---------------------------------------------------------------- wardrobe card

   @Override
   protected int cardWidth() {
      return CARD_W;
   }

   @Override
   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      CapeConfig c = CapeConfig.get();
      List<CapeConfig.Saved> saved = c.saved;
      int idx = c.savedIndex();
      g.text(this.font, "Wardrobe", x + 8, y + 8, ACCENT, false);
      String count = saved.isEmpty() ? "No saved capes" : idx >= 0 ? (idx + 1) + " / " + saved.size() : "Not saved (" + saved.size() + ")";
      g.text(this.font, count, x + w - 8 - this.font.width(count), y + 8, TEXT_DIM, false);

      this.view = new int[]{x + 4, y + 22, x + w - 4, y + h - 26};
      this.drawPlayer(g, this.view[0], this.view[1], this.view[2], this.view[3]);
      if (c.url.isEmpty()) {
         String t = "No cape on";
         g.text(this.font, t, x + (w - this.font.width(t)) / 2, y + h / 2, TEXT_DIM, false);
      }

      int mid = y + 22 + (h - 48) / 2 - BTN / 2;
      this.prevBtn = new int[]{x + 4, mid, x + 4 + BTN, mid + BTN};
      this.nextBtn = new int[]{x + w - 4 - BTN, mid, x + w - 4, mid + BTN};
      boolean canFlip = !saved.isEmpty();
      this.button(g, this.prevBtn, "<", mx, my, canFlip);
      this.button(g, this.nextBtn, ">", mx, my, canFlip);

      String edit = "Edit";
      int ew = this.font.width(edit) + 14;
      this.editBtn = new int[]{x + w - 6 - ew, y + h - 22, x + w - 6, y + h - 6};
      this.button(g, this.editBtn, edit, mx, my, !c.url.isEmpty());
      g.text(this.font, "Drag to spin", x + 8, y + h - 17, TEXT_DIM, false);
   }

   private void button(GuiGraphicsExtractor g, int[] r, String label, int mx, int my, boolean active) {
      boolean hover = active && mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3];
      Draw.roundFill(g, r[0], r[1], r[2] - r[0], r[3] - r[1], 3, hover ? HOVER : ROW);
      Draw.roundOutline(g, r[0], r[1], r[2] - r[0], r[3] - r[1], 3, BORDER);
      int tw = this.font.width(label);
      g.text(this.font, label, r[0] + (r[2] - r[0] - tw) / 2, r[1] + (r[3] - r[1] - 8) / 2, active ? TEXT : TEXT_DIM, false);
   }

   /** Your character, seen from behind by default, inside the given box. */
   private void drawPlayer(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      if (p == null) {
         return;
      }
      try {
         EntityRenderState st = mc.getEntityRenderDispatcher().getRenderer(p).createRenderState(p, 1.0F);
         st.nameTag = null;
         if (st instanceof LivingEntityRenderState l) {
            l.bodyRot = this.spin;
            l.yRot = 0.0F;
            l.xRot = 0.0F;
         }
         float size = (y1 - y0) * 0.4F;
         Vector3f offset = new Vector3f(0.0F, p.getBbHeight() / 2.0F + 0.0625F * p.getScale(), 0.0F);
         Quaternionf cam = new Quaternionf().rotateX(8.0F * DEG);
         Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI).mul(cam);
         g.entity(st, size / p.getScale(), offset, rot, cam, x0, y0, x1, y1);
      } catch (Throwable ignored) {
      }
   }

   private static boolean in(int[] r, double mx, double my) {
      return mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3];
   }

   private void flip(int dir) {
      CapeConfig c = CapeConfig.get();
      if (c.saved.isEmpty()) {
         return;
      }
      int idx = c.savedIndex();
      int n = c.saved.size();
      int next = idx < 0 ? (dir > 0 ? 0 : n - 1) : Math.floorMod(idx + dir, n);
      CapeFeature.INSTANCE.wear(c.saved.get(next));
      this.changed = true;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      double mx = e.x();
      double my = e.y();
      if (Keys.button(e) == 0) {
         if (in(this.prevBtn, mx, my)) {
            this.flip(-1);
            return true;
         }
         if (in(this.nextBtn, mx, my)) {
            this.flip(1);
            return true;
         }
         if (in(this.editBtn, mx, my)) {
            if (!CapeConfig.get().url.isEmpty()) {
               this.save();
               this.minecraft.gui.setScreen(new CapeEditScreen(this));
            }
            return true;
         }
         if (in(this.view, mx, my)) {
            this.spinning = true;
            return true;
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      if (this.spinning) {
         this.spin += (float)dx * 2.0F;
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.spinning = false;
      return super.mouseReleased(e);
   }
}
