package com.vibeaddons.features.dungeons.qmap;

/**
 * Works out which teammate each marker on the dungeon map is. Markers carry no name: Hypixel sends them in tab-list
 * order, without you and without dead players. Positions are {x, z} in map units (20 units = 32 blocks).
 */
final class MarkerMatch {
   /** A loaded teammate this far from their marker has the wrong one (about 22 blocks; markers lag a little). */
   static final float WRONG = 14.0F;
   /** This close to a loaded teammate, a marker can be theirs. */
   static final float NEAR = 8.0F;
   /** Someone this close to you (about 10 blocks) is loaded, so this marker can't be a teammate who isn't. */
   static final float BESIDE = 6.0F;

   private MarkerMatch() {
   }

   /**
    * Marker index per living teammate, -1 for none, keeping both in order. When the counts differ (the tab list and
    * the map don't notice a death at the same moment), leaves out whichever ones move everybody else the least.
    *
    * @param refs last known position per teammate, null when unknown
    */
   static int[] inOrder(float[][] markers, float[][] refs) {
      int n = refs.length;
      int m = markers.length;
      int skip = n - m;
      // cost[i][j]: best total for the first i teammates and the first j markers, all of the shorter side used.
      float[][] cost = new float[n + 1][m + 1];
      for (int i = 0; i <= n; i++) {
         for (int j = 0; j <= m; j++) {
            if (i == 0 && j == 0) {
               continue;
            }
            float best = Float.POSITIVE_INFINITY;
            if (i > 0 && j > 0) {
               best = cost[i - 1][j - 1] + dist(markers[j - 1], refs[i - 1]);
            }
            if (skip > 0 && i > 0) {
               best = Math.min(best, cost[i - 1][j]);
            }
            if (skip < 0 && j > 0) {
               best = Math.min(best, cost[i][j - 1]);
            }
            cost[i][j] = best;
         }
      }
      int[] out = new int[n];
      java.util.Arrays.fill(out, -1);
      int i = n;
      int j = m;
      while (i > 0 || j > 0) {
         if (skip > 0 && i > 0 && cost[i][j] == cost[i - 1][j]) {
            i--;
         } else if (skip < 0 && j > 0 && cost[i][j] == cost[i][j - 1]) {
            j--;
         } else {
            out[--i] = --j;
         }
      }
      return out;
   }

   /**
    * Checks the order against teammates whose real position is known, and that nobody unloaded is shown beside you
    * (after a leap, the teammate you left used to come along). Null when it holds (or nothing fits better), else the
    * marker index per teammate that gets both right with the fewest changes.
    *
    * @param loaded real position per teammate, null when not loaded
    */
   static int[] corrected(float[][] markers, float[][] loaded, float[] self) {
      int n = loaded.length;
      if (n != markers.length || n > 6) {
         return null;
      }
      boolean wrong = false;
      for (int i = 0; i < n; i++) {
         wrong |= loaded[i] != null ? dist(markers[i], loaded[i]) > WRONG : beside(markers[i], self);
      }
      if (!wrong) {
         return null;
      }
      Search s = new Search(markers, loaded, self);
      s.go(0, 0, 0.0F);
      return s.best;
   }

   private static final class Search {
      final float[][] markers;
      final float[][] loaded;
      final float[] self;
      final int[] cur;
      final boolean[] used;
      int[] best;
      int bestMoved = Integer.MAX_VALUE;
      float bestCost;

      Search(float[][] markers, float[][] loaded, float[] self) {
         this.markers = markers;
         this.loaded = loaded;
         this.self = self;
         this.cur = new int[loaded.length];
         this.used = new boolean[loaded.length];
      }

      void go(int i, int moved, float cost) {
         if (i == this.cur.length) {
            if (moved < this.bestMoved || moved == this.bestMoved && cost < this.bestCost) {
               this.best = this.cur.clone();
               this.bestMoved = moved;
               this.bestCost = cost;
            }
            return;
         }
         for (int j = 0; j < this.cur.length; j++) {
            float d = dist(this.markers[j], this.loaded[i]);
            if (this.used[j] || d > NEAR || this.loaded[i] == null && beside(this.markers[j], this.self)) {
               continue;
            }
            this.used[j] = true;
            this.cur[i] = j;
            this.go(i + 1, moved + (i == j ? 0 : 1), cost + d);
            this.used[j] = false;
         }
      }
   }

   private static boolean beside(float[] marker, float[] self) {
      return self != null && dist(marker, self) < BESIDE;
   }

   private static float dist(float[] a, float[] b) {
      return b == null ? 0.0F : (float)Math.hypot(a[0] - b[0], a[1] - b[1]);
   }
}
