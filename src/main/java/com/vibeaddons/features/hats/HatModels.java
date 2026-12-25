package com.vibeaddons.features.hats;

import java.util.ArrayList;
import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Every hat as a list of coloured boxes, in skin pixels. y counts up from the top of the head (0), x is the player's
 * left, -z is the front; the head is 8 wide, so 4.5 is just outside the skin's second layer.
 */
final class HatModels {
   static final String[] NAMES = {
      "Top Hat", "Crown", "Wizard Hat", "Santa Hat", "Party Hat", "Cowboy Hat", "Chef Hat", "Propeller Cap", "Halo", "Devil Horns",
      "Viking Helmet", "Headphones", "Flower Crown", "Graduation Cap", "Traffic Cone", "Rubber Duck", "Slime", "Antlers", "Frog", "Bunny Ears"
   };
   /** The hat's own colour, used until you pick another. */
   private static final int[] DEFAULTS = {
      0x26262E, 0xF5C542, 0x43309C, 0xC92A2A, 0xE64980, 0x8A5A34, 0xF4F4F0, 0xE03131, 0xFFE680, 0xC92A2A,
      0x9AA3AD, 0x3B3F4A, 0x3E8E41, 0x22252E, 0xF76707, 0xFFD43B, 0x69DB7C, 0x7A5233, 0x57B846, 0xF1F1F4
   };
   /** Box colours that stand for the hat's main colour, and a darker and lighter shade of it. */
   static final int MAIN = -1;
   static final int DARK = -2;
   static final int LIGHT = -3;

   static final int STILL = 0;
   static final int SPIN = 1;
   static final int BOB = 2;
   static final int SQUISH = 3;

   /** A box, turned by rot about pivot (null = not turned). */
   record Part(float x0, float y0, float z0, float x1, float y1, float z1, int color, Quaternionf rot, Vector3f pivot, int anim, boolean glow) {
   }

   private static final Part[][] BUILT = new Part[NAMES.length][];

   private HatModels() {
   }

   static int defaultColor(int hat) {
      return DEFAULTS[hat];
   }

   static Part[] get(int hat) {
      if (BUILT[hat] == null) {
         Builder b = new Builder();
         build(hat, b);
         BUILT[hat] = b.parts.toArray(new Part[0]);
      }
      return BUILT[hat];
   }

   private static final class Builder {
      final List<Part> parts = new ArrayList<>();
      int anim = STILL;
      boolean glow;
      Quaternionf rot;
      Vector3f pivot;

      Builder box(double x0, double y0, double z0, double x1, double y1, double z1, int color) {
         this.parts.add(new Part((float)x0, (float)y0, (float)z0, (float)x1, (float)y1, (float)z1, color,
            this.rot == null ? null : new Quaternionf(this.rot), this.pivot == null ? null : new Vector3f(this.pivot), this.anim, this.glow));
         return this;
      }

      /** A square layer centred on (cx, cz), r pixels to each side. */
      Builder layer(double cx, double cz, double r, double y0, double y1, int color) {
         return this.box(cx - r, y0, cz - r, cx + r, y1, cz + r, color);
      }

      /** Turns the boxes that follow, in degrees, about a point. */
      Builder turn(double px, double py, double pz, double rx, double ry, double rz) {
         this.pivot = new Vector3f((float)px, (float)py, (float)pz);
         this.rot = new Quaternionf().rotateY((float)Math.toRadians(ry)).rotateZ((float)Math.toRadians(rz)).rotateX((float)Math.toRadians(rx));
         return this;
      }

      Builder straight() {
         this.rot = null;
         this.pivot = null;
         return this;
      }

      /** Four walls round the head. */
      Builder ring(double r, double t, double y0, double y1, int color) {
         return this.box(-r, y0, -r, r, y1, -r + t, color).box(-r, y0, r - t, r, y1, r, color)
            .box(-r, y0, -r + t, -r + t, y1, r - t, color).box(r - t, y0, -r + t, r, y1, r - t, color);
      }
   }

