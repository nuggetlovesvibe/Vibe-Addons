package com.vibeaddons.features.zoom;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.SafeEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/** Zoom: a key (hold or toggle) that narrows the FOV, with scroll wheel zoom and lower mouse sensitivity while zoomed. */
public final class Zoom extends Feature {
   public static final Zoom INSTANCE = new Zoom();
   public static final String[] MODES = {"Hold", "Toggle"};

   public static KeyMapping key;
   private static boolean active;
   /** Target zoom (changed by scrolling) and the smoothed value actually used. */
   private static float target = 1.0F;
   private static float current = 1.0F;
   private static long lastFrame;

   private Zoom() {
      super("zoom", "Zoom", "Zoom in with a key (hold or toggle), scroll to zoom further", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "⊕";
   }

   @Override
   public int iconColor() {
      return 0xFF8AD7FF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ZoomScreen(parent);
   }

   static ZoomConfig c() {
      return ZoomConfig.get();
   }

   @Override
   protected void onToggle(boolean enabled) {
      active = false;
   }

   @Override
   public void init() {
      ZoomConfig.get();
      // C by default, like most zoom mods.
      key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibeaddons.zoom", InputConstants.Type.KEYSYM, InputConstants.KEY_C, VibeAddons.KEY_CATEGORY));
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         boolean was = active;
         if (!this.isEnabled() || mc.player == null) {
            active = false;
            while (key.consumeClick()) {
            }
         } else if (c().mode == 1) {
            while (key.consumeClick()) {
               active = !active;
            }
         } else {
            while (key.consumeClick()) {
            }
            active = key.isDown();
         }
         if (active && !was) {
            target = c().zoom;
         }
      });
   }

   public static boolean active() {
      return active;
   }

   /** Scroll while zoomed: returns true if the scroll was used. */
   public static boolean scroll(double amount) {
      if (!active || !c().scrollZoom || amount == 0.0) {
         return false;
      }
      target = Math.max(1.5F, Math.min(50.0F, target * (amount > 0.0 ? 1.25F : 0.8F)));
      return true;
   }

   /** Zoomed FOV. Called once per frame by the camera. Zooming in can be smooth; letting go always snaps straight back. */
   public static float fov(float fov) {
      if (active && c().mode == 0 && !key.isDown()) {
         // Don't wait for the next tick to notice the key was released.
         active = false;
      }
      float goal = active ? target : 1.0F;
      long now = System.nanoTime();
      float dt = lastFrame == 0L ? 1.0F : Math.min(1.0F, (now - lastFrame) / 1.0E9F);
      lastFrame = now;
      if (!active || !c().smooth) {
         current = goal;
      } else {
         current += (goal - current) * Math.min(1.0F, dt * 14.0F);
         if (Math.abs(goal - current) < 0.002F) {
            current = goal;
         }
      }
      return current == 1.0F ? fov : fov / current;
   }

   /** How far the first-person hand has faded out for the zoom: 0 = normal, 1 = gone (fully gone at 2x). */
   public static float handHidden() {
      if (!c().hideHand || current <= 1.0F) {
         return 0.0F;
      }
      float full = Math.max(1.5F, Math.min(2.0F, active ? target : c().zoom));
      return Math.max(0.0F, Math.min(1.0F, (current - 1.0F) / (full - 1.0F)));
   }

   /** Mouse turn multiplier while zoomed. */
   public static double sensitivity() {
      return current > 1.0F && c().lowerSensitivity ? 1.0 / current : 1.0;
   }

}
