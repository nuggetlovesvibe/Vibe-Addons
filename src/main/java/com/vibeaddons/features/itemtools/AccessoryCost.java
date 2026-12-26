package com.vibeaddons.features.itemtools;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What an accessory really costs: its lowest BIN when the Auction House sells it, even if crafting looks cheaper. Only
 * ones you can't buy cost their recipe, with every part at its Bazaar or Auction House price. Plain Java, so it can be
 * tested without the game.
 */
final class AccessoryCost {
   /** coins 0 = no price; about: the lowest BIN isn't looked up yet, so it's the usual price; unlisted: sold on the Auction House, but nobody is selling one now. */
   record Cost(double coins, boolean craft, boolean about, boolean unlisted) {
      static final Cost NONE = new Cost(0, false, false, false);
   }

   /** One recipe: how many of each part, and how many items it makes. */
   record Craft(Map<String, Double> parts, double makes) {
   }

   interface Prices {
      /** 0 = not on the Bazaar. */
      double bazaar(String id);

      /** Lowest BIN now: 0 = none, -1 = unknown. */
      double listed(String id);

      /** Usual Auction House price, 0 = never sold there. */
      double usual(String id);

      boolean soulbound(String id);
   }

   private final Prices prices;
   private final Function<String, List<Craft>> recipes;
   private final Set<String> owned;
   private final Map<String, Cost> memo = new HashMap<>();
   private final Set<String> busy = new HashSet<>();
   /** Parts whose lowest BIN decides a craft cost. */
   final Set<String> parts = new LinkedHashSet<>();

   /** @param owned accessories you have: one of each is free as a part */
   AccessoryCost(Prices prices, Function<String, List<Craft>> recipes, Set<String> owned) {
      this.prices = prices;
      this.recipes = recipes;
      this.owned = owned;
   }

   Cost of(String id) {
      Cost c = this.memo.get(id);
      if (c == null) {
         c = this.price(id, false);
         this.memo.put(id, c);
      }
      return c;
   }

   private Cost price(String id, boolean part) {
      double bz = this.prices.bazaar(id);
      if (bz > 0) {
         return new Cost(bz, false, false, false);
      }
      boolean bound = this.prices.soulbound(id);
      double usual = bound ? 0 : this.prices.usual(id);
      double now = bound ? 0 : this.prices.listed(id);
      if (part && usual > 0) {
         this.parts.add(id);
      }
      if (now > 0) {
         return new Cost(now, false, false, false);
      }
      if (now < 0 && usual > 0) {
         return new Cost(usual, false, true, false);
      }
      // Nobody sells this part right now, so what it usually costs doesn't help.
      Cost craft = part && usual > 0 ? Cost.NONE : this.craft(id);
      return craft.coins > 0 ? craft : new Cost(0, false, false, usual > 0);
   }

   private Cost craft(String id) {
      if (!this.busy.add(id)) {
         return Cost.NONE; // recipe loop
      }
      Cost best = Cost.NONE;
      recipes:
      for (Craft r : this.recipes.apply(id)) {
         double sum = 0;
         boolean about = false;
         for (Map.Entry<String, Double> p : r.parts.entrySet()) {
            double n = p.getValue();
            if (p.getKey().equals("SKYBLOCK_COIN")) {
               sum += n;
               continue;
            }
            if (this.owned.contains(p.getKey())) {
               n--;
            }
            if (n <= 0) {
               continue;
            }
            Cost c = this.price(p.getKey(), true);
            if (c.coins <= 0) {
               continue recipes;
            }
            sum += c.coins * n;
            about |= c.about;
         }
         // Everything already owned: free, but 0 means "no price".
         sum = Math.max(1, sum) / Math.max(1, r.makes);
         if (best.coins == 0 || sum < best.coins) {
            best = new Cost(sum, true, about, false);
         }
      }
      this.busy.remove(id);
      return best;
   }
}
