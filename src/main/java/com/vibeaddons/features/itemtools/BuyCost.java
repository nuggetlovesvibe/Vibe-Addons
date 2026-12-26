package com.vibeaddons.features.itemtools;

import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.HashMap;
import java.util.Map;

/** Cheapest way to get an item: buy it, or craft it from bought parts. */
final class BuyCost {
   /** coins 0 = no known way to buy or craft it. */
   record Cost(double coins, boolean craft) {
      static final Cost NONE = new Cost(0, false);
   }

   private final Map<String, Cost> memo = new HashMap<>();

   Cost of(String id) {
      Cost hit = this.memo.get(id);
      if (hit != null) {
         return hit;
      }
      double buy = ItemValue.unitPrice(id, true);
      Cost best = buy > 0 ? new Cost(buy, false) : Cost.NONE;
      // Known before its recipes are followed, so recipe loops (block <-> ingot) stop at the buy price.
      this.memo.put(id, best);
      ItemRepo.Entry e = ItemRepo.get(id);
      if (e != null) {
         for (ItemRepo.Recipe r : e.recipes) {
            if (r.type != ItemRepo.RecipeType.CRAFTING && r.type != ItemRepo.RecipeType.FORGE || r.output == null || !r.output.id().equals(id)) {
               continue;
            }
            double c = this.recipe(r);
            if (c > 0 && (best.coins == 0 || c < best.coins)) {
               best = new Cost(c, true);
            }
         }
      }
      this.memo.put(id, best);
      return best;
   }

   private double recipe(ItemRepo.Recipe r) {
      double sum = 0;
      for (ItemRepo.Stack s : r.inputs) {
         if (s == null) {
            continue;
         }
         if (s.id().equals("SKYBLOCK_COIN")) {
            sum += s.amount();
            continue;
         }
         Cost c = this.of(s.id());
         if (c.coins <= 0) {
            return 0;
         }
         sum += c.coins * s.amount();
      }
      return sum / Math.max(1, r.output.amount());
   }
}
