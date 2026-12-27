package com.vibeaddons.features.galaxyhand;

public final class GalaxyPreview {
   static final double[][][] PAL = new double[][][]{
      {{0.15, 0.26, 0.92}, {0.74, 0.2, 0.88}, {1.0, 0.5, 0.82}, {0.06, 0.03, 0.3}, {0.98, 0.4, 0.92}, {1.0, 0.88, 0.99}, {1.0, 0.8, 0.98}},
      {{0.02, 0.035, 0.15}, {0.21, 0.09, 0.56}, {0.22, 0.44, 1.0}, {0.0, 0.0, 0.022}, {0.34, 0.52, 1.0}, {0.74, 0.85, 1.0}, {0.5, 0.6, 1.0}},
      {{0.15, 0.05, 0.36}, {0.03, 0.58, 0.48}, {0.42, 1.0, 0.52}, {0.012, 0.025, 0.11}, {0.3, 1.0, 0.68}, {0.82, 1.0, 0.92}, {0.62, 0.8, 1.0}},
      {{0.38, 0.015, 0.03}, {0.98, 0.27, 0.02}, {1.0, 0.8, 0.18}, {0.055, 0.0, 0.02}, {1.0, 0.46, 0.08}, {1.0, 0.92, 0.7}, {1.0, 0.7, 0.4}},
      {{0.0, 0.08, 0.38}, {0.0, 0.5, 0.82}, {0.32, 1.0, 0.86}, {0.0, 0.018, 0.12}, {0.16, 0.84, 1.0}, {0.82, 0.98, 1.0}, {0.6, 1.0, 0.95}},
      {{0.8, 0.8, 0.87}, {0.98, 0.98, 1.0}, {0.6, 0.6, 0.72}, {0.95, 0.95, 0.98}, {0.26, 0.26, 0.34}, {0.05, 0.05, 0.06}, {0.66, 0.66, 0.74}},
      {{0.86, 0.32, 0.58}, {1.0, 0.58, 0.75}, {1.0, 0.9, 0.88}, {0.46, 0.12, 0.38}, {1.0, 0.44, 0.7}, {1.0, 0.94, 0.96}, {1.0, 0.88, 0.9}},
      {{0.28, 0.2, 0.96}, {0.96, 0.22, 0.74}, {1.0, 0.64, 0.28}, {0.08, 0.04, 0.34}, {1.0, 0.66, 0.86}, {1.0, 1.0, 1.0}, {1.0, 0.92, 1.0}},
      {{0.012, 0.015, 0.04}, {0.085, 0.1, 0.205}, {0.34, 0.39, 0.54}, {0.0, 0.0, 0.004}, {0.74, 0.82, 1.0}, {0.95, 0.97, 1.0}, {0.48, 0.54, 0.7}},
      {{0.36, 0.04, 0.4}, {1.0, 0.34, 0.24}, {1.0, 0.74, 0.26}, {0.1, 0.02, 0.2}, {1.0, 0.48, 0.3}, {1.0, 0.9, 0.78}, {1.0, 0.7, 0.66}},
      {{0.0, 0.17, 0.12}, {0.02, 0.64, 0.34}, {0.64, 1.0, 0.4}, {0.0, 0.035, 0.045}, {0.22, 1.0, 0.5}, {0.86, 1.0, 0.9}, {0.6, 1.0, 0.8}},
      {{0.17, 0.04, 0.36}, {0.78, 0.45, 0.04}, {1.0, 0.86, 0.32}, {0.045, 0.01, 0.13}, {1.0, 0.78, 0.24}, {1.0, 0.95, 0.75}, {1.0, 0.84, 0.5}},
      {{0.18, 0.0, 0.025}, {0.68, 0.01, 0.07}, {1.0, 0.26, 0.1}, {0.012, 0.0, 0.008}, {1.0, 0.12, 0.16}, {1.0, 0.72, 0.66}, {0.9, 0.3, 0.3}},
      {{0.3, 0.6, 1.0}, {1.0, 0.44, 0.8}, {1.0, 0.88, 0.96}, {0.28, 0.3, 0.86}, {0.5, 0.82, 1.0}, {1.0, 0.97, 1.0}, {1.0, 0.92, 1.0}},
      {{0.04, 0.18, 0.06}, {0.4, 0.82, 0.0}, {0.95, 1.0, 0.08}, {0.035, 0.015, 0.085}, {0.58, 1.0, 0.04}, {0.92, 1.0, 0.7}, {0.72, 1.0, 0.42}},
      {{0.34, 0.6, 0.92}, {0.7, 0.93, 1.0}, {0.98, 1.0, 1.0}, {0.14, 0.27, 0.58}, {0.58, 0.9, 1.0}, {1.0, 1.0, 1.0}, {0.88, 0.98, 1.0}},
      {{0.21, 0.12, 0.5}, {0.62, 0.4, 0.95}, {1.0, 0.7, 0.84}, {0.05, 0.03, 0.19}, {0.76, 0.56, 1.0}, {0.97, 0.9, 1.0}, {0.96, 0.78, 1.0}}
   };
   static final double PERIOD = 12.0;
   static final double[][][] ARM = new double[][][]{
      {{20.0, 76.0}, {70.0, 54.0}, {92.0, 38.0}, {42.0, 60.0}},
      {{20.0, 76.0}, {70.0, 54.0}, {110.0, 182.0}, {60.0, 204.0}},
      {{70.0, 54.0}, {92.0, 38.0}, {132.0, 166.0}, {110.0, 182.0}}
   };
   static final double[] ARM_SHADE = new double[]{1.0, 0.82, 0.58};
   /** Front view of a player (5 px per model pixel): x0, y0, x1, y1, shade. Head, torso, arms, legs. */
   static final double[][] BODY = new double[][]{
      {50.0, 10.0, 90.0, 50.0, 1.0},
      {50.0, 50.0, 90.0, 110.0, 0.82},
      {30.0, 50.0, 50.0, 110.0, 0.7},
      {90.0, 50.0, 110.0, 110.0, 0.7},
      {50.0, 110.0, 70.0, 170.0, 0.62},
      {70.0, 110.0, 90.0, 170.0, 0.58}
   };
   public static final int HAND_W = 140;
   public static final int HAND_H = 180;

