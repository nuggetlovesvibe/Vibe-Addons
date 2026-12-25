package com.vibeaddons.features.motionblur;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.PostFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.PostChain;

/** Motion Blur: blends each frame with the ones before it. The amount is per second, so any FPS looks the same. */
public final class MotionBlur extends Feature {
   public static final MotionBlur INSTANCE = new MotionBlur();
   private static final String ID = "motionblur";
   private static final String EFFECT = "motion_blur";
   private long lastFrame;
   private Object lastLevel;

   private MotionBlur() {
      super(ID, "Motion Blur", "Smooth trails when you turn or move. Same strength at any FPS; the HUD stays sharp", Category.VISUAL, false);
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
      PostFx.retry(EFFECT);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("strength", "Strength", 5, 95, 5, 50, v -> Math.round(v) + "%")
         .toggle("menus", "Keep blurring behind menus", false));
   }

   /** Called once per frame when the world has been drawn. */
   public void render() {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.gui.screen() != null && !Opts.b(ID, "menus", false)) {
         return;
      }
      PostChain chain = PostFx.chain(EFFECT);
      if (chain == null) {
         return;
      }
      long now = System.nanoTime();
      // Nothing recent to blend with: just switched on, back from a menu, or a new world.
      boolean fresh = now - this.lastFrame > 250_000_000L || this.lastLevel != mc.level;
      this.lastFrame = now;
      this.lastLevel = mc.level;
      double at60 = Opts.n(ID, "strength", 50) / 100.0;
      double keep = Math.pow(at60, 60.0 / Math.max(10, mc.getFps()));
      // Rounded so the uniform is only rewritten when the FPS really changes.
      PostFx.set(EFFECT, chain, "TrailConfig", fresh ? 0.0F : Math.round(Math.min(0.98, keep) * 50.0) / 50.0F);
      PostFx.run(EFFECT, chain);
   }
}
