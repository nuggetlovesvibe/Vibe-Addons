package com.vibeaddons.features.zoom;

import com.vibeaddons.core.JsonConfig;

public final class ZoomConfig {
   private static ZoomConfig instance;

   /** 0 = hold the key, 1 = press to toggle. */
   public int mode = 0;
   /** How many times closer the zoom starts at. */
   public float zoom = 4.0F;
   public boolean scrollZoom = true;
   /** Eases into the zoom. Zooming out is always instant. */
   public boolean smooth = true;
   /** Slows the mouse while zoomed so aiming stays steady. */
   public boolean lowerSensitivity = true;
   /** The first-person hand fades out of view as you zoom in instead of zooming with the view. */
   public boolean hideHand = true;

   public static ZoomConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("zoom", ZoomConfig.class, ZoomConfig::new);
      }
      return instance;
   }

   public void save() {
      this.zoom = Math.max(1.5F, Math.min(50.0F, this.zoom));
      JsonConfig.save("zoom", this);
   }
}
