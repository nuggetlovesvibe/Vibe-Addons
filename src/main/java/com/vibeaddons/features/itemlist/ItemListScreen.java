package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

public class ItemListScreen extends VibeScreen {
   public ItemListScreen(Screen parent) {
      super("Item List", parent);
   }

   @Override
   protected void buildRows() {
      ItemListConfig c = ItemListConfig.get();
      this.rows.add(new Toggle("Enabled", ItemList.INSTANCE::isEnabled, ItemList.INSTANCE::setEnabled));
      this.rows.add(new Action("Reload items (" + ItemRepo.status() + ")", () -> ItemRepo.load(true)));
      this.rows.add(new Header("General"));
      this.rows.add(new Slider("Max width", 25, 100, 5, () -> c.maxWidth * 100, v -> c.maxWidth = (float) (v / 100), v -> Math.round(v) + "%"));
      this.rows.add(new Dropdown("Item list side", ItemListConfig.SIDES, () -> c.listSide, v -> c.listSide = v));
      this.rows.add(new Toggle("Scroll to navigate", () -> c.scrollToNavigate, v -> c.scrollToNavigate = v));
      this.rows.add(new Dropdown("Left click", ItemListConfig.CLICK_ACTIONS, () -> c.leftClickAction, v -> c.leftClickAction = v));
      this.rows.add(new Dropdown("Middle click", ItemListConfig.CLICK_ACTIONS, () -> c.middleClickAction, v -> c.middleClickAction = v));
      this.rows.add(new Dropdown("Right click", ItemListConfig.CLICK_ACTIONS, () -> c.rightClickAction, v -> c.rightClickAction = v));
      this.rows.add(new Toggle("Show outside SkyBlock", () -> c.showOutsideSkyblock, v -> c.showOutsideSkyblock = v));
      this.rows.add(new Header("Main item panel"));
      this.rows.add(new Slider("Item size (Ctrl+scroll)", 8, 48, 2, () -> c.itemSize, v -> c.itemSize = (int) Math.round(v), v -> Math.round(v) + "px"));
      this.rows.add(new Toggle("Center search bar", () -> c.centeredSearchBar, v -> c.centeredSearchBar = v));
      this.rows.add(new Dropdown("Hide list when", ItemListConfig.HIDE_WHEN, () -> c.hideListWhen, v -> c.hideListWhen = v));
      this.rows.add(new Dropdown("Filter", ItemListConfig.FILTERS, () -> c.filter, v -> c.filter = v));
      this.rows.add(new Toggle("Prioritize prefix matches", () -> c.prioritizePrefixMatches, v -> c.prioritizePrefixMatches = v));
      this.rows.add(new Toggle("Fuzzy search", () -> c.fuzzySearch, v -> c.fuzzySearch = v));
      this.rows.add(new Toggle("Clear search on restart", () -> c.clearSearchOnRestart, v -> c.clearSearchOnRestart = v));
      this.rows.add(new Toggle("Inventory search (double-click the search bar to highlight matches)", () -> c.inventorySearch, v -> c.inventorySearch = v));
      this.rows.add(new Header("Favorites"));
      this.rows.add(new Toggle("Enable favorites", () -> c.enableFavorites, v -> c.enableFavorites = v));
      this.rows.add(new Slider("Favorites item size", 8, 48, 2, () -> c.favoritesItemSize, v -> c.favoritesItemSize = (int) Math.round(v), v -> Math.round(v) + "px"));
      this.rows.add(new Action("Clear favorites (" + c.favorites.size() + ")", () -> {
         c.favorites.clear();
         c.save();
         this.rebuild();
      }));
      this.rows.add(new Header("Calculator"));
      this.rows.add(new Toggle("Calculator in search bar", () -> c.calculator, v -> c.calculator = v));
      this.rows.add(new Toggle("Require equals sign", () -> c.requiresEquals, v -> c.requiresEquals = v));
      this.rows.add(new Toggle("Replace calculation on Enter", () -> c.replaceWithEnter, v -> c.replaceWithEnter = v));
      this.rows.add(new TextInput("Custom constants", "name=value, name=value", 400, () -> constants(c), v -> setConstants(c, v)));
      this.rows.add(new Header("Keys"));
      this.rows.add(new KeyCapture("View recipe", () -> c.keyRecipe, v -> c.keyRecipe = v));
      this.rows.add(new KeyCapture("View usage", () -> c.keyUsage, v -> c.keyUsage = v));
      this.rows.add(new KeyCapture("Favorite item", () -> c.keyFavorite, v -> c.keyFavorite = v));
      this.rows.add(new KeyCapture("Open on Bazaar / Auction House", () -> c.keyMarket, v -> c.keyMarket = v));
      this.rows.add(new KeyCapture("Back to previous recipe", () -> c.keyBack, v -> c.keyBack = v));
      this.rows.add(new KeyCapture("Hide overlay (with Ctrl)", () -> c.keyToggle, v -> c.keyToggle = v));
   }

   private static String constants(ItemListConfig c) {
      StringBuilder b = new StringBuilder();
      c.constants.forEach((k, v) -> b.append(b.isEmpty() ? "" : ", ").append(k).append('=').append(ItemListCalc.format(v).replace(",", "")));
      return b.toString();
   }

   private static void setConstants(ItemListConfig c, String s) {
      c.constants.clear();
      for (String part : s.split(",")) {
         String[] kv = part.split("=");
         if (kv.length == 2 && kv[0].trim().matches("[A-Za-z_]+")) {
            Double v = ItemListCalc.eval("=" + kv[1].trim() + "+0");
            if (v != null) c.constants.put(kv[0].trim().toLowerCase(java.util.Locale.ROOT), v);
         }
      }
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      ItemListConfig c = ItemListConfig.get();
      java.util.List<String> favs = c.favorites;
      JsonConfig.assign(c, new ItemListConfig());
      c.favorites = favs;
      this.rebuild();
      return true;
   }

   @Override
   protected void save() {
      ItemListConfig.get().save();
   }
}
