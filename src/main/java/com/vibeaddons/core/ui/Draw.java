package com.vibeaddons.core.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Draw {
   private Draw() {
   }

   /** Small words that stay lowercase in titles (unless first, or right after a colon). */
   private static final java.util.Set<String> MINOR = java.util.Set.of(
      "a", "an", "the", "and", "or", "but", "nor", "of", "to", "in", "on", "at", "by", "for", "with", "from", "as", "per", "via", "vs"
   );

   /** Results of {@link #title}, which menus ask for every frame with the same handful of strings. */
   private static final java.util.Map<String, String> TITLES = new java.util.concurrent.ConcurrentHashMap<>();

   /** Title Case: capitalises every major word, keeps small words like "a", "an", "the", "to" lowercase. Keeps § codes. */
   public static String title(String text) {
      String hit = TITLES.get(text);
      if (hit != null) {
         return hit;
      }
      String out = titleUncached(text);
      if (TITLES.size() > 2048) {
         TITLES.clear();
      }
      TITLES.put(text, out);
      return out;
   }

   private static String titleUncached(String text) {
      StringBuilder b = new StringBuilder(text.length());
      boolean start = true;
      boolean first = true;
      int n = text.length();
      for (int i = 0; i < n; i++) {
         char c = text.charAt(i);
         if (c == '\u00a7' && i + 1 < n) {
            b.append(c).append(text.charAt(++i));
         } else if (Character.isLetter(c)) {
            if (start) {
               int j = i;
               while (j < n && (Character.isLetter(text.charAt(j)) || text.charAt(j) == '\'')) {
                  j++;
               }
               String word = text.substring(i, j);
               boolean minor = !first && MINOR.contains(word.toLowerCase(java.util.Locale.ROOT));
               b.append(minor ? word.toLowerCase(java.util.Locale.ROOT) : Character.toUpperCase(word.charAt(0)) + word.substring(1));
               i = j - 1;
               first = false;
            } else {
               b.append(c);
            }
            start = false;
         } else {
            b.append(c);
            start = Character.isWhitespace(c) || c == '(' || c == '-' || c == '/' || c == '[' || c == '"';
            if (c == ':' || c == '.' || c == '!' || c == '?') {
               first = true;
            }
         }
      }
      return b.toString();
   }

   private static int inset(int r, int i) {
      double dy = r - i - 0.5;
      return (int)Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
   }

   /** Sub-pixel sampling for smooth edges: physical pixels per GUI pixel, capped at 2 to keep the quad count low. */
   private static float scale() {
      try {
         return Math.max(1.0F, Math.min(3.0F, (float)net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale()));
      } catch (Throwable t) {
         return 1.0F;
      }
   }

   private static boolean smooth() {
      return Theme.get().smooth && Theme.styleDef().smooth();
   }

   /** Fills [a, b) on physical row yy, with partial-alpha end pixels for smooth edges. */
   private static void span(QuadBatch.Shape g, float a, float b, int yy, int color) {
      span(g, a, b, yy, 1, color);
   }

   private static void span(QuadBatch.Shape g, float a, float b, int yy, int hh, int color) {
      if (b - a <= 0.01F) {
         return;
      }
      int ia = (int)Math.ceil(a);
      int ib = (int)Math.floor(b);
      if (ia > ib) {
         g.fill(ib, yy, ib + 1, yy + hh, VibeScreen.alpha(color, b - a));
         return;
      }
      if (ib > ia) {
         g.fill(ia, yy, ib, yy + hh, color);
      }
      if (ia - a > 0.01F) {
         g.fill(ia - 1, yy, ia, yy + hh, VibeScreen.alpha(color, ia - a));
      }
      if (b - ib > 0.01F) {
         g.fill(ib, yy, ib + 1, yy + hh, VibeScreen.alpha(color, b - ib));
      }
   }

   /** How far a rounded rect's edge is pulled in on a row, in physical px. row is measured from the nearest top/bottom edge. */
   private static float edge(float r, float rowCenter) {
      if (rowCenter >= r) {
         return 0.0F;
      }
      float dy = r - rowCenter;
      return r - (float)Math.sqrt(Math.max(0.0F, r * r - dy * dy));
   }

   public static void roundFill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
      roundGradient(g, x, y, w, h, r, color, color);
   }

   private static final int FILL = 0;
   private static final int OUTLINE = 1;
   private static final int SIDEWAYS = 2;

   /** Everything a rounded shape depends on. scale 0 = blocky corners, drawn in GUI pixels. */
   private record Key(int kind, int x, int y, int w, int h, int r, int top, int bottom, float scale) {
   }

   /** Shapes already worked out. HUD boxes, bubbles and menu cards ask for the same ones every frame. Render thread only. */
   private static final java.util.Map<Key, QuadBatch.Shape> SHAPES = new java.util.HashMap<>();

   private static void draw(GuiGraphicsExtractor g, Key k) {
      QuadBatch.Shape shape = SHAPES.get(k);
      if (shape == null) {
         if (SHAPES.size() >= 2048) {
            SHAPES.clear();
         }
         shape = new QuadBatch.Shape();
         switch (k.kind) {
            case OUTLINE -> outline(shape, k.x, k.y, k.w, k.h, k.r, k.top, k.scale);
            case SIDEWAYS -> sideways(shape, k.w, k.h, k.r, k.top, k.bottom);
            default -> gradient(shape, k.x, k.y, k.w, k.h, k.r, k.top, k.bottom, k.scale);
         }
         SHAPES.put(k, shape);
      }
      if (k.scale <= 0.0F) {
         QuadBatch.submit(g, shape);
         return;
      }
      g.pose().pushMatrix();
      g.pose().scale(1.0F / k.scale, 1.0F / k.scale);
      QuadBatch.submit(g, shape);
      g.pose().popMatrix();
   }

   /** Left-to-right gradient at the origin, made of 1px columns, with rounded corners. */
   public static void sidewaysGradient(GuiGraphicsExtractor g, int w, int h, int r, int left, int right) {
      if (w > 0 && h > 0) {
         draw(g, new Key(SIDEWAYS, 0, 0, w, h, r, left, right, 0.0F));
      }
   }

   private static void sideways(QuadBatch.Shape q, int w, int h, int r, int left, int right) {
      for (int x = 0; x < w; x++) {
         float t = w <= 1 ? 0.0F : (float)x / (w - 1);
         int inset = 0;
         if (r > 0) {
            float d = x < r ? r - x - 0.5F : x >= w - r ? x - (w - r) + 0.5F : 0.0F;
            if (d > 0.0F) {
               inset = Math.round(r - (float)Math.sqrt(Math.max(0.0F, r * r - d * d)));
            }
         }
         q.fill(x, inset, x + 1, h - inset, Theme.mix(left, right, t));
      }
   }

   /** Rounded rectangle with a vertical gradient (top colour to bottom colour). Smooth edges when enabled. */
   public static void roundGradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int top, int bottom) {
      if (w <= 0 || h <= 0 || ((top | bottom) >>> 24) == 0) {
         return;
      }
      r = Math.min(r, Math.min(w, h) / 2);
      draw(g, new Key(FILL, x, y, w, h, r, top, bottom, smooth() && r > 0 ? scale() : 0.0F));
   }

   private static void gradient(QuadBatch.Shape q, int x, int y, int w, int h, int r, int top, int bottom, float s) {
      if (s <= 0.0F) {
         if (top == bottom) {
            for (int i = 0; i < r; i++) {
               int in = inset(r, i);
               q.fill(x + in, y + i, x + w - in, y + i + 1, top);
               q.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, top);
            }
            q.fill(x, y + r, x + w, y + h - r, top);
         } else {
            // Rounded corners for gradients too: each corner row gets its own colour from the gradient.
            for (int i = 0; i < r; i++) {
               int in = inset(r, i);
               q.fill(x + in, y + i, x + w - in, y + i + 1, Theme.mix(top, bottom, (float)i / Math.max(1, h - 1)));
               q.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, Theme.mix(top, bottom, (float)(h - 1 - i) / Math.max(1, h - 1)));
            }
            if (h - 2 * r > 0) {
               q.gradient(x, y + r, x + w, y + h - r, Theme.mix(top, bottom, (float)r / Math.max(1, h - 1)),
                  Theme.mix(top, bottom, (float)(h - r) / Math.max(1, h - 1)));
            }
         }
         return;
      }
      int X = Math.round(x * s);
      int Y = Math.round(y * s);
      int W = Math.round(w * s);
      int H = Math.round(h * s);
      float R = r * s;
      int band = (int)Math.ceil(R);
      if (top == bottom) {
         // Solid colour: merge runs of rows whose edge is (nearly) the same into one quad each.
         int lim = Math.min(band, H / 2);
         int j = 0;
         while (j < lim) {
            float e = Math.round(edge(R, j + 0.5F) * 4.0F) / 4.0F;
            int n = 1;
            while (j + n < lim && Math.round(edge(R, j + n + 0.5F) * 4.0F) / 4.0F == e) {
               n++;
            }
            span(q, X + e, X + W - e, Y + j, n, top);
            span(q, X + e, X + W - e, Y + H - j - n, n, top);
            j += n;
         }
         if (H - 2 * lim > 0) {
            q.fill(X, Y + lim, X + W, Y + H - lim, top);
         }
         return;
      }
      for (int j = 0; j < band && j < H / 2 + 1; j++) {
         float e = edge(R, j + 0.5F);
         int ct = Theme.mix(top, bottom, (float)j / Math.max(1, H - 1));
         int cb = Theme.mix(top, bottom, (float)(H - 1 - j) / Math.max(1, H - 1));
         span(q, X + e, X + W - e, Y + j, ct);
         if (H - 1 - j > j) {
            span(q, X + e, X + W - e, Y + H - 1 - j, cb);
         }
      }
      if (H - 2 * band > 0) {
         int ct = Theme.mix(top, bottom, (float)band / Math.max(1, H - 1));
         int cb = Theme.mix(top, bottom, (float)(H - band) / Math.max(1, H - 1));
         if (ct == cb) {
            q.fill(X, Y + band, X + W, Y + H - band, ct);
         } else {
            q.gradient(X, Y + band, X + W, Y + H - band, ct, cb);
         }
      }
   }

   public static void roundOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
      if (w <= 0 || h <= 0 || (color >>> 24) == 0) {
         return;
      }
      r = Math.min(r, Math.min(w, h) / 2);
      draw(g, new Key(OUTLINE, x, y, w, h, r, color, color, smooth() && r > 0 ? scale() : 0.0F));
   }

   private static void outline(QuadBatch.Shape q, int x, int y, int w, int h, int r, int color, float s) {
      if (s <= 0.0F) {
         for (int i = 0; i < r; i++) {
            int in = inset(r, i);
            int next = i + 1 < r ? inset(r, i + 1) : 0;
            int len = Math.max(1, in - next);
            if (i == 0) {
               q.fill(x + in, y, x + w - in, y + 1, color);
               q.fill(x + in, y + h - 1, x + w - in, y + h, color);
            } else {
               q.fill(x + in, y + i, x + in + len, y + i + 1, color);
               q.fill(x + w - in - len, y + i, x + w - in, y + i + 1, color);
               q.fill(x + in, y + h - 1 - i, x + in + len, y + h - i, color);
               q.fill(x + w - in - len, y + h - 1 - i, x + w - in, y + h - i, color);
            }
         }
         q.fill(x, y + r, x + 1, y + h - r, color);
         q.fill(x + w - 1, y + r, x + w, y + h - r, color);
         return;
      }
      int X = Math.round(x * s);
      int Y = Math.round(y * s);
      int W = Math.round(w * s);
      int H = Math.round(h * s);
      float R = r * s;
      // Line is one GUI pixel thick (at least one physical pixel).
      float t = Math.max(1.0F, s);
      float Ri = Math.max(0.0F, R - t);
      int band = (int)Math.ceil(R);
      for (int j = 0; j < band && j < H / 2 + 1; j++) {
         float c = j + 0.5F;
         float eo = edge(R, c);
         boolean solid = c < t;
         float ei = solid ? 0.0F : t + edge(Ri, c - t);
         // Top row, then its mirrored bottom row (unless they're the same row).
         int rows = H - 1 - j > j ? 2 : 1;
         for (int k = 0; k < rows; k++) {
            int yy = k == 0 ? Y + j : Y + H - 1 - j;
            if (solid) {
               span(q, X + eo, X + W - eo, yy, color);
            } else {
               span(q, X + eo, X + Math.min(W / 2.0F, ei), yy, color);
               span(q, X + Math.max(W / 2.0F, W - ei), X + W - eo, yy, color);
            }
         }
      }
      if (H - 2 * band > 0) {
         int it = Math.round(t);
         q.fill(X, Y + band, X + it, Y + H - band, color);
         q.fill(X + W - it, Y + band, X + W, Y + H - band, color);
      }
   }
}
