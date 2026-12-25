package com.vibeaddons.core.opts;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;
import java.util.HashMap;
import java.util.Map;

/** Small per-module settings store (config/vibeaddons/modopts.json), keyed "featureId.key". */
public final class Opts {
   private static Opts instance;
   public Map<String, Boolean> bools = new HashMap<>();
   public Map<String, Double> nums = new HashMap<>();
   public Map<String, Integer> colors = new HashMap<>();

   static Opts get() {
      if (instance == null) {
         instance = JsonConfig.load("modopts", Opts.class, Opts::new);
         if (instance.bools == null) instance.bools = new HashMap<>();
         if (instance.nums == null) instance.nums = new HashMap<>();
         if (instance.colors == null) instance.colors = new HashMap<>();
      }
      return instance;
   }

   static void save() {
      JsonConfig.save("modopts", get());
   }

   public static boolean b(String id, String key, boolean def) {
      Boolean v = get().bools.get(id + "." + key);
      return v == null ? def : v;
   }

   public static double n(String id, String key, double def) {
      Double v = get().nums.get(id + "." + key);
      return v == null ? def : v;
   }

   public static int i(String id, String key, int def) {
      return (int)Math.round(n(id, key, def));
   }

   /** Opaque ARGB of a colour option, whatever the picker stored (palette entry, chroma or custom colour). */
   public static int color(String id, String key, int def) {
      return Palette.argb(stored(id, key, def));
   }

   /** The colour picker's own value. */
   static int stored(String id, String key, int def) {
      Integer v = get().colors.get(id + "." + key);
      return v == null ? def : v;
   }

   /** Saves a yes/no option from outside its settings screen. */
   public static void set(String id, String key, boolean value) {
      get().bools.put(id + "." + key, value);
      save();
   }

   static void reset(String id) {
      String p = id + ".";
      get().bools.keySet().removeIf(k -> k.startsWith(p));
      get().nums.keySet().removeIf(k -> k.startsWith(p));
      get().colors.keySet().removeIf(k -> k.startsWith(p));
   }
}
