package com.vibeaddons.features.galaxyhand;

import static com.vibeaddons.features.galaxyhand.GalaxyPreview.PAL;
import static com.vibeaddons.features.galaxyhand.GalaxyPreview.PERIOD;
import static com.vibeaddons.features.galaxyhand.GalaxyPreview.fract;
import static com.vibeaddons.features.galaxyhand.GalaxyPreview.hash;
import static com.vibeaddons.features.galaxyhand.GalaxyPreview.mod;
import static com.vibeaddons.features.galaxyhand.GalaxyPreview.noise;
import static com.vibeaddons.features.galaxyhand.GalaxyPreview.ss;

/**
 * The looks other than Classic, drawn on the CPU for the settings preview. Same maths as the look_* functions in
 * galaxyhand_fragment.glsl, so change both together. Palette rows: low, high, accent, void, glow, line, vapour.
 */
final class GalaxyLooks {
   private static final int LOW = 0;
   private static final int HIGH = 1;
   private static final int ACCENT = 2;
   private static final int VOID = 3;
   private static final int GLOW = 4;
   private static final int LINE = 5;
   private static final int VAPOR = 6;
   /** Void: black stars on white. */
   private static final int VOID_STYLE = 5;
   private static final int RAINBOW_STYLE = 7;
   private static final int[][] PAIRS = {{4, 0}, {4, 1}, {4, 2}, {4, 3}, {4, 5}, {4, 6}, {4, 7}, {4, 8}, {1, 3}, {1, 5}, {7, 3}, {7, 5}};

   private GalaxyLooks() {
   }

   static double[] color(double ux, double uy, GalaxySettings s, double t, double phase, double vaporAngle, double yaw01, double pitch01) {
      int st = Math.floorMod(s.style, PAL.length);
      double[][] pal = PAL[st];
      double px = ux;
      double py = uy;
      if (s.backgroundMode == 0) {
         px += yaw01 * PERIOD;
         py += (0.5 - pitch01) * 6.0;
      }
      double[] f = GalaxyPreview.flow(phase, vaporAngle);
      double[] c = switch (s.look) {
         case 1 -> nebula(px, py, f, phase, st, pal);
         case 2 -> spiral(px, py, f, phase, t, st, pal);
         case 3 -> silk(px, py, f, phase, st, pal);
         default -> constellation(px, py, f, phase, t, st, pal);
      };
      px -= f[0] * 0.018;
      py -= f[1] * 0.018;

      if (st != VOID_STYLE) {
         add(c, pal[GLOW], 0.05);
      }
      if (s.starDensity > 0.0F) {
         double dens = s.starDensity * (s.look == 3 ? 0.55 : 1.0);
         double tw = s.twinkle ? s.twinkleBrightness : 0.0;
         double[] sum = new double[3];
         stars(sum, px, py, 6.0, t, 0.040, dens * 1.4, PERIOD, tw, s.starDrift, 1.0, pal[LINE], 1.1);
         stars(sum, px, py + 9.1, 22.0, t, 0.075, dens * 2.2, PERIOD, tw, s.starDrift, 0.0, pal[LINE], 0.75);
         stars(sum, ux + 3.0, uy + 5.3, 9.0, t, 0.045, dens * 0.7, 0.0, tw, s.starDrift, 0.0, pal[GLOW], 0.8);
         if (st == VOID_STYLE) {
            mixTo(c, 0.0, 0.0, 0.0, clamp01((sum[0] + sum[1] + sum[2]) * 0.5));
         } else {
            add(c, sum, 1.0);
         }
      }
      double shoot = shooting(ux, uy, t);
      if (st == VOID_STYLE) {
         mixTo(c, 0.0, 0.0, 0.0, shoot);
      } else {
         add(c, whitened(pal[GLOW], 0.7), shoot * 1.3);
      }
      if (s.vaporOpacity > 0.0F) {
         double angle = vaporAngle > 0.99 ? fract(0.13 + 0.10 * Math.sin(t * 0.05)) : vaporAngle;
         double v = GalaxyPreview.vapor(ux, uy, phase * 0.6, angle) * s.vaporOpacity;
         if (st == VOID_STYLE) {
            mixTo(c, pal[VAPOR], v);
         } else {
            add(c, mixed(pal[VAPOR], pal[GLOW], 0.5), v * 0.20);
         }
      }
      if (st == RAINBOW_STYLE) {
         c = GalaxyPreview.rainbow(c[0], c[1], c[2], t * 0.6 + ux * 1.5 + uy * 1.1 + yaw01 * Math.PI * 2.0);
      }
      if (st != VOID_STYLE) {
         double k = ss(0.55, 1.6, Math.max(c[0], Math.max(c[1], c[2])));
         for (int i = 0; i < 3; i++) {
            c[i] += (1.0 - Math.exp(-c[i] * 1.25) - c[i]) * k;
         }
      }
      for (int i = 0; i < 3; i++) {
         c[i] *= s.brightness;
      }
      return c;
   }

