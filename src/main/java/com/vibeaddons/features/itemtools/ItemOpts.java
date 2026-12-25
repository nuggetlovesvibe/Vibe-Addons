package com.vibeaddons.features.itemtools;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemlist.RecipeScreen;
import com.vibeaddons.features.itemvalue.ItemValue;
import net.minecraft.client.gui.screens.Screen;

/** Small helpers for the list screens: flipping a saved option and opening the shop for an item. */
final class ItemOpts {
   private ItemOpts() {
   }

   static void flip(String id, String key, boolean def) {
      Opts.set(id, key, !Opts.b(id, key, def));
   }

   /** What clicking a row does: "recipe", "search" or null (no recipe and not sold). */
   static String action(String id, boolean recipe) {
      ItemRepo.Entry e = ItemRepo.get(id);
      boolean known = e != null && !e.recipes.isEmpty();
      return recipe ? known ? "§eClick to open its recipe" : null : "§eClick to search for it";
   }

   /** Opens the item's recipes, or a Bazaar / Auction House search for it. */
   static void buy(Screen from, String id, String name, boolean recipe) {
      if (recipe) {
         RecipeScreen.open(from, id, false);
      } else {
         ItemTools.run((ItemValue.onBazaar(id) ? "bz " : "ahs ") + Skyblock.strip(name).trim());
      }
   }
}
