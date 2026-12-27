package com.vibeaddons.features.itemtools;

import com.vibeaddons.core.util.Skyblock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What an accessory requires before it gives power.
 *
 * @param text as printed, such as "Zombie Slayer 7"
 * @param kind what the level is of ("Zombie Slayer", "Heart of the Mountain"), or null when it isn't a level
 */
record AccessoryNeed(String text, String kind, int level) {
   private static final Pattern LINE = Pattern.compile("^[☠❣] Requires (.+?)\\.?$");
   private static final Pattern LEVEL = Pattern.compile("^(\\w+ Slayer|Heart of the Mountain)(?: Tier)? (\\d+)$");

   /** The requirement printed in an item's lore, or null. */
   static AccessoryNeed of(List<String> lore) {
      for (String l : lore) {
         if (!l.contains("Requires")) {
            continue;
         }
         Matcher m = LINE.matcher(Skyblock.strip(l).trim());
         if (m.find()) {
            Matcher v = LEVEL.matcher(m.group(1));
            return v.find() ? new AccessoryNeed(m.group(1), v.group(1), Integer.parseInt(v.group(2))) : new AccessoryNeed(m.group(1), null, 0);
         }
      }
      return null;
   }

   /** What is known about your levels. */
   static final class Levels {
      private final Map<String, Integer> exact;
      private final Map<String, Integer> below = new HashMap<>();
      private final Map<String, Integer> reached = new HashMap<>();

      /** @param exact kind → level, only the ones that are known */
      Levels(Map<String, Integer> exact) {
         this.exact = exact;
      }

      /** An accessory you own that does or doesn't work. */
      void seen(AccessoryNeed need, boolean locked) {
         if (need == null || need.kind == null) {
            return;
         }
         if (locked) {
            this.below.merge(need.kind, need.level, Math::min);
         } else {
            this.reached.merge(need.kind, need.level, Math::max);
         }
      }

      /** Whether you surely don't meet it; false when that isn't known. */
      boolean unmet(AccessoryNeed need) {
         if (need == null || need.kind == null || this.reached.getOrDefault(need.kind, 0) >= need.level) {
            return false;
         }
         // A remembered accessory may have started working since, so your real level goes first.
         Integer level = this.exact.get(need.kind);
         return level != null ? level < need.level : this.below.getOrDefault(need.kind, Integer.MAX_VALUE) <= need.level;
      }
   }
}
