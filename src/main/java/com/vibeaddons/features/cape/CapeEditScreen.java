package com.vibeaddons.features.cape;

import com.vibeaddons.core.util.Keys;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public class CapeEditScreen extends CapeBaseScreen {
   private static final int CARD_W = 150;
   private static final int HANDLE = 5;
   /** Image area inside the card, set each frame. */
   private int ix, iy, iw, ih;
   private boolean cropChanged;
   /** 0 = none, 1 = moving, 2 = resizing from the corner. */
   private int dragMode;

   public CapeEditScreen(Screen parent) {
      super("Edit Cape Fit", parent);
   }

   @Override
   protected void buildRows() {
      CapeConfig c = CapeConfig.get();
      this.rows.add(new Header("Image fit"));
      this.rows.add(new Slider("Horizontal", 0.0, 100.0, 1.0, () -> this.fit().cx() * 100.0, v -> this.edit(f -> new CapeCrop((float)v / 100.0F, f.cy(), f.w(), f.h())), v -> Math.round(v) + "%"));
      this.rows.add(new Slider("Vertical", 0.0, 100.0, 1.0, () -> this.fit().cy() * 100.0, v -> this.edit(f -> new CapeCrop(f.cx(), (float)v / 100.0F, f.w(), f.h())), v -> Math.round(v) + "%"));
      this.rows.add(new Slider("Width", 3.0, 100.0, 1.0, () -> this.fit().w() * 100.0, v -> this.edit(f -> new CapeCrop(f.cx(), f.cy(), (float)v / 100.0F, f.h())), v -> Math.round(v) + "%"));
      this.rows.add(new Slider("Height", 3.0, 100.0, 1.0, () -> this.fit().h() * 100.0, v -> this.edit(f -> new CapeCrop(f.cx(), f.cy(), f.w(), (float)v / 100.0F)), v -> Math.round(v) + "%"));
      this.rows.add(new Action("Stretch whole image", () -> "Click", () -> this.edit(f -> CapeCrop.stretch())));
      this.rows.add(new Action("Fit without stretching", () -> "Click", () -> {
         CapeImage img = this.ready();
         if (img != null) {
            this.edit(f -> CapeCrop.fill(img.width, img.height));
         }
      }));
      this.rows.add(new Action("Reset image fit", () -> c.crop() == null ? "Default" : "Click", () -> {
         if (c.crop() != null) {
            c.setCrop(null);
            this.cropChanged = true;
         }
      }));
   }

   @Override
   protected String headerHint() {
      return "Drag the box or use sliders";
   }

   @Override
   protected boolean autoSave() {
      return false;
   }

   @Override
   protected void save() {
      if (this.cropChanged) {
         this.cropChanged = false;
         CapeFeature.INSTANCE.saveCrop(CapeConfig.get().crop());
      } else {
         CapeConfig.get().save();
      }
   }

   // ---------------------------------------------------------------- fit editor (card on the right)

   @Override
   protected int cardWidth() {
      return CARD_W;
   }

   private CapeImage ready() {
      CapeImage img = CapeFeature.INSTANCE.own();
      return img != null && img.state == CapeImage.State.READY && img.frames() > 0 ? img : null;
   }

   private CapeCrop current(CapeImage img) {
      CapeCrop c = CapeConfig.get().crop();
      return (c == null ? CapeCrop.fill(img.width, img.height) : c).clamp(img.width, img.height);
   }

   @Override
   protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      g.text(this.font, "Cape Fit", x + 8, y + 8, ACCENT, false);
      CapeImage img = this.ready();
      if (img == null) {
         this.iw = 0;
         g.text(this.font, "Set a cape first", x + 8, y + 24, TEXT_DIM, false);
         return;
      }
      g.text(this.font, "Drag box, drag corner,", x + 8, y + h - 24, TEXT_DIM, false);
      g.text(this.font, "or scroll to zoom", x + 8, y + h - 14, TEXT_DIM, false);
      int areaW = w - 16;
      int areaH = h - 60;
      float s = Math.min((float)areaW / img.width, (float)areaH / img.height);
      this.iw = Math.max(1, Math.round(img.width * s));
      this.ih = Math.max(1, Math.round(img.height * s));
      this.ix = x + (w - this.iw) / 2;
      this.iy = y + 22 + (areaH - this.ih) / 2;
      Identifier tex = img.frame(CapeConfig.get().animate, CapeConfig.get().speed);
      if (tex != null) {
         g.blit(RenderPipelines.GUI_TEXTURED, tex, this.ix, this.iy, 0.0F, 0.0F, this.iw, this.ih, img.width, img.height, img.width, img.height);
      }
      CapeCrop c = this.current(img);
      float[] uv = c.uv(img.width, img.height);
      int fx0 = this.ix + Math.round(uv[0] * this.iw);
      int fx1 = this.ix + Math.round(uv[1] * this.iw);
      int fy0 = this.iy + Math.round(uv[2] * this.ih);
      int fy1 = this.iy + Math.round(uv[3] * this.ih);
      int shade = 0xA0000000;
      g.fill(this.ix, this.iy, this.ix + this.iw, fy0, shade);
      g.fill(this.ix, fy1, this.ix + this.iw, this.iy + this.ih, shade);
      g.fill(this.ix, fy0, fx0, fy1, shade);
      g.fill(fx1, fy0, this.ix + this.iw, fy1, shade);
      int line = 0xFFF6D6FA;
      g.fill(fx0, fy0, fx1, fy0 + 1, line);
      g.fill(fx0, fy1 - 1, fx1, fy1, line);
      g.fill(fx0, fy0, fx0 + 1, fy1, line);
      g.fill(fx1 - 1, fy0, fx1, fy1, line);
      g.fill(fx1 - HANDLE, fy1 - HANDLE, fx1, fy1, line);
   }

   private int[] frameRect(CapeImage img) {
      float[] uv = this.current(img).uv(img.width, img.height);
      return new int[]{this.ix + Math.round(uv[0] * this.iw), this.iy + Math.round(uv[2] * this.ih),
         this.ix + Math.round(uv[1] * this.iw), this.iy + Math.round(uv[3] * this.ih)};
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
      CapeImage img = this.ready();
      if (img != null && this.iw > 0 && Keys.button(e) == 0) {
         int[] r = this.frameRect(img);
         double mx = e.x();
         double my = e.y();
         if (mx >= r[2] - HANDLE - 2 && mx <= r[2] + 2 && my >= r[3] - HANDLE - 2 && my <= r[3] + 2) {
            this.dragMode = 2;
            return true;
         }
         if (mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3]) {
            this.dragMode = 1;
            return true;
         }
      }
      return super.mouseClicked(e, doubleClick);
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      CapeImage img = this.ready();
      if (this.dragMode != 0 && img != null && this.iw > 0) {
         CapeCrop c = this.current(img);
         if (this.dragMode == 1) {
            c = new CapeCrop(c.cx() + (float)(dx / this.iw), c.cy() + (float)(dy / this.ih), c.w(), c.h());
         } else {
            // Free resize: the top-left corner stays put and the bottom-right follows the mouse.
            float left = c.cx() - c.w() / 2.0F;
            float top = c.cy() - c.h() / 2.0F;
            float w = Math.max(0.03F, (float)((e.x() - this.ix) / this.iw) - left);
            float h = Math.max(0.03F, (float)((e.y() - this.iy) / this.ih) - top);
            c = new CapeCrop(left + w / 2.0F, top + h / 2.0F, w, h);
         }
         this.setCrop(c, img);
         return true;
      }
      return super.mouseDragged(e, dx, dy);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent e) {
      this.dragMode = 0;
      return super.mouseReleased(e);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      CapeImage img = this.ready();
      if (img != null && this.iw > 0 && mx >= this.cardX && mx < this.cardX + CARD_W) {
         CapeCrop c = this.current(img);
         this.setCrop(new CapeCrop(c.cx(), c.cy(), c.w() * (sy > 0 ? 0.9F : 1.0F / 0.9F), c.h() * (sy > 0 ? 0.9F : 1.0F / 0.9F)), img);
         return true;
      }
      return super.mouseScrolled(mx, my, sx, sy);
   }

   /** Current fit, clamped, or the default when no cape is loaded yet. */
   private CapeCrop fit() {
      CapeImage img = this.ready();
      return img == null ? CapeCrop.stretch() : this.current(img);
   }

   private void edit(java.util.function.UnaryOperator<CapeCrop> change) {
      CapeImage img = this.ready();
      if (img != null) {
         this.setCrop(change.apply(this.current(img)), img);
      }
   }

   private void setCrop(CapeCrop c, CapeImage img) {
      // Applied live so the cape in F5 / inventory updates while editing; shared when the screen closes.
      CapeConfig.get().setCrop(c.clamp(img.width, img.height));
      this.cropChanged = true;
   }
}
