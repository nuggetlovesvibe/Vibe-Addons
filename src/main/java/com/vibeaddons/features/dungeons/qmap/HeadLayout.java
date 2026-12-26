package com.vibeaddons.features.dungeons.qmap;

import java.util.List;

/** Keeps heads and names on the dungeon map from covering each other. */
public final class HeadLayout {
   private HeadLayout() {
   }

   /** Moves points ({x, z}) apart, in place and as little as possible, until every pair is at least min apart. */
   public static void spread(List<float[]> points, float min) {
      for (int round = 0; round < 24; round++) {
         boolean moved = false;
         for (int i = 0; i < points.size(); i++) {
            for (int j = i + 1; j < points.size(); j++) {
               float[] a = points.get(i);
               float[] b = points.get(j);
               float dx = b[0] - a[0];
               float dz = b[1] - a[1];
               float d = (float)Math.hypot(dx, dz);
               if (d >= min - 0.05F) {
                  continue;
               }
               if (d < 0.5F) {
                  // On the same spot: always split the same way so they don't spin around each other.
                  double angle = i * 2.4 + j;
                  dx = (float)Math.cos(angle);
                  dz = (float)Math.sin(angle);
               } else {
                  dx /= d;
                  dz /= d;
               }
               float push = (min - d) / 2.0F;
               a[0] -= dx * push;
               a[1] -= dz * push;
               b[0] += dx * push;
               b[1] += dz * push;
               moved = true;
            }
         }
         if (!moved) {
            return;
         }
      }
   }

   /**
    * Top edge for a name of size w x h centred on x: under its head, else above it, else the first gap further down.
    *
    * @param taken boxes {x0, y0, x1, y1} already used by heads and names
    */
   public static float nameTop(List<float[]> taken, float x, float headY, float half, float w, float h) {
      float below = headY + half;
      if (hit(taken, x, below, w, h) == null) {
         return below;
      }
      float above = headY - half - h;
      if (hit(taken, x, above, w, h) == null) {
         return above;
      }
      float y = below;
      for (int i = 0; i <= taken.size(); i++) {
         float[] box = hit(taken, x, y, w, h);
         if (box == null) {
            break;
         }
         y = box[3];
      }
      return y;
   }

   private static float[] hit(List<float[]> taken, float x, float y, float w, float h) {
      for (float[] b : taken) {
         if (x - w / 2 < b[2] && x + w / 2 > b[0] && y < b[3] && y + h > b[1]) {
            return b;
         }
      }
      return null;
   }
}