   private GalaxyPreview() {
   }

   public static int glowArgb(int style) {
      double[] c = PAL[style][4];
      return 0xFF000000 | (int)(c[0] * 255.0) << 16 | (int)(c[1] * 255.0) << 8 | (int)(c[2] * 255.0);
   }

   /** Outline colour of a style, 0..1 per channel. second = 0 for the line, 1 for the colour Flow fades to. */
   static float[] outlineColor(int style, double t, double second) {
      int st = Math.floorMod(style, PAL.length);
      double[] c = PAL[st][4];
      if (st == 5) {
         double v = 0.05 + 0.45 * second;
         c = new double[]{v, v, v};
      } else if (st == 7) {
         c = hueRotate(0.95, 0.42, 0.9, t * 0.6 + second * 1.6);
      } else if (second > 0.0) {
         c = partner(PAL[st]);
      }
      return new float[]{(float)Math.min(1.0, c[0]), (float)Math.min(1.0, c[1]), (float)Math.min(1.0, c[2])};
   }

   /** The palette's own colour that stands out most from its glow, at full strength. Same as g_partner in the shader. */
   private static double[] partner(double[][] p) {
      double[] best = p[4];
      double far = -1.0;
      for (int i = 0; i < 3; i++) {
         double top = Math.max(p[i][0], Math.max(p[i][1], p[i][2])) + 0.001;
         double[] c = new double[]{p[i][0] / top, p[i][1] / top, p[i][2] / top};
         double d = Math.hypot(Math.hypot(c[0] - p[4][0], c[1] - p[4][1]), c[2] - p[4][2]);
         if (d > far) {
            far = d;
            best = c;
         }
      }
      return best;
   }

   static double fract(double x) {
      return x - Math.floor(x);
   }

   static double hash(double px, double py) {
      px = fract(px * 123.34);
      py = fract(py * 456.21);
      double d = px * (px + 45.32) + py * (py + 45.32);
      px += d;
      py += d;
      return fract(px * py);
   }

