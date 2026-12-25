package com.vibeaddons.features.trophyfish;

import java.util.Locale;

/** The 18 trophy fish with how to catch each one. Chances and conditions are from the SkyBlock wiki. */
enum Fish {
   SULPHUR_SKITTER("§f", "Sulphur Skitter", "30%", "Anywhere with Sulphur nearby", "Fish within §a4 blocks §7of Sulphur Ore"),
   OBFUSCATED_FISH_1("§f", "Obfuscated-1", "25%", "Anywhere", "Use §aCorrupted Bait§7, or kill", "corrupted sea creatures"),
   STEAMING_HOT_FLOUNDER("§f", "Steaming-Hot Flounder", "20%", "Blazing Volcano", "Keep your bobber within §a2 blocks", "§7of a geyser"),
   GUSHER("§f", "Gusher", "20%", "Blazing Volcano", "Fish about §a10-15 minutes §7after", "the volcano erupts"),
   BLOBFISH("§f", "Blobfish", "25%", "Anywhere", "No requirement"),
   OBFUSCATED_FISH_2("§a", "Obfuscated-2", "20%", "Anywhere", "Use §fObfuscated-1 §7as bait"),
   SLUGFISH("§a", "Slugfish", "15%", "Anywhere", "Leave your bobber out for at least", "§a20 seconds §7before reeling in"),
   FLYFISH("§a", "Flyfish", "8%", "Blazing Volcano", "Stand at least §a8 blocks §7above", "your bobber"),
   OBFUSCATED_FISH_3("§9", "Obfuscated-3", "10%", "Anywhere", "Use §aObfuscated-2 §7as bait"),
   LAVA_HORSE("§9", "Lavahorse", "4%", "Anywhere", "No requirement"),
   MANA_RAY("§9", "Mana Ray", "your Mana / 1,000 (%)", "Anywhere", "Have at least §b1,200 Mana§7.", "More Mana means a better chance"),
   VOLCANIC_STONEFISH("§9", "Volcanic Stonefish", "4%", "Blazing Volcano", "No other requirement"),
   VANILLE("§9", "Vanille", "8%", "Anywhere", "Use a §aStarter Lava Rod §7with", "no enchantments"),
   SKELETON_FISH("§5", "Skeleton Fish", "2%", "Burning Desert or Dragontail", "No other requirement"),
   MOLDFIN("§5", "Moldfin", "2%", "Mystic Marsh or Scarleton", "No other requirement"),
   SOUL_FISH("§5", "Soul Fish", "2%", "Stronghold", "No other requirement"),
   KARATE_FISH("§5", "Karate Fish", "2%", "Dojo", "Fish in the lava around the Dojo"),
   GOLDEN_FISH("§6", "Golden Fish", "rises from 8 to 12 minutes", "Anywhere", "Keep fishing for §a8-12 minutes §7until it",
      "surfaces, hook it until it's weak,", "then reel it in");

   static final String[] TIERS = {"BRONZE", "SILVER", "GOLD", "DIAMOND"};

   /** Rarity colour code. */
   final String color;
   final String title;
   final String chance;
   /** Where on the Crimson Isle. */
   final String where;
   final String[] how;

   Fish(String color, String title, String chance, String where, String... how) {
      this.color = color;
      this.title = title;
      this.chance = chance;
      this.where = where;
      this.how = how;
   }

   /** Name in Hypixel's profile data, such as "lava_horse". */
   String key() {
      return this.name().toLowerCase(Locale.ROOT);
   }

   /** The fish with this plain display name, or null. */
   static Fish byName(String name) {
      for (Fish f : values()) {
         if (f.title.equalsIgnoreCase(name.trim())) {
            return f;
         }
      }
      return null;
   }
}
