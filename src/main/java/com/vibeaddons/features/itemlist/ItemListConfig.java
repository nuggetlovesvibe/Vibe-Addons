package com.vibeaddons.features.itemlist;

import com.vibeaddons.core.JsonConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

public final class ItemListConfig {
   private static ItemListConfig instance;

   public static final String[] SIDES = {"Right", "Left"};
   public static final String[] CLICK_ACTIONS = {"Open Recipe", "Open Usage", "Open Wiki", "Favorite", "Nothing", "Open Bazaar / Auction House"};
   public static final String[] HIDE_WHEN = {"Not Searching", "Never"};
   public static final String[] FILTERS = {"All", "Items", "Pets", "Mobs", "NPCs", "Enchantments"};

   // General
   public float maxWidth = 1.0F;
   public int listSide = 0;
   public boolean scrollToNavigate = true;
   public int leftClickAction = 0;
   public int middleClickAction = 4;
   public int rightClickAction = 1;
   public boolean showOutsideSkyblock = false;
   // Main item panel
   public int itemSize = 16;
   public boolean centeredSearchBar = false;
   public int hideListWhen = 1;
   public boolean prioritizePrefixMatches = true;
   public boolean fuzzySearch = false;
   public boolean clearSearchOnRestart = false;
   public int filter = 0;
   public String lastSearch = "";
   // Favorites
   public boolean enableFavorites = true;
   public int favoritesItemSize = 16;
   public List<String> favorites = new ArrayList<>();
   // Calculator
   public boolean calculator = true;
   public boolean requiresEquals = false;
   public boolean replaceWithEnter = true;
   public Map<String, Double> constants = new HashMap<>();
   // Inventory search
   public boolean inventorySearch = true;
   // Keys (GLFW key codes)
   public int keyRecipe = GLFW.GLFW_KEY_R;
   public int keyUsage = GLFW.GLFW_KEY_U;
   public int keyFavorite = GLFW.GLFW_KEY_F;
   /** Opens the item on the Bazaar, or the Auction House when the Bazaar doesn't sell it. */
   public int keyMarket = GLFW.GLFW_KEY_B;
   public int keyBack = GLFW.GLFW_KEY_BACKSPACE;
   public int keyToggle = GLFW.GLFW_KEY_O;
   public boolean hidden = false;

   public static ItemListConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("itemlist", ItemListConfig.class, ItemListConfig::new);
         if (instance.favorites == null) instance.favorites = new ArrayList<>();
         if (instance.constants == null) instance.constants = new HashMap<>();
         if (instance.lastSearch == null || instance.clearSearchOnRestart) instance.lastSearch = "";
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("itemlist", this);
   }
}