   static double noise(double px, double py, double per) {
      double ix = Math.floor(px);
      double iy = Math.floor(py);
      double fx = px - ix;
      double fy = py - iy;
      fx = fx * fx * (3.0 - 2.0 * fx);
      fy = fy * fy * (3.0 - 2.0 * fy);
      double x0 = ix;
      double x1 = ix + 1.0;
      if (per > 0.0) {
         x0 = mod(ix, per);
         x1 = mod(x1, per);
      }

      double a = hash(x0, iy);
      double b = hash(x1, iy);
      double c = hash(x0, iy + 1.0);
      double d = hash(x1, iy + 1.0);
      return (a + (b - a) * fx) * (1.0 - fy) + (c + (d - c) * fx) * fy;
   }

   static double mod(double x, double m) {
      return x - m * Math.floor(x / m);
   }

   static double fbm(double px, double py, double per) {
      double v = 0.0;
      double a = 0.5;

      for (int i = 0; i < 5; i++) {
         v += a * noise(px, py, per);
         px = px * 2.0 + 17.0;
         py = py * 2.0 + 9.2;
         per *= 2.0;
         a *= 0.5;
      }

      return v;
   }

   static double ss(double e0, double e1, double x) {
      double t = Math.max(0.0, Math.min(1.0, (x - e0) / (e1 - e0)));
      return t * t * (3.0 - 2.0 * t);
   }

   static double stars(double ux, double uy, double scale, double t, double size, double density, double tw, int drift) {
      double px = ux * scale;
      double py = uy * scale;
      double cbx = Math.floor(px);
      double cby = Math.floor(py);
      double best = 0.0;
      int reach = drift >= 9 ? 0 : 1;

      for (int i = -reach; i <= reach; i++) {
         for (int j = -reach; j <= reach; j++) {
            double cx = cbx + i;
            double cy = cby + j;
            double hx = mod(cx, 12.0 * scale);
            double h = hash(hx, cy);
            if (!(h < 1.0 - density)) {
               double r = fract(h * 13.7);
               double r2 = fract(h * 71.3);
               double posX = cx + 0.5 + (hash(hx + 3.1, cy + 3.1) - 0.5) * 0.6;
               double posY = cy + 0.5 + (hash(hx + 7.7, cy + 7.7) - 0.5) * 0.6;
               double fade = 1.0;
               if (drift < 9) {
                  double ang = drift == 8
                     ? r * Math.PI * 2.0 + 0.4 * Math.sin(t * (0.05 + r2 * 0.08) + r * 20.0)
                     : drift / 8.0 * Math.PI * 2.0 + (r - 0.5) * 0.35;
                  double speed = 0.1 + 0.2 * r2;
                  double life = fract(t * speed / 1.6 + r2 * 7.0 + r);
                  posX += Math.sin(ang) * (life - 0.5) * 1.6;
                  posY += Math.cos(ang) * (life - 0.5) * 1.6;
                  fade = Math.sin(life * Math.PI);
               }

               double d = Math.hypot(px - posX, py - posY);
               if (!(d > size * 6.0)) {
                  double s = 0.5 + 0.5 * Math.sin(t * (1.5 + r * 3.0) + r * 40.0);
                  double twinkle = 1.0 + (0.25 + 1.5 * s * s - 1.0) * tw;
                  best = Math.max(best, (ss(size, 0.0, d) + ss(size * 5.0, 0.0, d) * 0.45) * twinkle * fade);
               }
            }
         }
      }

      return best;
   }

   static double vapor(double ux, double uy, double phase, double angle01) {
      double th = angle01 * Math.PI * 2.0;
      double dx = Math.sin(th);
      double dy = Math.cos(th);
      double px = ux * dx + uy * dy;
      double py = -ux * dy + uy * dx;
      double qx = px * 1.3;
      double qy = py * 1.3;
      double wx = fbm(qx * 0.7 - phase * 0.9, qy * 1.8, 0.0);
      double wy = fbm(qx * 0.7 - phase * 0.7 + 4.0, qy * 1.8 + 2.3, 0.0);
      double v = fbm(qx * 0.5 - phase * 0.8 + wx * 2.2, qy * 2.6 + wy * 2.2, 0.0);
      double bands = 0.6 + 0.4 * Math.sin(qy * 9.0 + wy * 8.0 - phase * 2.0);
      return Math.max(0.0, Math.min(1.0, ss(0.45, 0.85, v) * bands));
   }

