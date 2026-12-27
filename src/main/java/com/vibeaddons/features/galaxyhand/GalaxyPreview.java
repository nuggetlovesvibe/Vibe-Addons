package com.vibeaddons.features.galaxyhand;

public final class GalaxyPreview {
   static final double[][][] PAL = new double[][][]{
      {{0.26, 0.36, 0.92}, {0.7, 0.26, 0.82}, {0.96, 0.52, 0.96}, {0.1, 0.08, 0.38}, {0.95, 0.42, 0.9}, {1.0, 0.88, 0.99}, {1.0, 0.85, 1.0}},
      {{0.02, 0.018, 0.075}, {0.075, 0.045, 0.2}, {0.24, 0.13, 0.52}, {0.0, 0.0, 0.02}, {0.3, 0.5, 1.0}, {0.72, 0.84, 1.0}, {0.55, 0.65, 1.0}},
      {{0.02, 0.1, 0.18}, {0.05, 0.35, 0.35}, {0.3, 1.0, 0.6}, {0.01, 0.04, 0.1}, {0.3, 1.0, 0.7}, {0.8, 1.0, 0.9}, {0.7, 1.0, 0.85}},
      {{0.25, 0.02, 0.02}, {0.8, 0.25, 0.05}, {1.0, 0.7, 0.2}, {0.08, 0.0, 0.0}, {1.0, 0.45, 0.1}, {1.0, 0.9, 0.7}, {1.0, 0.8, 0.55}},
      {{0.0, 0.1, 0.3}, {0.0, 0.55, 0.75}, {0.4, 0.95, 1.0}, {0.0, 0.03, 0.12}, {0.2, 0.85, 1.0}, {0.8, 0.97, 1.0}, {0.75, 0.95, 1.0}},
      {{0.9, 0.9, 0.92}, {1.0, 1.0, 1.0}, {0.8, 0.8, 0.84}, {0.97, 0.97, 0.98}, {0.35, 0.35, 0.4}, {0.05, 0.05, 0.06}, {0.7, 0.7, 0.74}},
      {{0.85, 0.45, 0.65}, {1.0, 0.75, 0.85}, {1.0, 0.95, 0.98}, {0.55, 0.2, 0.4}, {1.0, 0.55, 0.75}, {1.0, 0.95, 0.97}, {1.0, 1.0, 1.0}},
      {{0.26, 0.36, 0.92}, {0.7, 0.26, 0.82}, {0.96, 0.52, 0.96}, {0.1, 0.08, 0.38}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}},
      {{0.0, 0.0, 0.0}, {0.02, 0.02, 0.03}, {0.05, 0.05, 0.06}, {0.0, 0.0, 0.0}, {0.9, 0.9, 1.0}, {1.0, 1.0, 1.0}, {0.6, 0.6, 0.65}},
      {{0.35, 0.05, 0.3}, {1.0, 0.55, 0.2}, {1.0, 0.35, 0.45}, {0.15, 0.02, 0.15}, {1.0, 0.5, 0.3}, {1.0, 0.9, 0.8}, {1.0, 0.8, 0.7}},
      {{0.0, 0.12, 0.05}, {0.1, 0.6, 0.3}, {0.6, 1.0, 0.5}, {0.0, 0.05, 0.02}, {0.3, 1.0, 0.5}, {0.85, 1.0, 0.9}, {0.75, 1.0, 0.8}},
      {{0.1, 0.05, 0.2}, {0.55, 0.35, 0.05}, {1.0, 0.85, 0.35}, {0.05, 0.02, 0.1}, {1.0, 0.8, 0.3}, {1.0, 0.95, 0.75}, {1.0, 0.9, 0.6}},
      {{0.08, 0.0, 0.0}, {0.45, 0.0, 0.05}, {0.9, 0.1, 0.15}, {0.0, 0.0, 0.0}, {1.0, 0.15, 0.2}, {1.0, 0.7, 0.7}, {0.9, 0.4, 0.4}},
      {{0.55, 0.75, 1.0}, {1.0, 0.6, 0.85}, {1.0, 0.95, 1.0}, {0.4, 0.5, 0.85}, {0.6, 0.85, 1.0}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}},
      {{0.05, 0.1, 0.0}, {0.35, 0.65, 0.0}, {0.8, 1.0, 0.1}, {0.02, 0.05, 0.0}, {0.6, 1.0, 0.0}, {0.9, 1.0, 0.7}, {0.8, 1.0, 0.5}},
      {{0.55, 0.7, 0.85}, {0.85, 0.95, 1.0}, {1.0, 1.0, 1.0}, {0.3, 0.45, 0.65}, {0.7, 0.9, 1.0}, {1.0, 1.0, 1.0}, {1.0, 1.0, 1.0}},
      {{0.15, 0.1, 0.35}, {0.55, 0.45, 0.85}, {0.85, 0.75, 1.0}, {0.06, 0.04, 0.18}, {0.75, 0.6, 1.0}, {0.95, 0.9, 1.0}, {0.9, 0.85, 1.0}}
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
      double gy = Math.max(0.0, Math.min(1.0, (uy + ux * 0.35) * 0.9 + 0.55));
      double k = ss(0.0, 1.0, gy);
      double r = P[0][0] + (P[1][0] - P[0][0]) * k;
      double g = P[0][1] + (P[1][1] - P[0][1]) * k;
      double b = P[0][2] + (P[1][2] - P[0][2]) * k;
      double per = 18.0;
      double qx = px * 1.5;
      double qy = py * 1.5;
      double wx = fbm(qx + t * 0.04, qy + t * 0.025, per);
      double wy = fbm(qx - t * 0.035 + 5.2, qy + t * 0.05 + 5.2, per);
      double neb = fbm(qx + wx * 1.8 + t * 0.015, qy + wy * 1.8 - t * 0.01, per);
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
         double[] c = hueRotate(r, g, b, t * 0.6 + ux * 0.8 + yaw01 * Math.PI * 2.0);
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
      double[] line = PAL[st][5].clone();
      if (st == 7) {
         double[] c = hueRotate(0.95, 0.42, 0.9, t * 0.6 + yaw01 * Math.PI * 2.0);
         line = new double[]{0.7 + 0.3 * c[0], 0.7 + 0.3 * c[1], 0.7 + 0.3 * c[2]};
      }
      // Outline brightness above 100% pushes the line to full white (black on Void).
      double lift = Math.max(0.0, Math.min(1.0, ob - 1.0));
      double tgt = st == 5 ? 0.0 : 1.0;
      for (int i = 0; i < 3; i++) {
         line[i] += (tgt - line[i]) * lift;
      }

      double[] glow = PAL[st][4].clone();
      if (st == 7) {
         glow = hueRotate(0.95, 0.42, 0.9, t * 0.6 + yaw01 * Math.PI * 2.0);
      }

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
            double inner = 10000.0;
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
                     // Edges at the corner nearest to you are inner ones: another side of the arm is behind them.
                     double[] split = splitEdges(ARM[f], fx, fy);
                     edge = split[0];
                     inner = split[1];
                     shadeK = ARM_SHADE[f];
                     break;
                  }
               }
            }

            if (edge < 0.0) {
               out[y * 140 + x] = 0;
            } else {
               double ux = 0.35 + fx / 140.0 * 1.1;
               double uy = 0.15 - fy / 180.0 * 1.3;
               double[] c = color(ux, uy, s, t, phase, vaporAngle, yaw01, pitch01);
               double shade = 0.6 + 0.48 * shadeK;
               double r = c[0] * shade;
               double g = c[1] * shade;
               double b = c[2] * shade;
               boolean outline = useBody ? s.bodyOutline : s.outline;
               double ePx = outline ? Math.min(edge, inner) / pxPerScreenPx : 10000.0;
               double solidEdge = 0.0;
               if (outline && s.outlineStyle > 0) {
                  double[] o = fancyOutline(s.outlineStyle, edge / pxPerScreenPx * 1.6, inner / pxPerScreenPx * 1.6, ux, uy, t);
                  double light = Math.min(1.5, (o[1] * 0.95 + o[2]) * ob);
                  double k = Math.min(1.0, o[0] * Math.min(ob, 1.0));
                  double[] rgb = new double[]{r, g, b};
                  for (int i = 0; i < 3; i++) {
                     double to;
                     if (st == 5) {
                        rgb[i] += (glow[i] - rgb[i]) * Math.min(0.9, light * 0.75);
                        to = 0.05;
                     } else {
                        rgb[i] += glow[i] * light * (1.0 - 0.35 * Math.min(1.0, rgb[i]));
                        to = line[i] + (1.0 - line[i]) * o[3];
                     }
                     rgb[i] += (to - rgb[i]) * k;
                  }
                  r = rgb[0];
                  g = rgb[1];
                  b = rgb[2];
                  solidEdge = Math.min(1.0, k + o[1]);
                  ePx = 10000.0;
               } else if (s.look > 0) {
                  // Soft glow fading inwards from the edges, like galaxy_look_apply in the shader.
                  double e = Math.max(0.0, 1.0 - ePx / 11.0);
                  double gl = e * e * e * (st == 5 ? 0.6 * Math.min(ob, 1.5) : 0.62 * ob);
                  r += st == 5 ? (glow[0] - r) * gl : glow[0] * gl;
                  g += st == 5 ? (glow[1] - g) * gl : glow[1] * gl;
                  b += st == 5 ? (glow[2] - b) * gl : glow[2] * gl;
               }
               double ln = Math.max((1.0 - ss(1.25, 2.25, ePx)) * Math.min(ob, 1.0), spark);
               r += (line[0] - r) * ln;
               g += (line[1] - g) * ln;
               b += (line[2] - b) * ln;
               // Same as galaxy_finish in the shader.
               double lum = Math.min(1.0, Math.max(r, Math.max(g, b)));
               double solid = Math.max(Math.max(solidEdge, ln), 0.6 * ss(0.08, 0.80, st == 5 ? 1.0 - lum : lum));
               int alpha = (int)Math.round(255.0 * (1.0 - s.transparency * (1.0 - solid)));
               out[y * 140 + x] = abgr(r, g, b, alpha);
            }
         }
      }
   }

   /** The Neon, Plasma and Crystal outlines of galaxy_edge_light: {line, near glow, wide glow, whiteness}. */
   private static double[] fancyOutline(int kind, double e, double in, double ux, double uy, double t) {
      double fade = ss(46.0, 25.0, e);
      if (kind == 1) {
         double hum = 0.93 + 0.07 * Math.sin(t * 2.3) + 0.10 * Math.sin(ux * 5.0 + uy * 4.0 - t * 1.3);
         return new double[]{
            Math.max(1.0 - ss(2.0, 4.0, e), 0.34 * (1.0 - ss(0.4, 1.6, in))),
            (1.25 * Math.exp(-e / 7.0) + 0.22 * Math.exp(-in / 4.0)) * hum,
            (Math.exp(-e / 17.0) * fade + 0.10 * Math.exp(-in / 10.0)) * 0.70 * hum,
            0.72
         };
      }
      if (kind == 2) {
         double n = fbm(ux * 9.0 + t * 0.25, uy * 9.0 - t * 0.55, 0.0);
         double n2 = noise(ux * 26.0 - t * 1.1, uy * 26.0 + t * 0.8, 0.0);
         double reach = 5.0 + 40.0 * ss(0.30, 0.78, n) * (0.65 + 0.35 * n2);
         double x = Math.max(0.0, Math.min(1.0, 1.0 - e / reach));
         double charge = Math.pow(0.5 + 0.5 * Math.sin((ux * 0.8 + uy) * 9.0 - t * 2.4 + n * 5.0), 6.0);
         return new double[]{
            Math.max(1.0 - ss(1.2 + 1.4 * charge, 2.6 + 2.2 * charge, e), 0.28 * (1.0 - ss(0.4, 1.6, in))),
            x * x * (0.55 + 0.9 * charge) + 0.18 * Math.exp(-in / 4.0),
            x * 0.38,
            0.35 + 0.6 * charge
         };
      }
      double sweep = (fract((ux + uy * 0.7) * 0.42 - t * 0.16) - 0.5) * 11.0;
      double gleam = Math.exp(-sweep * sweep);
      double hair = ss(6.4, 7.4, e) * (1.0 - ss(8.0, 9.2, e));
      return new double[]{
         Math.max(Math.max(1.0 - ss(1.3, 2.4, e), hair * (0.35 + 0.5 * gleam)), 0.30 * (1.0 - ss(0.4, 1.5, in))),
         (1.0 - ss(7.0, 9.0, e)) * (0.30 + 0.85 * gleam) + 0.12 * Math.exp(-in / 4.0),
         Math.exp(-e / 13.0) * 0.30 * fade,
         0.45 + 0.5 * gleam
      };
   }

   /** Distance to the nearest outer edge and to the nearest edge shared with another side of the arm. */
   private static double[] splitEdges(double[][] q, double px, double py) {
      double[] near = ARM[0][1];
      double[] best = new double[]{10000.0, 10000.0};
      for (int i = 0; i < 4; i++) {
         double[] a = q[i];
         double[] b = q[(i + 1) % 4];
         double ex = b[0] - a[0];
         double ey = b[1] - a[1];
         double d = Math.abs(ex * (py - a[1]) - ey * (px - a[0])) / Math.hypot(ex, ey);
         int k = java.util.Arrays.equals(a, near) || java.util.Arrays.equals(b, near) ? 1 : 0;
         best[k] = Math.min(best[k], d);
      }
      return best;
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
