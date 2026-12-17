package com.vibeaddons.core.ui;

import com.vibeaddons.VibeAddons;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

/**
 * Menu and HUD fonts. Bundled TTFs (SIL Open Font License, see licenses/fonts/OFL-*.txt) live in
 * assets/vibeaddons/font; each falls back to the Minecraft font for symbols it lacks.
 */
public final class Fonts {
   public static final String[] NAMES = {"Match style", "Minecraft", "Jersey 15", "Departure Mono", "Chakra Petch", "Tektur", "Old Standard TT",
      "Courgette", "Jersey 10", "Oxanium", "Rajdhani", "Audiowide", "Russo One"};
   /** HUD font choices: the same list, where the first entry follows the menu font. */
   public static final String[] HUD_NAMES = hudNames();
   public static final int MATCH = 0;
   public static final int MINECRAFT = 1;
   /** The clean, non-pixel font the smooth menu styles use. */
   public static final int SLEEK = 4;
   /** Kept so older code still compiles: Inter was removed in 1.0.04, its place is taken by {@link #SLEEK}. */
   @Deprecated
   public static final int INTER = SLEEK;
   private static final String[] IDS = {null, null, "jersey", "departure", "chakra", "tektur", "oldstandard", "courgette", "jersey10", "oxanium",
      "rajdhani", "audiowide", "russoone"};
   /** True while the in-game HUD is drawn (see GuiFontMixin), so HUD text can use its own font. */
   private static boolean hud;
   private static final FontDescription[] DESC = new FontDescription[IDS.length];
   /** Styled text and widths are cached per font + string, so menus don't rebuild them every frame. */
   @SuppressWarnings("unchecked")
   private static final java.util.Map<String, Component>[] COMPONENTS = new java.util.Map[IDS.length];
   @SuppressWarnings("unchecked")
   private static final java.util.Map<String, Integer>[] WIDTHS = new java.util.Map[IDS.length];

   static {
      // One map per font, keyed by the plain string: no "font|text" key is built on every lookup.
      for (int i = 0; i < IDS.length; i++) {
         COMPONENTS[i] = new java.util.HashMap<>();
         WIDTHS[i] = new java.util.HashMap<>();
      }
   }

   private Fonts() {
   }

   /** Maps a font index saved before 1.0.04 (the old 15-font list) to the 1.0.04-1.10.04 list (see {@link #migrateV2}). */
   public static int migrateV1(int old) {
      return switch (old) {
         case 0 -> MATCH;
         case 2 -> 6; // Inter -> Chakra Petch
         case 4 -> 8; // Old Standard TT
         case 7 -> 9; // Courgette
         default -> MINECRAFT;
      };
   }

   /** Maps a font index from the 1.0.04-1.10.04 list (28 entries) to the current one; removed fonts go to the closest kept one. */
   public static int migrateV2(int old) {
      return switch (old) {
         case 0 -> MATCH;
         case 4, 5 -> 2; // Pixelify Sans, Jersey 15 -> Jersey 15
         case 2, 3, 11, 12, 13, 17 -> 3; // Monocraft, Departure, DotGothic16, VT323, Press Start 2P, Doto -> Departure Mono
         case 6 -> 4; // Chakra Petch
         case 7 -> 5; // Tektur
         case 8 -> 6; // Old Standard TT
         case 9 -> 7; // Courgette
         case 10, 14, 15, 16, 18, 19 -> 8; // Silkscreen, Micro 5, Jersey 10, Bytesized, Handjet, Iceland -> Jersey 10
         case 20, 21, 23 -> 9; // Oxanium, Share Tech Mono, Electrolize -> Oxanium
         case 22 -> 10; // Rajdhani
         case 24, 25, 27 -> 11; // Orbitron, Audiowide, Michroma -> Audiowide
         case 26 -> 12; // Russo One
         default -> MINECRAFT;
      };
   }

   private static String[] hudNames() {
      String[] n = NAMES.clone();
      n[0] = "Same as menu";
      return n;
   }

   /** Called around the HUD drawing, so HUD text uses the HUD font. */
   public static void hudPass(boolean on) {
      hud = on;
   }

   /**
    * The font in use: the HUD font while the HUD is drawn (unless it's "Same as menu"), otherwise the menu font, or the
    * style's own font when that is set to Match style.
    */
   public static int active() {
      Theme.Config c = Theme.get();
      if (hud && c.hudFont > MATCH && c.hudFont < NAMES.length) {
         return c.hudFont;
      }
      int f = c.font;
      if (f <= MATCH || f >= NAMES.length) {
         f = Theme.styleDef().font();
      }
      return f;
   }

   private static FontDescription desc() {
      return desc(active());
   }

   private static FontDescription desc(int f) {
      if (IDS[f] == null) {
         return null;
      }
      if (DESC[f] == null) {
         DESC[f] = new FontDescription.Resource(VibeAddons.id(IDS[f]));
      }
      return DESC[f];
   }

   public static Component of(String s) {
      int f = active();
      FontDescription d = desc(f);
      if (d == null) {
         return Component.literal(s);
      }
      java.util.Map<String, Component> cache = COMPONENTS[f];
      if (cache.size() > 2048) {
         cache.clear();
      }
      return cache.computeIfAbsent(s, k -> Component.literal(k).withStyle(st -> st.withFont(d)));
   }

   public static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (desc() == null) {
         g.text(f, s, x, y, color, shadow);
      } else {
         g.text(f, of(s), x, y, color, shadow);
      }
   }

   public static int width(Font f, String s) {
      int font = active();
      if (desc(font) == null) {
         return f.width(s);
      }
      java.util.Map<String, Integer> cache = WIDTHS[font];
      if (cache.size() > 2048) {
         cache.clear();
      }
      Integer w = cache.get(s);
      if (w == null) {
         w = f.width(of(s));
         cache.put(s, w);
      }
      return w;
   }

   /** The font to use for all game text, or null when "Use font everywhere" is off or the font is Minecraft's. */
   public static FontDescription everywhereFont() {
      Theme.Config c = Theme.get();
      return c.fontEverywhere ? desc() : null;
   }

   public static boolean isDefault(FontDescription d) {
      return d instanceof FontDescription.Resource r && "minecraft".equals(r.id().getNamespace()) && "default".equals(r.id().getPath());
   }
}