   /** Same as g_rainbow in the shader. */
   static double[] rainbow(double r, double g, double b, double a) {
      double hi = Math.max(r, Math.max(g, b));
      double sat = (hi - Math.min(r, Math.min(g, b))) / (hi + 0.001);
      double at = a + (r - b) / (hi + 0.001) * 0.9;
      double[] c = new double[3];
      for (int i = 0; i < 3; i++) {
         double pure = Math.max(0.0, Math.min(1.0, 0.5 + 0.6 * Math.cos(at - i * Math.PI * 2.0 / 3.0)));
         c[i] = hi * (1.0 + (pure - 1.0) * sat);
      }
      return c;
   }

   static double[] hueRotate(double r, double g, double b, double a) {
      double y = 0.299 * r + 0.587 * g + 0.114 * b;
      double i = 0.596 * r - 0.274 * g - 0.322 * b;
      double q = 0.211 * r - 0.523 * g + 0.312 * b;
      double s = Math.sin(a);
      double c = Math.cos(a);
      double i2 = c * i - s * q;
      double q2 = s * i + c * q;
      return new double[]{Math.max(0.0, y + 0.956 * i2 + 0.621 * q2), Math.max(0.0, y - 0.272 * i2 - 0.647 * q2), Math.max(0.0, y - 1.106 * i2 + 1.703 * q2)};
   }

   /** Same as galaxy_flow in the shader: which way the clouds flow, times how far they have come. */
   static double[] flow(double phase, double angle01) {
      if (angle01 > 0.99) {
         return new double[]{0.8 * phase + 3.0 * Math.sin(phase * 0.11), 0.6 * phase + 3.0 * Math.cos(phase * 0.083)};
      }
      double a = angle01 * Math.PI * 2.0;
      return new double[]{Math.sin(a) * phase, Math.cos(a) * phase};
   }

   public static double[] color(double ux, double uy, GalaxySettings s, double t, double phase, double vaporAngle, double yaw01, double pitch01) {
      int st = Math.floorMod(s.style, PAL.length);
      double[][] P = PAL[st];
      if (s.look > 0) {
         return GalaxyLooks.color(ux, uy, s, t, phase, vaporAngle, yaw01, pitch01);
      }
      double lookX = 0.0;
      double lookY = 0.0;
      if (s.backgroundMode == 0) {
         lookX = yaw01 * 12.0;
         lookY = (0.5 - pitch01) * 6.0;
      }

      double px = ux + lookX;
      double py = uy + lookY;
      double per = 18.0;
      double[] f = flow(phase, vaporAngle);
      double qx = (px - f[0] * 0.100) * 1.5;
      double qy = (py - f[1] * 0.100) * 1.5;
      double wx = fbm(qx + f[0] * 0.05 + phase * 0.03, qy + f[1] * 0.05 + phase * 0.045, per);
      double wy = fbm(qx + f[0] * 0.03 - phase * 0.04 + 5.2, qy + f[1] * 0.03 + phase * 0.035 + 5.2, per);
      double neb = fbm(qx + wx * 1.8, qy + wy * 1.8, per);
      double gy = Math.max(0.0, Math.min(1.0, (uy + ux * 0.35) * 0.9 + 0.55 + (neb - 0.48) * 2.4));
      double k = ss(0.0, 1.0, gy);
      double r = P[0][0] + (P[1][0] - P[0][0]) * k;
      double g = P[0][1] + (P[1][1] - P[0][1]) * k;
      double b = P[0][2] + (P[1][2] - P[0][2]) * k;
      double m = ss(0.5, 0.85, neb) * 0.55;
      r += (P[2][0] - r) * m;
      g += (P[2][1] - g) * m;
      b += (P[2][2] - b) * m;
      m = ss(0.5, 0.15, neb) * 0.6;
      r += (P[3][0] - r) * m;
      g += (P[3][1] - g) * m;
      b += (P[3][2] - b) * m;
      double dens = s.starDensity;
      double tw = s.twinkle ? s.twinkleBrightness : 0.0;
      int dr = s.starDrift;
      double sr = stars(px, py, 7.0, t, 0.045, dens, tw, dr) * 1.1
         + stars(px, py + 3.7, 13.0, t, 0.05, dens, tw, dr)
         + stars(px, py + 9.1, 24.0, t, 0.06, dens, tw, dr) * 0.6;
      if (st == 5) {
         double k2 = Math.min(1.0, sr);
         r *= 1.0 - k2;
         g *= 1.0 - k2;
         b *= 1.0 - k2;
      } else {
         r += (0.7 + 0.3 * P[5][0]) * sr;
         g += (0.7 + 0.3 * P[5][1]) * sr;
         b += (0.7 + 0.3 * P[5][2]) * sr;
      }

      double vap;
      if (vaporAngle > 0.99) {
         vap = 0.0;

         for (int i = 0; i < 3; i++) {
            double ang = fract(0.13 + i * 0.37 + 0.06 * Math.sin(t * (0.05 + i * 0.021) + i * 2.1));
            vap = Math.max(vap, vapor(ux + i * 7.3, uy + i * 3.1, phase * (0.8 + i * 0.2), ang) * (1.0 - i * 0.15));
         }
      } else {
         vap = vapor(ux, uy, phase, vaporAngle);
      }

      m = vap * s.vaporOpacity;
      r += (P[6][0] - r) * m;
      g += (P[6][1] - g) * m;
      b += (P[6][2] - b) * m;
      if (st == 7) {
         double[] c = rainbow(r, g, b, t * 0.6 + ux * 1.5 + uy * 1.1 + yaw01 * Math.PI * 2.0);
         r = c[0];
         g = c[1];
         b = c[2];
      }

      return new double[]{r * s.brightness, g * s.brightness, b * s.brightness};
   }

