package com.vibeaddons.core;

/** Menu categories, in sidebar order. Each has an accent colour used for its sidebar icon and card markers. */
public enum Category {
   ALL("All", 0xFFE6E6EE, "☰"),
   FISHING("Fishing", 0xFF55AAFF, "⚓"),
   DUNGEONS("Dungeons", 0xFFFF5555, "☠"),
   MINING("Mining", 0xFF55FFFF, "⛏"),
   FORAGING("Foraging", 0xFF55FF55, "♣"),
   FARMING("Farming", 0xFFFFFF55, "✿"),
   COMBAT("Combat", 0xFFFFAA00, "⚔"),
   SLAYERS("Slayers", 0xFFAA55FF, "☣"),
   RIFT("Rift", 0xFFAA00AA, "♒"),
   VISUAL("Visual", 0xFFFF77FF, "✦"),
   COSMETICS("Cosmetics", 0xFFFFAAD4, "❀"),
   MISC("Misc", 0xFFAAAAAA, "⚙");

   public final String displayName;
   public final int color;
   public final String icon;

   Category(String displayName, int color, String icon) {
      this.displayName = displayName;
      this.color = color;
      this.icon = icon;
   }
}