   private static double[] nebula(double px, double py, double[] f, double ph, int st, double[][] pal) {
      double per = PERIOD * 1.5;
      double qx = (px - f[0] * 0.100) * 1.5;
      double qy = (py - f[1] * 0.100) * 1.5;
      double wx = fbm(qx + f[0] * 0.05 + ph * 0.020, qy + f[1] * 0.05 + ph * 0.045, per, 3);
      double wy = fbm(qx + 5.0 + f[0] * 0.03 - ph * 0.040, qy + 1.3 + f[1] * 0.03 - ph * 0.025, per, 3);
      double d = ss(0.25, 0.64, fbm(qx + wx * 2.2, qy + wy * 2.2, per, 5));
      double r = ss(0.80, 1.0, 1.0 - Math.abs(2.0 * fbm(qx * 2.0 + wx * 3.0 + 7.0, qy * 2.0 + wy * 3.0 + 3.1, per * 2.0, 4) - 1.0));
      double dust = ss(0.50, 0.70, fbm(qx * 2.0 + wx * 1.6 + 31.0, qy * 2.0 + wy * 1.6 + 11.7, per * 2.0, 4));
      double[] c = ramp(pal, d);
      if (st == VOID_STYLE) {
         mixTo(c, pal[GLOW], r * 0.35 * d + dust * 0.25);
         return c;
      }
      add(c, pal[GLOW], r * r * (0.10 + 0.75 * d));
      double fine = fbm(qx * 5.0 + wx * 5.0, qy * 5.0 + wy * 5.0, per * 5.0, 3);
      scale(c, 1.0 + (0.45 + 1.15 * fine - 1.0) * d);
      for (int i = 0; i < 3; i++) {
         c[i] += (pal[VOID][i] * 0.75 + c[i] * 0.22 - c[i]) * 0.78 * dust;
      }
      double high = (pal[HIGH][0] + pal[HIGH][1] + pal[HIGH][2]) * 0.33;
      double hot = Math.pow(d, 5.0) * (0.55 - 0.30 * ss(0.2, 0.6, high)) * ss(0.35, 0.75, fine) * (1.0 - 0.6 * dust);
      add(c, whitened(pal[GLOW], 0.30), hot);
      return c;
   }

   /** The gently curling gas behind the galaxies and constellations. */
   private static double backdrop(double px, double py, double ph) {
      double wx = noise(px + ph * 0.05, py + ph * 0.07, PERIOD);
      double wy = noise(px + 9.0 - ph * 0.06, py + ph * 0.04, PERIOD);
      return fbm(px * 2.0 + 0.9 * wx, py * 2.0 + 0.9 * wy, PERIOD * 2.0, 4);
   }

