package com.vibeaddons.core.hud;

/** A saved HUD position as a fraction of the screen (so it survives resizing) plus a scale. */
public final class HudPos {
   public float fx;
   public float fy;
   public float scale = 1.0F;

   public HudPos() {
   }

   public HudPos(float fx, float fy) {
      this.fx = fx;
      this.fy = fy;
   }

   /**
    * Width of the frame HUD x fractions are measured in. Normally the screen; with Screen Stretch's "keep mod
    * HUDs in place" it is a fixed 16:9 frame around the centre, so a resolution or aspect change doesn't move them.
    */
   public static float frame(int w) {
      return com.vibeaddons.features.screenstretch.ScreenStretch.hudFrame(w);
   }

   public int x(int w) {
      float f = frame(w);
      return Math.max(0, Math.min(Math.max(0, w - 1), Math.round(w / 2.0F + (this.fx - 0.5F) * f)));
   }

   /** The fraction to store for a left edge at x. */
   public static float fraction(int x, int w) {
      float f = frame(w);
      return f <= 0 ? 0.0F : 0.5F + (x - w / 2.0F) / f;
   }

   public int y(int h) {
      return Math.round(this.fy * h);
   }

   public void set(int x, int y, float scale, int w, int h) {
      this.fx = w <= 0 ? 0.0F : fraction(x, w);
      this.fy = h <= 0 ? 0.0F : (float)y / h;
      this.scale = scale;
   }

   public void copy(HudPos o) {
      this.fx = o.fx;
      this.fy = o.fy;
      this.scale = o.scale;
   }
}