   private static void build(int hat, Builder b) {
      switch (hat) {
         case 0 -> b.layer(0, 0, 7, 0, 1, MAIN).layer(0, 0, 4.7, 1, 9, MAIN).layer(0, 0, 4.95, 1, 2.8, 0xB02A37);
         case 1 -> {
            b.ring(5, 0.9, -0.5, 2.5, MAIN);
            for (int s = -1; s <= 1; s++) {
               for (int side = -1; side <= 1; side += 2) {
                  double tall = s == 0 ? 5.4 : 4.4;
                  double c = s * 4.2;
                  double edge = side * 4.55;
                  b.box(c - 0.8, 2.5, edge - 0.45, c + 0.8, tall, edge + 0.45, MAIN);
                  if (s == 0) {
                     b.box(edge - 0.45, 2.5, c - 0.8, edge + 0.45, tall, c + 0.8, MAIN);
                  }
                  int gem = s == 0 ? 0xE03131 : 0x339AF0;
                  b.box(c - 0.6, 0.4, side > 0 ? 4.9 : -5.3, c + 0.6, 1.6, side > 0 ? 5.3 : -4.9, gem);
                  b.box(side > 0 ? 4.9 : -5.3, 0.4, c - 0.6, side > 0 ? 5.3 : -4.9, 1.6, c + 0.6, gem);
               }
            }
         }
         case 2 -> b.layer(0, 0, 7.6, 0, 0.9, MAIN).layer(0, 0, 4.7, 0.9, 3.6, MAIN).layer(0, 0, 4.9, 0.9, 2.1, 0xE8B931)
            .box(-1.1, 0.8, -5.2, 1.1, 2.3, -4.8, 0xFFF3BF)
            .layer(0, 0.3, 3.7, 3.6, 6.4, MAIN).layer(0.3, 0.9, 2.7, 6.4, 9, MAIN).layer(0.8, 1.8, 1.8, 9, 11.2, MAIN).layer(1.5, 3, 1, 11.2, 12.8, MAIN)
            .box(-2.6, 4.4, -3.65, -1.4, 5.6, -3.3, 0xFFE066).box(1.4, 7, -2.05, 2.4, 8, -1.7, 0xFFE066).box(4, 1.9, 1, 4.95, 2.9, 2, 0xFFE066);
         case 3 -> b.layer(0, 0, 5.3, -1, 1.7, 0xF8F9FA).layer(0, 0, 4.6, 1.7, 4.2, MAIN).layer(0.6, 0, 3.7, 4.2, 6.4, MAIN).layer(1.8, 0, 2.8, 6.4, 8.2, MAIN)
            .box(2.4, 6.6, -1.9, 6.4, 8.8, 1.9, MAIN).box(5.4, 4.2, -1.4, 7.4, 7.2, 1.4, MAIN).layer(6.5, 0, 1.6, 1.6, 4.6, 0xF8F9FA);
         case 4 -> {
            int[] stripes = {MAIN, 0xFFE066, MAIN, 0x74C0FC, MAIN};
            for (int i = 0; i < 5; i++) {
               b.layer(0, 0, 3.4 - i * 0.62, i * 1.8, (i + 1) * 1.8, stripes[i]);
            }
            b.layer(0, 0, 1.1, 8.8, 10.8, 0xFFFFFF);
         }
         case 5 -> b.box(-7.4, 0, -6.2, 7.4, 0.9, 6.2, MAIN).box(-8.6, 0.5, -5.2, -7.4, 2.2, 5.2, MAIN).box(7.4, 0.5, -5.2, 8.6, 2.2, 5.2, MAIN)
            .layer(0, 0, 4.7, 0.9, 5, MAIN).layer(0, 0, 4.9, 0.9, 2.1, 0x3B2414).box(-4.5, 5, -4.5, -1.1, 6.3, 4.5, MAIN).box(1.1, 5, -4.5, 4.5, 6.3, 4.5, MAIN)
            .box(-0.9, 0.8, -5.2, 0.9, 2.3, -4.8, 0xF5C542);
         case 6 -> b.layer(0, 0, 4.8, 0, 4, MAIN).layer(0, 0, 6, 4, 7.6, MAIN).layer(0, 0, 4.9, 7.6, 9, MAIN).ring(4.95, 0.3, 3.4, 4, DARK);
         case 7 -> {
            b.box(-4.8, -1.6, -4.8, 0, 1.6, 0, MAIN).box(0, -1.6, -4.8, 4.8, 1.6, 0, 0xFFD43B).box(-4.8, -1.6, 0, 0, 1.6, 4.8, 0x339AF0).box(0, -1.6, 0, 4.8, 1.6, 4.8, 0x51CF66)
               .box(-3.8, 1.6, -3.8, 0, 2.7, 0, MAIN).box(0, 1.6, -3.8, 3.8, 2.7, 0, 0xFFD43B).box(-3.8, 1.6, 0, 0, 2.7, 3.8, 0x339AF0).box(0, 1.6, 0, 3.8, 2.7, 3.8, 0x51CF66)
               .box(-3.6, -1.6, -8, 3.6, -0.8, -4.8, 0x339AF0).layer(0, 0, 0.4, 2.7, 4.8, 0x868E96);
            b.anim = SPIN;
            b.box(-4.6, 4.8, -0.8, 0, 5.2, 0.8, 0xE03131).box(0, 4.8, -0.8, 4.6, 5.2, 0.8, 0x339AF0).layer(0, 0, 0.7, 4.6, 5.6, 0xFFD43B);
         }
         case 8 -> {
            b.anim = BOB;
            b.glow = true;
            for (int i = 0; i < 16; i++) {
               b.turn(0, 0, 0, 0, i * 22.5, 0).box(-1.05, 4, 4.4, 1.05, 5, 5.4, MAIN);
            }
         }
         case 9 -> {
            for (int s = -1; s <= 1; s += 2) {
               b.box(s * 3 - 1.1, -0.6, -1.9, s * 3 + 1.1, 1.6, 0.3, MAIN).box(s * 3.8 - 0.9, 1.6, -1.8, s * 3.8 + 0.9, 3.4, 0, MAIN)
                  .box(s * 4.1 - 0.65, 3.4, -1.9, s * 4.1 + 0.65, 4.9, -0.6, DARK).box(s * 3.8 - 0.4, 4.9, -2, s * 3.8 + 0.4, 6, -1.2, 0x2B2B30);
            }
         }
         case 10 -> {
            b.layer(0, 0, 4.9, -2, 1.4, MAIN).layer(0, 0, 4, 1.4, 2.7, MAIN).ring(5.15, 0.4, -2.2, -0.9, 0xC9973B)
               .box(-0.7, -0.9, -5.2, 0.7, 2.9, 4.4, 0xC9973B).box(-0.7, -5, -5.3, 0.7, -2, -4.7, MAIN);
            for (int s = -1; s <= 1; s += 2) {
               b.box(Math.min(s * 4.8, s * 7), -1, -1.3, Math.max(s * 4.8, s * 7), 1.4, 1.3, 0xF1E8D6)
                  .box(Math.min(s * 6.4, s * 8.4), 0.4, -1, Math.max(s * 6.4, s * 8.4), 3, 1, 0xF1E8D6)
                  .box(Math.min(s * 7.4, s * 8.8), 3, -0.7, Math.max(s * 7.4, s * 8.8), 5.2, 0.7, 0xE0D3BB)
                  .box(Math.min(s * 7.4, s * 8.2), 5.2, -0.4, Math.max(s * 7.4, s * 8.2), 6.6, 0.4, 0xBFAF92);
            }
         }
         case 11 -> {
            b.box(-5.4, 0.3, -1.1, 5.4, 1.5, 1.1, MAIN).box(-4.4, 0.05, -0.9, 4.4, 0.3, 0.9, 0x868E96);
            for (int s = -1; s <= 1; s += 2) {
               b.box(Math.min(s * 4.7, s * 5.6), -3, -1, Math.max(s * 4.7, s * 5.6), 0.3, 1, MAIN)
                  .box(Math.min(s * 4.5, s * 5.3), -6.2, -2.1, Math.max(s * 4.5, s * 5.3), -2, 2.1, 0x22252E)
                  .box(Math.min(s * 5.3, s * 6.6), -5.9, -1.8, Math.max(s * 5.3, s * 6.6), -2.3, 1.8, MAIN);
               b.glow = true;
               b.box(Math.min(s * 6.6, s * 6.8), -4.7, -0.6, Math.max(s * 6.6, s * 6.8), -3.5, 0.6, 0x3BC9DB);
               b.glow = false;
            }
         }
         case 12 -> {
            b.ring(5, 0.8, -1.4, -0.3, MAIN);
            int[] petals = {0xFF8787, 0xFFFFFF, 0xFFD43B, 0xDA77F2, 0x74C0FC};
            for (int i = 0; i < 12; i++) {
               // Three flowers to a side.
               double along = (i % 3 - 1) * 3.4;
               b.turn(0, 0, 0, 0, i / 3 * 90, 0);
               b.box(along - 1.2, -2, -5.7, along + 1.2, 0.4, -5, petals[i * 3 % 5]).box(along - 0.45, -1.25, -5.95, along + 0.45, -0.35, -5.7, petals[i * 3 % 5] == 0xFFD43B ? 0x8A5A34 : 0xFFD43B);
            }
         }
         case 13 -> b.layer(0, 0, 4.8, -1.2, 1.2, MAIN).layer(0, 0, 6.6, 1.2, 2, MAIN).layer(0, 0, 0.6, 2, 2.5, 0xF5C542)
            .box(0, 2, -0.25, 6.7, 2.25, 0.25, 0xF5C542).box(6.6, -2.4, -0.3, 7, 2.25, 0.3, 0xF5C542).box(6.3, -4.2, -0.6, 7.3, -2.4, 0.6, 0xF5C542);
         case 14 -> {
            b.layer(0, 0, 5.6, 0, 1, MAIN);
            for (int i = 0; i < 6; i++) {
               b.layer(0, 0, 4 - i * 0.58, 1 + i * 1.9, 1 + (i + 1) * 1.9, i == 2 || i == 4 ? 0xF8F9FA : MAIN);
            }
         }
         case 15 -> {
            b.anim = BOB;
            b.box(-2.8, 0.2, -2.6, 2.8, 3.4, 3.4, MAIN).box(-1.4, 2.6, 3.2, 1.4, 4.4, 4.4, MAIN).box(-3.4, 1.2, -1.2, -2.8, 2.8, 2.2, DARK).box(2.8, 1.2, -1.2, 3.4, 2.8, 2.2, DARK)
               .box(-2, 3.4, -3.6, 2, 7, 0.4, MAIN).box(-1.2, 4.2, -5, 1.2, 5, -3.6, 0xF76707).box(-2.1, 5.2, -2.8, -1.9, 6.1, -1.9, 0x18181C).box(1.9, 5.2, -2.8, 2.1, 6.1, -1.9, 0x18181C);
         }
         case 16 -> {
            b.anim = SQUISH;
            b.layer(0, 0, 3.6, 0.1, 6.6, MAIN).box(-2.6, 3.6, -3.8, -1, 5.2, -3.6, 0x1F3D24).box(1, 3.6, -3.8, 2.6, 5.2, -3.6, 0x1F3D24).box(-0.4, 1.8, -3.8, 0.8, 2.8, -3.6, 0x1F3D24)
               .box(-3, 6.6, -3, 1, 6.75, 1, LIGHT);
         }
         case 17 -> {
            for (int s = -1; s <= 1; s += 2) {
               b.turn(s * 2.5, 0, 0, 0, 0, s * -22).box(s * 2.5 - 0.6, -0.6, -0.6, s * 2.5 + 0.6, 7.6, 0.6, MAIN)
                  .turn(s * 2.5, 3, 0, 0, 0, s * -62).box(s * 2.5 - 0.5, 3, -0.5, s * 2.5 + 0.5, 6.8, 0.5, MAIN)
                  .turn(s * 3.6, 5.6, 0, 0, 0, s * 18).box(s * 3.6 - 0.5, 5.2, -0.5, s * 3.6 + 0.5, 8.6, 0.5, MAIN).straight();
            }
            b.glow = true;
            b.box(-0.9, -5.4, -5.9, 0.9, -3.6, -4.4, 0xE03131);
         }
         case 18 -> {
            b.anim = SQUISH;
            b.box(-3, 0.1, -3, 3, 2.9, 3, MAIN).box(-2.6, 0.1, -3.2, 2.6, 1.3, -3, 0xE9E3B4).box(-2.8, 2.9, -2.6, -1, 4.5, -0.8, MAIN).box(1, 2.9, -2.6, 2.8, 4.5, -0.8, MAIN)
               .box(-2.4, 3.2, -2.75, -1.4, 4.2, -2.6, 0x18181C).box(1.4, 3.2, -2.75, 2.4, 4.2, -2.6, 0x18181C).box(-1.7, 1.55, -3.1, 1.7, 1.8, -3, 0x2F6B27)
               .box(-4, 0.1, -2.6, -3, 1, -0.6, MAIN).box(3, 0.1, -2.6, 4, 1, -0.6, MAIN).box(-4.2, 0.1, 0.4, -3, 1.6, 3, MAIN).box(3, 0.1, 0.4, 4.2, 1.6, 3, MAIN);
         }
         case 19 -> {
            for (int s = -1; s <= 1; s += 2) {
               b.turn(s * 2, 0, 0, 0, 0, s * -9).box(s * 2 - 1.3, -0.4, -0.5, s * 2 + 1.3, 8, 0.5, MAIN).box(s * 2 - 0.7, 0.6, -0.65, s * 2 + 0.7, 7, -0.5, 0xFFB3C6);
               if (s < 0) {
                  b.straight();
               } else {
                  // One ear folds over.
                  b.turn(2.9, 7.6, 0, 70, 0, -9).box(1.6, 7.4, -0.5, 4.2, 10.4, 0.5, MAIN).straight();
               }
            }
         }
         default -> {
         }
      }
   }
}