   private static double[] spiral(double px, double py, double[] f, double ph, double t, int st, double[][] pal) {
      final double cellSize = 0.50;
      double bg = backdrop(px - f[0] * 0.105, py - f[1] * 0.105, ph);
      px -= f[0] * 0.040;
      py -= f[1] * 0.040;
      double[] c = mixed(mixed(pal[VOID], pal[LOW], 0.4), pal[HIGH], ss(0.30, 0.80, bg) * 0.65);
      if (st != VOID_STYLE) {
         scale(c, 0.9);
         add(c, pal[ACCENT], 0.16 * ss(0.50, 0.85, bg));
      }
      double cbx = Math.floor(px / cellSize);
      double cby = Math.floor(py / cellSize);
      for (int j = -1; j <= 1; j++) {
         for (int i = -1; i <= 1; i++) {
            double cx = cbx + i;
            double cy = cby + j;
            double hx = mod(cx, PERIOD / cellSize);
            double h = hash(hx + 0.7, cy + 0.7);
            double h2 = hash(hx + 4.3, cy + 4.3);
            double h3 = hash(hx + 9.1, cy + 9.1);
            double dx = px - (cx + 0.5 + (h2 - 0.5) * 0.45) * cellSize;
            double dy = py - (cy + 0.5 + (h3 - 0.5) * 0.45) * cellSize;
            double a0 = h * Math.PI * 2.0;
            double qx = Math.cos(a0) * dx - Math.sin(a0) * dy;
            double qy = (Math.sin(a0) * dx + Math.cos(a0) * dy) / (0.38 + 0.45 * h2);
            double rr = Math.hypot(qx, qy) / (cellSize * (0.58 + 0.36 * h));
            if (rr > 1.0) {
               continue;
            }
            double turn = Math.atan2(qy, qx) * (h3 > 0.5 ? 1.0 : -1.0) * 2.0 + Math.log(rr + 0.04) * 4.6 + ph * 0.45;
            double n = fbm(qx * 11.0 + h * 50.0, qy * 11.0 + h * 50.0, 0.0, 4);
            double arm = 0.5 + 0.5 * Math.cos(turn + (n - 0.5) * 1.1);
            arm *= arm;
            double lane = ss(0.75, 1.0, 0.5 + 0.5 * Math.cos(turn + 1.15 + (n - 0.5)));
            double disk = Math.exp(-rr * 2.6) * ss(1.0, 0.55, rr);
            double core = Math.exp(-rr * rr * 90.0) * 1.1 + Math.exp(-rr * 11.0) * 0.8;
            if (st == VOID_STYLE) {
               mixTo(c, 0.12, 0.12, 0.12, clamp01(disk * arm * (0.4 + n) * 1.3 + core));
               continue;
            }
            scale(c, 1.0 - lane * disk * 0.8);
            double[] armColour = whitened(mixed(pal[ACCENT], pal[GLOW], ss(0.1, 0.6, rr)), 0.12);
            add(c, armColour, 1.35 * disk * (arm * (0.25 + 2.2 * n * n) * 2.3 + 0.20));
            add(c, mixed(new double[]{1.0, 0.90, 0.74}, pal[LINE], 0.35), core);
            double spark = hash(Math.floor(qx * 95.0) + h * 40.0, Math.floor(qy * 95.0) + h * 40.0);
            double round = ss(0.5, 0.0, Math.hypot(fract(qx * 95.0) - 0.5, fract(qy * 95.0) - 0.5)) * 1.8;
            add(c, pal[LINE], ss(0.965, 1.0, spark) * round * arm * disk * (0.7 + 0.5 * Math.sin(t * 2.0 + spark * 900.0)));
         }
      }
      return c;
   }

   private static double[] silk(double px, double py, double[] f, double t, int st, double[][] pal) {
      double ax = (px - f[0] * 0.060) * Math.PI * 1.5;
      double ay = (py - f[1] * 0.060) * Math.PI * 1.5;
      for (int k = 1; k < 5; k++) {
         ax += 0.85 / k * Math.sin(k * ay + t * 0.42 + k * 1.3);
         ay += 0.85 / k * Math.cos(k * ax + t * 0.35 + k * 2.1);
      }
      double v = Math.sin(ax) + Math.cos(ay);
      double fold = 0.5 + 0.5 * Math.sin(v * 2.6 + ay * 0.5);
      double lit = 0.5 + 0.5 * Math.sin(v * 2.6 + ay * 0.5 + 1.1);
      double edge = Math.pow(1.0 - Math.abs(Math.sin(v * 1.3 + ay * 0.25)), 9.0);
      double[] c = ramp(pal, 0.16 + fold * fold * 0.62);
      if (st == VOID_STYLE) {
         scale(c, 0.82 + 0.18 * lit);
         mixTo(c, pal[GLOW], edge * 0.6);
         return c;
      }
      scale(c, 0.45 + 0.80 * lit);
      add(c, pal[ACCENT], 0.22 * lit * lit);
      add(c, pal[GLOW], edge * 0.55);
      add(c, whitened(pal[GLOW], 0.6), Math.pow(edge, 4.0) * 0.45);
      return c;
   }

