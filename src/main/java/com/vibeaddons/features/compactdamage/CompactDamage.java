package com.vibeaddons.features.compactdamage;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.features.dps.DpsMeter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Compact Damage: rewrites the floating damage numbers in short form (3,865,659 → 3.9m), keeping their colours and
 * symbols. The original value is kept so the DPS Meter still counts the exact damage.
 */
public final class CompactDamage extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_TRAILING_ZEROS = java.util.regex.Pattern.compile("0+$");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_TRAILING_DOT = java.util.regex.Pattern.compile("\\.$");
   public static final CompactDamage INSTANCE = new CompactDamage();
   private static final String[] SUFFIX = {"", "k", "m", "b", "t"};
   static final String[] COLOUR_MODES = {"Original", "Custom", "Custom (keep crit colours)"};

   /** Exact damage of stands this module rewrote, by entity id. */
   private final Map<Integer, Double> originals = new HashMap<>();
   private final Set<Integer> done = new HashSet<>();
   /** Entity id → [the server's name text, the shortened name]. Applied at render time only, never to the entity. */
   private final Map<Integer, Object[]> shown = new java.util.concurrent.ConcurrentHashMap<>();

   private CompactDamage() {
      super("compactdamage", "Compact Damage", "Shortens floating damage numbers, like 3865659 to 3.9m", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "✧";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      SafeEvents.START_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            return;
         }
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ArmorStand stand && stand.tickCount <= 20 && stand.hasCustomName() && !this.done.contains(stand.getId())) {
               this.done.add(stand.getId());
               this.rewrite(stand);
            }
         }
         if (this.done.size() > 4096) {
            this.done.clear();
            this.originals.clear();
            this.shown.clear();
         }
      });
   }

   /** The shortened name to draw for this entity, or null to draw its own name. Called from the name tag mixin. */
   public static Component display(Entity entity) {
      if (!INSTANCE.isEnabled()) {
         return null;
      }
      Object[] o = INSTANCE.shown.get(entity.getId());
      Component name = entity.getCustomName();
      return o != null && name != null && o[0].equals(name.getString()) ? (Component)o[1] : null;
   }

   /** Exact damage of a stand this module shortened, or null. */
   public static Double original(int entityId) {
      return INSTANCE.originals.get(entityId);
   }

   private void rewrite(ArmorStand stand) {
      Component name = stand.getCustomName();
      if (name == null) {
         return;
      }
      double value = DpsMeter.parse(com.vibeaddons.core.util.PlainText.name(stand));
      if (value < 1000.0) {
         return;
      }
      // Hide Dungeon Tags won't draw this number: only its value is needed.
      if (com.vibeaddons.features.dungeons.HideDungeonTags.hide(stand)) {
         this.originals.put(stand.getId(), value);
         return;
      }
      // Flatten to visible chars, each with its style and any legacy § codes in front of it.
      List<Integer> cps = new ArrayList<>();
      List<Style> styles = new ArrayList<>();
      List<String> prefixes = new ArrayList<>();
      StringBuilder pending = new StringBuilder();
      name.visit((style, text) -> {
         int[] arr = text.codePoints().toArray();
         for (int i = 0; i < arr.length; i++) {
            if (arr[i] == '§' && i + 1 < arr.length) {
               pending.append('§').appendCodePoint(arr[++i]);
               continue;
            }
            cps.add(arr[i]);
            styles.add(style);
            prefixes.add(pending.toString());
            pending.setLength(0);
         }
         return Optional.empty();
      }, Style.EMPTY);
      int start = -1;
      int end = -1;
      for (int i = 0; i < cps.size(); i++) {
         int cp = cps.get(i);
         boolean num = Character.isDigit(cp) || (start >= 0 && (cp == ',' || cp == '.'));
         if (num) {
            if (start < 0) start = i;
            end = i + 1;
         } else if (start >= 0) {
            break;
         }
      }
      if (start < 0 || (end < cps.size() && Character.isLetter(cps.get(end)))) {
         return; // no number, or already shortened by Hypixel
      }
      Config c = Config.get();
      String compact = format(value, c.decimals, c.trimZeros);
      boolean recolour = c.colourMode == 1 || c.colourMode == 2 && !isCrit(cps, styles, start, end);
      int len = end - start;
      int numLen = compact.length();
      while (numLen > 0 && Character.isLetter(compact.charAt(numLen - 1))) {
         numLen--;
      }
      MutableComponent out = Component.empty();
      for (int i = 0; i < start; i++) {
         out.append(part(prefixes.get(i), cps.get(i), styles.get(i), recolour ? c.symbolColor : -1, i));
      }
      for (int j = 0; j < compact.length(); j++) {
         int src = start + Math.min(len - 1, (int)((long)j * len / compact.length()));
         out.append(part(prefixes.get(src), compact.charAt(j), styles.get(src), recolour ? (j < numLen ? c.numberColor : c.suffixColor) : -1, start + j));
      }
      for (int i = end; i < cps.size(); i++) {
         out.append(part(prefixes.get(i), cps.get(i), styles.get(i), recolour ? c.symbolColor : -1, i + compact.length() - len));
      }
      this.originals.put(stand.getId(), value);
      // Render-only: the stand keeps Hypixel's name so DPS Meter, hiders and other mods still read the real number.
      this.shown.put(stand.getId(), new Object[]{name.getString(), out});
   }

   /** One char; colour < 0 keeps its original colour, otherwise the palette colour replaces it (Chroma shifts per char). */
   private static Component part(String prefix, int cp, Style style, int colour, int index) {
      String ch = new String(Character.toChars(cp));
      if (colour < 0) {
         return Component.literal(prefix + ch).setStyle(style);
      }
      StringBuilder fmt = new StringBuilder();
      for (int k = 0; k + 1 < prefix.length(); k += 2) {
         char code = Character.toLowerCase(prefix.charAt(k + 1));
         if ("klmno".indexOf(code) >= 0) {
            fmt.append('§').append(code); // keep bold/italic etc., drop § colours so ours shows
         }
      }
      return Component.literal(fmt + ch).setStyle(style.withColor(TextColor.fromRgb(Palette.rgb(colour, index * 0.06F))));
   }

   /** Hypixel crits are wrapped in ✧ and coloured per digit. */
   private static boolean isCrit(List<Integer> cps, List<Style> styles, int start, int end) {
      if (cps.contains((int)'✧') || cps.contains((int)'✯')) {
         return true;
      }
      Set<TextColor> seen = new HashSet<>();
      for (int i = start; i < end; i++) {
         if (styles.get(i).getColor() != null) {
            seen.add(styles.get(i).getColor());
         }
      }
      return seen.size() > 1;
   }

   /** 3865659 → "3.9m" (1 decimal), with k/m/b/t. */
   public static String format(double v, int decimals, boolean trim) {
      int unit = 0;
      double n = v;
      while (unit < SUFFIX.length - 1 && Math.abs(n) >= 1000.0) {
         n /= 1000.0;
         unit++;
      }
      String s = String.format(Locale.ROOT, "%." + decimals + "f", n);
      if (unit < SUFFIX.length - 1 && unit > 0 && Double.parseDouble(s) >= 1000.0) {
         unit++;
         s = String.format(Locale.ROOT, "%." + decimals + "f", n / 1000.0);
      }
      if (trim && s.indexOf('.') >= 0) {
         s = RX_TRAILING_DOT.matcher(RX_TRAILING_ZEROS.matcher(s).replaceAll("")).replaceAll("");
      }
      String suffix = SUFFIX[unit];
      return s + (Config.get().uppercase ? suffix.toUpperCase(Locale.ROOT) : suffix);
   }

   public static final class Config {
      private static Config instance;
      public int decimals = 1;
      public boolean trimZeros = false;
      public boolean uppercase = false;
      /** 0 = original Hypixel colours, 1 = custom, 2 = custom but crits keep their rainbow. */
      public int colourMode = 0;
      public int numberColor = 15;
      public int suffixColor = 6;
      public int symbolColor = 7;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("compactdamage", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("compactdamage", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Compact Damage", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Decimals", 0.0, 3.0, 1.0, () -> c.decimals, v -> c.decimals = (int)Math.round(v),
            v -> Math.round(v) + "  (" + format(3_865_659, (int)Math.round(v), c.trimZeros) + ")"));
         this.rows.add(new Toggle("Trim trailing zeros", () -> c.trimZeros, v -> c.trimZeros = v));
         this.rows.add(new Toggle("Uppercase suffix (M instead of m)", () -> c.uppercase, v -> c.uppercase = v));
         this.rows.add(new Header("Colours"));
         this.rows.add(new Dropdown("Colours", COLOUR_MODES, () -> c.colourMode, v -> c.colourMode = v));
         this.rows.add(new ColorPicker("Number colour", () -> c.numberColor, v -> c.numberColor = v));
         this.rows.add(new ColorPicker("Suffix colour (k/m/b)", () -> c.suffixColor, v -> c.suffixColor = v));
         this.rows.add(new ColorPicker("Symbol colour", () -> c.symbolColor, v -> c.symbolColor = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