   static int abgr(double r, double g, double b, int alpha) {
      int R = (int)Math.max(0.0, Math.min(255.0, r * 255.0));
      int G = (int)Math.max(0.0, Math.min(255.0, g * 255.0));
      int B = (int)Math.max(0.0, Math.min(255.0, b * 255.0));
      return alpha << 24 | B << 16 | G << 8 | R;
   }

   public static void renderBackground(int[] out, int w, int h, GalaxySettings s, double t, double phase, double vaporAngle, double yaw01, double pitch01) {
      double aspect = (double)w / h;

      for (int y = 0; y < h; y++) {
         double uy = 1.0 - (y + 0.5) / h * 2.0;

         for (int x = 0; x < w; x++) {
            double ux = ((x + 0.5) / w * 2.0 - 1.0) * aspect;
            double[] c = color(ux, uy, s, t, phase, vaporAngle, yaw01, pitch01);
            out[y * w + x] = abgr(c[0], c[1], c[2], 255);
         }
      }
   }

   /**
    * Hand (body = 0) or whole player (body = 1). Between the two, pixels switch over in a sparkly
    * top-to-bottom dissolve with a glowing front; the galaxy colour is still computed once per pixel.
    */
   public static void renderPreview(int[] out, GalaxySettings s, double t, double phase, double vaporAngle, double yaw01, double pitch01, double pxPerScreenPx, double body) {
      int st = Math.floorMod(s.style, PAL.length);
      double ob = s.outlineBrightness;
      float[] tint = outlineColor(s.style, t, 0.0);
      float[] tint2 = outlineColor(s.style, t, 1.0);
      double[] line = new double[3];
      boolean handOnly = body <= 0.0;
      boolean bodyOnly = body >= 1.0;
      // Dissolve front: sweeps a bit past both ends so the transition starts and ends cleanly.
      double front = body * 1.3 - 0.15;

      for (int y = 0; y < 180; y++) {
         for (int x = 0; x < 140; x++) {
            double fx = x + 0.5;
            double fy = y + 0.5;
            boolean useBody = bodyOnly;
            double spark = 0.0;
            if (!handOnly && !bodyOnly) {
               double key = fy / 180.0 + (hash(Math.floor(fx / 5.0), Math.floor(fy / 5.0)) - 0.5) * 0.3;
               useBody = key < front;
               spark = 1.0 - ss(0.0, 0.05, Math.abs(key - front));
            }

            double shadeK = 0.0;
            double edge = -1.0;
            if (useBody) {
               for (double[] r : BODY) {
                  if (fx >= r[0] && fx < r[2] && fy >= r[1] && fy < r[3]) {
                     edge = Math.min(Math.min(fx - r[0], r[2] - fx), Math.min(fy - r[1], r[3] - fy));
                     shadeK = r[4];
                     break;
                  }
               }
            } else {
               for (int f = 0; f < ARM.length; f++) {
                  double d = insideDistance(ARM[f], fx, fy);
                  if (d >= 0.0) {
                     // Only the outside of the whole arm gets a line, not the edges between its sides.
                     edge = outerDistance(ARM[f], fx, fy);
                     shadeK = ARM_SHADE[f];
                     break;
                  }
               }
            }

            double flow = s.lineStyle == 2 ? 0.5 + 0.5 * Math.sin((fx + fy) * 0.05 - t * 1.8) : 0.0;
            for (int i = 0; i < 3; i++) {
               line[i] = tint[i] + (tint2[i] - tint[i]) * flow;
            }
            if (edge < 0.0) {
               // The soft halo around the hand (Glow and Flow).
               double halo = 0.0;
               if (!useBody && s.outline && s.lineStyle > 0) {
                  double k = Math.max(0.0, 1.0 - outsideDistance(fx, fy) / pxPerScreenPx / 9.0);
                  halo = Math.min(1.0, k * k * ob * (s.lineStyle == 1 ? 0.7 : 0.4));
               }
               out[y * 140 + x] = halo < 0.004 ? 0 : abgr(line[0], line[1], line[2], (int)(255.0 * halo));
            } else {
               double ux = 0.35 + fx / 140.0 * 1.1;
               double uy = 0.15 - fy / 180.0 * 1.3;
               double[] c = color(ux, uy, s, t, phase, vaporAngle, yaw01, pitch01);
               double shade = 0.6 + 0.48 * shadeK;
               double r = c[0] * shade;
               double g = c[1] * shade;
               double b = c[2] * shade;
               boolean outline = useBody ? s.bodyOutline : s.outline;
               double ePx = outline ? edge / pxPerScreenPx : 10000.0;
               double ln = Math.max((1.0 - ss(0.9, 1.9, ePx)) * Math.min(ob, 1.0), spark);
               r += (line[0] - r) * ln;
               g += (line[1] - g) * ln;
               b += (line[2] - b) * ln;
               // Same as galaxy_finish in the shader.
               double lum = Math.min(1.0, Math.max(r, Math.max(g, b)));
               double solid = Math.max(ln, 0.6 * ss(0.08, 0.80, st == 5 ? 1.0 - lum : lum));
               int alpha = (int)Math.round(255.0 * (1.0 - s.transparency * (1.0 - solid)));
               out[y * 140 + x] = abgr(r, g, b, alpha);
            }
         }
      }
   }