   private static double[] constellation(double px, double py, double[] f, double ph, double t, int st, double[][] pal) {
      double bg = backdrop(px - f[0] * 0.100, py - f[1] * 0.100, ph);
      px -= f[0] * 0.012;
      py -= f[1] * 0.012;
      double[] c = mixed(pal[VOID], mixed(pal[LOW], pal[HIGH], 0.55), ss(0.30, 0.75, bg));
      if (st != VOID_STYLE) {
         add(c, pal[ACCENT], 0.13 * ss(0.45, 0.85, bg));
      }
      double per = PERIOD * 4.0;
      double qx = px * 4.0;
      double qy = py * 4.0;
      double[] nx = new double[9];
      double[] ny = new double[9];
      double points = 0.0;
      for (int k = 0; k < 9; k++) {
         double cx = Math.floor(qx) + k % 3 - 1;
         double cy = Math.floor(qy) + k / 3 - 1;
         double hx = mod(cx, per);
         double a = hash(hx + 2.2, cy + 2.2);
         double b = hash(hx + 8.4, cy + 8.4);
         nx[k] = cx + 0.5 + 0.34 * Math.sin(t * 0.12 * (0.5 + a) + a * 40.0);
         ny[k] = cy + 0.5 + 0.34 * Math.cos(t * 0.12 * (0.5 + b) + b * 40.0);
         double ex = Math.abs(qx - nx[k]);
         double ey = Math.abs(qy - ny[k]);
         double d2 = ex * ex + ey * ey;
         points += 0.0011 / (d2 + 0.0007) * ss(0.6, 0.0, Math.sqrt(d2)) * 0.75;
         points += (Math.exp(-ex * 60.0 - ey * 9.0) + Math.exp(-ey * 60.0 - ex * 9.0)) * 0.55;
      }
      double lines = 0.0;
      for (int[] pair : PAIRS) {
         double bx = nx[pair[1]] - nx[pair[0]];
         double by = ny[pair[1]] - ny[pair[0]];
         double len = Math.hypot(bx, by);
         double on = ss(1.15, 0.75, len);
         if (on <= 0.0) {
            continue;
         }
         double ax = qx - nx[pair[0]];
         double ay = qy - ny[pair[0]];
         double h = clamp01((ax * bx + ay * by) / (len * len));
         double d = Math.hypot(ax - bx * h, ay - by * h);
         double pulse = Math.exp(-Math.abs(fract(t * 0.22 + len * 7.0) * 1.6 - 0.3 - h) * 9.0);
         lines += (ss(0.022, 0.004, d) * 0.55 + 0.10 * Math.exp(-d * 22.0)) * on * (0.6 + 1.6 * pulse);
      }
      if (st == VOID_STYLE) {
         mixTo(c, 0.05, 0.05, 0.05, clamp01(lines + points));
         return c;
      }
      add(c, pal[GLOW], lines);
      add(c, whitened(pal[GLOW], 0.65), Math.min(points, 1.4));
      return c;
   }

   /** Adds one layer of stars to sum (g_stars2 in the shader). */
   private static void stars(double[] sum, double ux, double uy, double scale, double t, double size, double density, double per,
         double tw, int drift, double flare, double[] tint, double strength) {
      double px = ux * scale;
      double py = uy * scale;
      for (int j = -1; j <= 1; j++) {
         for (int i = -1; i <= 1; i++) {
            double cx = Math.floor(px) + i;
            double cy = Math.floor(py) + j;
            double hx = per > 0.0 ? mod(cx, per * scale) : cx;
            double h = hash(hx, cy);
            if (h < 1.0 - density) {
               continue;
            }
            double r = fract(h * 13.7);
            double r2 = fract(h * 71.3);
            double r3 = fract(h * 157.9);
            double x = cx + 0.5 + (hash(hx + 3.1, cy + 3.1) - 0.5) * 0.6;
            double y = cy + 0.5 + (hash(hx + 7.7, cy + 7.7) - 0.5) * 0.6;
            double fade = 1.0;
            if (drift < 9) {
               double ang = drift == 8
                  ? r * Math.PI * 2.0 + 0.4 * Math.sin(t * (0.05 + r2 * 0.08) + r * 20.0)
                  : drift / 8.0 * Math.PI * 2.0 + (r - 0.5) * 0.35;
               double life = fract(t * (0.10 + 0.20 * r2) / 2.4 + r2 * 7.0 + r);
               x += Math.sin(ang) * (life - 0.5) * 0.9;
               y += Math.cos(ang) * (life - 0.5) * 0.9;
               fade = ss(0.0, 0.25, life) * ss(1.0, 0.75, life);
            }
            double dx = Math.abs(px - x);
            double dy = Math.abs(py - y);
            double l = Math.hypot(dx, dy);
            if (l > 1.0) {
               continue;
            }
            double twinkle = 0.5 + 0.5 * Math.sin(t * (1.2 + r * 2.5) + r * 40.0);
            double mag = (0.25 + 1.5 * r3 * r3 * r3 * r3) * (1.0 + (0.35 + 1.1 * twinkle - 1.0) * tw);
            double sz = size * (0.6 + 0.7 * r3);
            double b = Math.exp(-l * l / (sz * sz)) * 1.6 + 0.35 * Math.exp(-l / (sz * 2.2));
            if (flare > 0.0 && r3 > 0.72) {
               double ax = dx / sz;
               double ay = dy / sz;
               b += flare * (Math.exp(-ax * 2.6 - ay * 0.32) + Math.exp(-ay * 2.6 - ax * 0.32)) * (r3 - 0.72) * 4.0;
            }
            double k = b * mag * fade * ss(1.0, 0.6, l) * strength;
            sum[0] += ((1.0 - 0.32 * r2) * 0.55 + tint[0] * 0.45) * k;
            sum[1] += ((0.78 + 0.04 * r2) * 0.55 + tint[1] * 0.45) * k;
            sum[2] += ((0.60 + 0.40 * r2) * 0.55 + tint[2] * 0.45) * k;
         }
      }
   }

