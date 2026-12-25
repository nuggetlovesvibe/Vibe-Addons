package com.vibeaddons.features.motionblur;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Motion Blur: blends each frame with the ones before it. The amount is per second, so any FPS looks the same. */
public final class MotionBlur extends Feature {
   public static final MotionBlur INSTANCE = new MotionBlur();
   private static final String ID = "motionblur";
   private static final int STRENGTH = 35;
   private long lastFrame;
   private Object lastLevel;

   private MotionBlur() {
      super(ID, "Motion Blur", "Light, short trails when you turn or move. Same strength at any FPS; the HUD stays sharp", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "≋";
   }

   @Override
   public int iconColor() {
      return 0xFF66D9E8;
   }

   @Override
   public void init() {
   }

   @Override
   protected void onToggle(boolean enabled) {
      TrailPainter.reset();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("strength", "Strength", 5, 100, 5, STRENGTH, v -> Math.round(v) + "%")
         .toggle("menus", "Keep blurring behind menus", false));
   }

   /** Called once per frame when the world has been drawn. */
   public void render() {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.gui.screen() != null && !Opts.b(ID, "menus", false)) {
         return;
      }
      long now = System.nanoTime();
      double seconds = (now - this.lastFrame) / 1.0E9;
      // Nothing recent to blend with: just switched on, back from a menu, or a new world.
      boolean fresh = seconds > 0.25 || this.lastLevel != mc.level;
      this.lastFrame = now;
      this.lastLevel = mc.level;
      TrailPainter.draw(fresh ? 0.0F : keep(Opts.n(ID, "strength", STRENGTH), seconds));
   }

   /**
    * How much of the last picture stays after this many seconds. Even at 100% only 60% is left after 1/60 s, so a trail
    * is gone in about a tenth of a second. The cap also keeps faint ghosts from sticking at very high FPS, where each
    * step would round to nothing.
    */
   static float keep(double strength, double seconds) {
      return (float)Math.min(0.85, Math.pow(0.6 * strength / 100.0, 60.0 * seconds));
   }
}
