package com.vibeaddons.features.profileviewer;

/** XP tables for SkyBlock skills, dungeons, slayers and pets. */
public final class PvLevels {
   static final long[] SKILL = {50, 125, 200, 300, 500, 750, 1000, 1500, 2000, 3500, 5000, 7500, 10000, 15000, 20000, 30000, 50000, 75000,
      100000, 200000, 300000, 400000, 500000, 600000, 700000, 800000, 900000, 1000000, 1100000, 1200000, 1300000, 1400000, 1500000,
      1600000, 1700000, 1800000, 1900000, 2000000, 2100000, 2200000, 2300000, 2400000, 2500000, 2600000, 2750000, 2900000, 3100000,
      3400000, 3700000, 4000000, 4300000, 4600000, 4900000, 5200000, 5500000, 5800000, 6100000, 6400000, 6700000, 7000000};
   static final long[] RUNECRAFTING = {50, 100, 125, 160, 200, 250, 315, 400, 500, 625, 785, 1000, 1250, 1600, 2000, 2465, 3125, 4000, 5000,
      6200, 7800, 9800, 12200, 15300, 19050};
   static final long[] SOCIAL = {50, 100, 150, 250, 500, 750, 1000, 1250, 1500, 2000, 2500, 3000, 3750, 4500, 6000, 8000, 10000, 12500,
      15000, 20000, 25000, 30000, 35000, 40000, 50000};
   static final long[] DUNGEON = {50, 75, 110, 160, 230, 330, 470, 670, 950, 1340, 1890, 2665, 3760, 5260, 7380, 10300, 14400, 20000,
      27600, 38000, 52500, 71500, 97000, 132000, 180000, 243000, 328000, 445000, 600000, 800000, 1065000, 1410000, 1900000, 2500000,
      3300000, 4300000, 5600000, 7200000, 9200000, 12000000, 15000000, 19000000, 24000000, 30000000, 38000000, 48000000, 60000000,
      75000000, 93000000, 116250000};
   static final long[] PET = {100, 110, 120, 130, 145, 160, 175, 190, 210, 230, 250, 275, 300, 330, 360, 400, 440, 490, 540, 600, 660, 730,
      800, 880, 960, 1050, 1150, 1260, 1380, 1510, 1650, 1800, 1960, 2130, 2310, 2500, 2700, 2920, 3160, 3420, 3700, 4000, 4350, 4750,
      5200, 5700, 6300, 7000, 7800, 8700, 9700, 10800, 12000, 13300, 14700, 16200, 17800, 19500, 21300, 23200, 25200, 27400, 29800,
      32400, 35200, 38200, 41400, 44800, 48400, 52200, 56200, 60400, 64800, 69400, 74200, 79200, 84700, 90700, 97200, 104200, 111700,
      119700, 128200, 137200, 146700, 156700, 167700, 179700, 192700, 206700, 221700, 237700, 254700, 272700, 291700, 311700, 333700,
      357700, 383700, 411700, 441700, 476700, 516700, 561700, 611700, 666700, 726700, 791700, 861700, 936700, 1016700, 1101700,
      1191700, 1286700, 1386700, 1496700, 1616700, 1746700, 1886700};

   /** Level reached with xp, plus progress (0..1) into the next level. Past the table, extraPerLevel keeps counting if > 0. */
   static double level(double xp, long[] table, int cap, long extraPerLevel) {
      int lvl = 0;
      double left = xp;
      while (lvl < table.length && lvl < cap && left >= table[lvl]) {
         left -= table[lvl];
         lvl++;
      }
      if (lvl >= table.length && extraPerLevel > 0) {
         double over = left / extraPerLevel;
         return lvl + over;
      }
      if (lvl >= cap || lvl >= table.length) {
         return lvl;
      }
      return lvl + left / table[lvl];
   }

   /**
    * Overflow level: past the cap, every further level costs the same XP as the last real level.
    * Returns the level including overflow (e.g. 63.4 for 60 + 3.4 overflow levels) and is public for the skills-menu tooltip.
    */
   public static double overflowLevel(double xp, long[] table, int cap) {
      double left = xp;
      int lvl = 0;
      while (lvl < cap && lvl < table.length && left >= table[lvl]) {
         left -= table[lvl];
         lvl++;
      }
      if (lvl < cap) {
         return lvl + (lvl < table.length ? left / table[lvl] : 0);
      }
      return lvl + left / table[Math.min(cap, table.length) - 1];
   }

   /** XP past the cap (0 if not maxed). */
   public static double overflowXp(double xp, long[] table, int cap) {
      double need = 0;
      for (int i = 0; i < cap && i < table.length; i++) {
         need += table[i];
      }
      return Math.max(0, xp - need);
   }

   /** Catacombs or class level with progress, counting past 50 at 200M XP a level. */
   public static double dungeonLevel(double xp) {
      return level(xp, DUNGEON, 50, 200_000_000L);
   }

   public static long[] skillTable(String id) {
      return switch (id) {
         case "runecrafting" -> RUNECRAFTING;
         case "social" -> SOCIAL;
         default -> SKILL;
      };
   }

   public static int skillCap(String id) {
      return switch (id) {
         case "runecrafting", "social" -> 25;
         case "fishing", "alchemy", "carpentry", "taming", "hunting" -> 50;
         case "foraging" -> 54;
         default -> 60;
      };
   }

   /** XP for one pet level. The table ends at level 100 for legendary pets; every level after that costs the same. */
   static long petXp(int i) {
      return PET[Math.min(i, PET.length - 1)];
   }

   static int petLevel(double xp, String rarity, int maxLevel) {
      int offset = switch (rarity) {
         case "UNCOMMON" -> 6;
         case "RARE" -> 11;
         case "EPIC" -> 16;
         case "LEGENDARY", "MYTHIC" -> 20;
         default -> 0;
      };
      int lvl = 1;
      double left = xp;
      for (int i = offset; lvl < maxLevel && left >= petXp(i); i++) {
         left -= petXp(i);
         lvl++;
      }
      return lvl;
   }

   /** Total XP needed for each slayer level. */
   static long[] slayerTable(String boss) {
      return switch (boss) {
         case "zombie" -> new long[]{5, 15, 200, 1000, 5000, 20000, 100000, 400000, 1000000};
         case "spider" -> new long[]{5, 25, 200, 1000, 5000, 20000, 100000, 400000, 1000000};
         case "vampire" -> new long[]{20, 75, 240, 840, 2400};
         default -> new long[]{10, 30, 250, 1500, 5000, 20000, 100000, 400000, 1000000};
      };
   }

   static int slayerLevel(String boss, double xp) {
      long[] t = slayerTable(boss);
      int l = 0;
      while (l < t.length && xp >= t[l]) {
         l++;
      }
      return l;
   }

   static final long[] HOTM = {0, 3000, 9000, 25000, 60000, 100000, 150000, 210000, 290000, 400000};
   static final long[] GARDEN = {0, 70, 70, 140, 240, 600, 1500, 2000, 2500, 3000, 10000, 10000, 10000, 10000, 10000};

   static String fmt(double v) {
      double a = Math.abs(v);
      if (a >= 1e9) return String.format(java.util.Locale.ROOT, "%.2fb", v / 1e9);
      if (a >= 1e6) return String.format(java.util.Locale.ROOT, "%.2fm", v / 1e6);
      if (a >= 1e3) return String.format(java.util.Locale.ROOT, "%.1fk", v / 1e3);
      return String.valueOf((long) v);
   }

   static String time(long ms) {
      if (ms <= 0) return "-";
      long s = ms / 1000;
      return s / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60);
   }

   private PvLevels() {
   }
}
