package com.vibeaddons.features.autosell;

import com.vibeaddons.core.JsonConfig;
import java.util.ArrayList;
import java.util.List;

public final class AutoSellConfig {
   private static AutoSellConfig instance;

   /** quoi!'s default sell list (mostly dungeon junk). */
   public static final List<String> DEFAULT_ITEMS = List.of(
      "enchanted ice", "superboom tnt", "rotten", "skeleton master", "skeleton grunt", "cutlass",
      "skeleton lord", "skeleton soldier", "zombie soldier", "zombie knight", "zombie commander", "zombie lord",
      "skeletor", "super heavy", "heavy", "sniper helmet", "dreadlord", "earth shard", "zombie commander whip",
      "machine gun", "sniper bow", "soulstealer bow", "silent death", "training weight", "beating heart",
      "premium flesh", "mimic fragment", "enchanted rotten flesh", "sign", "enchanted bone", "defuse kit",
      "optical lens", "tripwire hook", "button", "carpet", "lever", "diamond atom", "healing viii splash potion",
      "healing 8 splash potion", "candycomb", "earthen blade", "conjuring", "bouncy"
   );

   public List<String> items = new ArrayList<>(DEFAULT_ITEMS);
   /** Ticks to wait after the menu opens before the first sell. */
   public int startDelay = 2;
   /** Ticks between sells. */
   public int clickDelay = 1;
   public boolean notify = true;

   public static AutoSellConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("autosell", AutoSellConfig.class, AutoSellConfig::new);
         if (instance.items == null) instance.items = new ArrayList<>();
         instance.startDelay = Math.max(0, Math.min(20, instance.startDelay));
         instance.clickDelay = Math.max(1, Math.min(20, instance.clickDelay));
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("autosell", this);
   }
}
