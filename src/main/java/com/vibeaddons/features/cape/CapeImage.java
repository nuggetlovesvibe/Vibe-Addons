package com.vibeaddons.features.cape;

import net.minecraft.resources.Identifier;

/** One downloaded cape: a static image (1 frame) or a GIF, uploaded as one texture per frame. */
public final class CapeImage {
   public enum State { LOADING, READY, FAILED }

   public volatile State state = State.LOADING;
   public volatile String error = "";
   public volatile long lastUsed = System.currentTimeMillis();
   /** Set by CapeLoader.release; a download that finishes afterwards is dropped instead of uploaded. */
   volatile boolean released;
   Identifier[] ids = new Identifier[0];
   int[] ends = new int[0];
   int total = 1;
   public int width = 1;
   public int height = 1;

   public int frames() {
      return this.ids.length;
   }

   /** Frame to show now. Null until ready. */
   public Identifier frame(boolean animate, float speed) {
      this.lastUsed = System.currentTimeMillis();
      Identifier[] f = this.ids;
      if (this.state != State.READY || f.length == 0) {
         return null;
      }
      if (f.length == 1 || !animate) {
         return f[0];
      }
      long t = (long)(System.currentTimeMillis() * (double)Math.max(0.1F, speed)) % this.total;
      int[] e = this.ends;
      for (int i = 0; i < e.length; i++) {
         if (t < e[i]) {
            return f[i];
         }
      }
      return f[f.length - 1];
   }

   public String describe() {
      return switch (this.state) {
         case LOADING -> "Loading...";
         case FAILED -> "Failed: " + this.error;
         case READY -> this.ids.length > 1 ? "GIF, " + this.ids.length + " frames" : "Image";
      };
   }
}