   /** Distance from a point on one side of the arm to the nearest edge that isn't shared with another side. */
   private static double outerDistance(double[][] q, double px, double py) {
      // Every shared edge touches the corner nearest to you.
      double[] near = ARM[0][1];
      double best = 10000.0;
      for (int i = 0; i < 4; i++) {
         double[] a = q[i];
         double[] b = q[(i + 1) % 4];
         if (!java.util.Arrays.equals(a, near) && !java.util.Arrays.equals(b, near)) {
            best = Math.min(best, segmentDistance(a, b, px, py));
         }
      }
      return best;
   }

   /** Distance from a point outside the arm to the arm. */
   private static double outsideDistance(double px, double py) {
      double best = 10000.0;
      for (double[][] side : ARM) {
         best = Math.min(best, outerDistance(side, px, py));
      }
      return best;
   }

   private static double segmentDistance(double[] a, double[] b, double px, double py) {
      double ex = b[0] - a[0];
      double ey = b[1] - a[1];
      double k = Math.max(0.0, Math.min(1.0, ((px - a[0]) * ex + (py - a[1]) * ey) / (ex * ex + ey * ey)));
      return Math.hypot(px - a[0] - ex * k, py - a[1] - ey * k);
   }

   static double insideDistance(double[][] q, double px, double py) {
      double best = Double.MAX_VALUE;
      int sign = 0;

      for (int i = 0; i < 4; i++) {
         double[] a = q[i];
         double[] b = q[(i + 1) % 4];
         double ex = b[0] - a[0];
         double ey = b[1] - a[1];
         double cr = ex * (py - a[1]) - ey * (px - a[0]);
         int sg = cr >= 0.0 ? 1 : -1;
         if (sign == 0) {
            sign = sg;
         } else if (sg != sign && Math.abs(cr) > 1.0E-9) {
            return -1.0;
         }

         best = Math.min(best, Math.abs(cr) / Math.hypot(ex, ey));
      }

      return best;
   }
}