   /** Brightness of a shooting star passing here (g_shooting in the shader). */
   private static double shooting(double ux, double uy, double t) {
      double cx = Math.floor(ux / 1.1);
      double cy = Math.floor(uy / 1.1);
      double best = 0.0;
      for (int k = 0; k < 2; k++) {
         double every = 9.0 + 4.0 * k;
         double clock = t / every + hash(cx + 3.7 + k * 5.1, cy + 3.7 + k * 5.1);
         double turn = Math.floor(clock);
         double go = fract(clock) * every / 0.9;
         if (go > 1.0) {
            continue;
         }
         double a = hash(cx + turn * 0.37 + 1.9, cy + turn * 0.37 + 1.9);
         double b = hash(cx + turn * 0.71 + 6.3, cy + turn * 0.71 + 6.3);
         double dx = a > 0.5 ? 1.0 : -1.0;
         double dy = -0.35 - 0.6 * b;
         double len = Math.hypot(dx, dy);
         dx /= len;
         dy /= len;
         double px = ux - (cx + 0.5 + (b - 0.5) * 0.4) * 1.1 - dx * (go - 0.5) * 0.75;
         double py = uy - (cy + 0.5 + (a - 0.5) * 0.4) * 1.1 - dy * (go - 0.5) * 0.75;
         double along = -(px * dx + py * dy);
         double side = Math.abs(py * dx - px * dy);
         double tail = ss(0.26, 0.0, along) * ss(-0.006, 0.0, along);
         best = Math.max(best, tail * Math.exp(-side * (700.0 - 440.0 * tail)) * Math.sin(go * Math.PI));
      }
      return best;
   }

   /** Colour of gas with density d, dark to bright (g_ramp in the shader). */
   private static double[] ramp(double[][] pal, double d) {
      double[] low = pal[LOW].clone();
      scale(low, 1.15);
      double[] c = mixed(mixed(pal[VOID], pal[LOW], 0.35), low, ss(0.0, 0.30, d));
      mixTo(c, pal[HIGH], ss(0.22, 0.55, d));
      double lum = pal[ACCENT][0] * 0.3 + pal[ACCENT][1] * 0.6 + pal[ACCENT][2] * 0.1;
      mixTo(c, pal[ACCENT], ss(0.50, 0.95, d) * (1.0 - 0.55 * ss(0.3, 0.7, lum)));
      return c;
   }

   private static double fbm(double px, double py, double per, int octaves) {
      double v = 0.0;
      double a = 0.5;
      for (int i = 0; i < octaves; i++) {
         v += a * noise(px, py, per);
         px = px * 2.0 + 17.0;
         py = py * 2.0 + 9.2;
         per *= 2.0;
         a *= 0.5;
      }
      return v / (1.0 - 2.0 * a);
   }

   private static double clamp01(double v) {
      return Math.max(0.0, Math.min(1.0, v));
   }

   private static double[] mixed(double[] a, double[] b, double k) {
      double[] c = a.clone();
      mixTo(c, b, k);
      return c;
   }

   private static double[] whitened(double[] a, double k) {
      double[] c = a.clone();
      mixTo(c, 1.0, 1.0, 1.0, k);
      return c;
   }

   private static void mixTo(double[] c, double[] to, double k) {
      mixTo(c, to[0], to[1], to[2], k);
   }

   private static void mixTo(double[] c, double r, double g, double b, double k) {
      c[0] += (r - c[0]) * k;
      c[1] += (g - c[1]) * k;
      c[2] += (b - c[2]) * k;
   }

   private static void add(double[] c, double[] o, double k) {
      c[0] += o[0] * k;
      c[1] += o[1] * k;
      c[2] += o[2] * k;
   }

   private static void scale(double[] c, double k) {
      c[0] *= k;
      c[1] *= k;
      c[2] *= k;
   }
}
