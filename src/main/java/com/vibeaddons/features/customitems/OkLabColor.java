// From Skyblocker's OkLabColor (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see LICENSE-LGPL-3.0.txt.
package com.vibeaddons.features.customitems;

/** Colour interpolation in the OkLab colour space (https://bottosson.github.io/posts/oklab), so gradients don't go muddy. */
final class OkLabColor {
   private OkLabColor() {
   }

   private static float linearize(float c) {
      return c <= 0.04045F ? c / 12.92F : (float)Math.pow((c + 0.055F) / 1.055F, 2.4F);
   }

   private static float delinearize(float c) {
      return c <= 0.0031308F ? c * 12.92F : Math.fma(1.055F, (float)Math.pow(c, 1.0F / 2.4F), -0.055F);
   }

   private static float[] toLab(int rgb) {
      float r = linearize(((rgb >> 16) & 0xFF) / 255.0F);
      float g = linearize(((rgb >> 8) & 0xFF) / 255.0F);
      float b = linearize((rgb & 0xFF) / 255.0F);
      float l = (float)Math.cbrt(Math.fma(0.4122214708F, r, Math.fma(0.5363325363F, g, 0.0514459929F * b)));
      float m = (float)Math.cbrt(Math.fma(0.2119034982F, r, Math.fma(0.6806995451F, g, 0.1073969566F * b)));
      float s = (float)Math.cbrt(Math.fma(0.0883024619F, r, Math.fma(0.2817188376F, g, 0.6299787005F * b)));
      return new float[]{
         Math.fma(0.2104542553F, l, Math.fma(0.7936177850F, m, -0.0040720468F * s)),
         Math.fma(1.9779984951F, l, Math.fma(-2.4285922050F, m, 0.4505937099F * s)),
         Math.fma(0.0259040371F, l, Math.fma(0.7827717662F, m, -0.8086757660F * s))
      };
   }

   /** Mixes two RGB colours; progress 0 gives the first, 1 the second. */
   static int interpolate(int first, int second, float progress) {
      float[] a = toLab(first);
      float[] b = toLab(second);
      float L = Math.fma(progress, b[0] - a[0], a[0]);
      float A = Math.fma(progress, b[1] - a[1], a[1]);
      float B = Math.fma(progress, b[2] - a[2], a[2]);
      float l_ = L + 0.3963377774F * A + 0.2158037573F * B;
      float m_ = L - 0.1055613458F * A - 0.0638541728F * B;
      float s_ = L - 0.0894841775F * A - 1.2914855480F * B;
      float l = l_ * l_ * l_;
      float m = m_ * m_ * m_;
      float s = s_ * s_ * s_;
      float r = Math.fma(4.0767416621F, l, Math.fma(-3.3077115913F, m, 0.2309699292F * s));
      float g = Math.fma(-1.2684380046F, l, Math.fma(2.6097574011F, m, -0.3413193965F * s));
      float bl = Math.fma(-0.0041960863F, l, Math.fma(-0.7034186147F, m, 1.7076147010F * s));
      int ri = Math.round(Math.clamp(delinearize(r) * 255.0F, 0.0F, 255.0F));
      int gi = Math.round(Math.clamp(delinearize(g) * 255.0F, 0.0F, 255.0F));
      int bi = Math.round(Math.clamp(delinearize(bl) * 255.0F, 0.0F, 255.0F));
      return (ri << 16) | (gi << 8) | bi;
   }
}
