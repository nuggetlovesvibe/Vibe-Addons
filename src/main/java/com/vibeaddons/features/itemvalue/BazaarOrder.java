package com.vibeaddons.features.itemvalue;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One order from the Bazaar orders menu, read from its item text. Plain Java, so it can be tested without the game. */
record BazaarOrder(boolean sell, String name, double unit, long amount, double filled, double coinsToClaim, long itemsToClaim) {
   private static final Pattern NAME = Pattern.compile("^(SELL|BUY):? (.+)$");
   private static final Pattern UNIT = Pattern.compile("Price per unit: ([\\d,.]+) coins");
   private static final Pattern AMOUNT = Pattern.compile("(?:Offer|Order) amount: ([\\d,]+)x");
   private static final Pattern FILLED = Pattern.compile("Filled: .*?([\\d.]+)%");
   private static final Pattern COINS = Pattern.compile("You have ([\\d,.]+) coins to claim");
   private static final Pattern ITEMS = Pattern.compile("You have ([\\d,]+) items? to claim");
   private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

   /** @param name item name without colour codes; @param lore lines without colour codes. Null when it isn't an order. */
   static BazaarOrder read(String name, List<String> lore) {
      Matcher n = NAME.matcher(name.trim());
      if (!n.matches()) {
         return null;
      }
      double unit = 0;
      long amount = 0;
      double filled = 0;
      double coins = 0;
      long items = 0;
      for (String l : lore) {
         Matcher m;
         if ((m = UNIT.matcher(l)).find()) {
            unit = num(m.group(1));
         } else if ((m = AMOUNT.matcher(l)).find()) {
            amount = (long) num(m.group(1));
         } else if ((m = FILLED.matcher(l)).find()) {
            filled = Math.min(100, num(m.group(1))) / 100;
         } else if ((m = COINS.matcher(l)).find()) {
            coins = num(m.group(1));
         } else if ((m = ITEMS.matcher(l)).find()) {
            items = (long) num(m.group(1));
         }
      }
      return unit <= 0 || amount <= 0 ? null : new BazaarOrder(n.group(1).equals("SELL"), n.group(2).trim(), unit, amount, filled, coins, items);
   }

   private static double num(String s) {
      return Double.parseDouble(s.replace(",", "").replaceAll("\\.$", ""));
   }

   /** Coins for the part that hasn't been filled yet. */
   double open() {
      return this.unit * this.amount * (1 - this.filled);
   }

   boolean done() {
      return this.filled >= 1;
   }

   /** Whether another order is ahead of this one. top = {lowest sell offer, highest buy order}. */
   boolean beaten(double[] top) {
      // Prices move in steps of 0.1 coins.
      return !this.done() && top != null && (this.sell ? top[0] > 0 && this.unit > top[0] + 0.05 : this.unit < top[1] - 0.05);
   }

   /** Bazaar ids to try for an enchanted book name like "Ultimate Wise V" (empty when it has no level). */
   static List<String> bookIds(String name) {
      int sp = name.lastIndexOf(' ');
      if (sp < 0) {
         return List.of();
      }
      String lv = name.substring(sp + 1);
      int level = 0;
      for (int i = 0; i < ROMAN.length; i++) {
         if (ROMAN[i].equals(lv)) {
            level = i + 1;
         }
      }
      if (level == 0 && lv.matches("\\d{1,2}")) {
         level = Integer.parseInt(lv);
      }
      if (level == 0) {
         return List.of();
      }
      String id = name.substring(0, sp).toUpperCase(Locale.ROOT).replace("'", "").replaceAll("[ -]", "_");
      return List.of("ENCHANTMENT_" + id + "_" + level, "ENCHANTMENT_ULTIMATE_" + id + "_" + level);
   }
}
