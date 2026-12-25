package com.vibeaddons.features.itemtools;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/**
 * Missing Museum (/missingmuseum): museum items you haven't donated, cheapest coins per SkyBlock XP first. Donated
 * items are read from the museum pages you open; the item list and XP come from the NEU item repository.
 */
public final class MissingMuseum extends Feature {
   public static final MissingMuseum INSTANCE = new MissingMuseum();
   static final String ID = "missingmuseum";
   private static volatile Catalog catalog;
   private static volatile boolean loading;
   private int ticks;

   /**
    * xp: museum entry → SkyBlock XP; pieces: entry → item ids (armor sets have several); category: entry → museum wing;
    * child: entry → the lower tier it also counts for; byItem: item id → entry; byName: squashed entry name → entry.
    */
   record Catalog(Map<String, Integer> xp, Map<String, List<String>> pieces, Map<String, String> category, Map<String, String> child,
                  Map<String, String> byItem, Map<String, String> byName) {
   }

   private MissingMuseum() {
      super(ID, "Missing Museum", "/missingmuseum lists museum items you haven't donated, cheapest SkyBlock XP first. Open each museum page once so it knows what's donated", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌂";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("button", "Button in the Museum menu", true));
   }

   @Override
   public void init() {
      ItemStore.use(this::isEnabled);
      ItemTools.command("missingmuseum", this, Missing::new);
      MissingAccessories.menuButton(this, "Your Museum", "Missing Museum", Missing::new);
      MissingAccessories.menuButton(this, "Museum", "Missing Museum", Missing::new);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.ticks % 10 != 0 || !(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || !this.isEnabled() || !Skyblock.inSkyblock()) {
            return;
         }
         try {
            // "Museum ➜ Combat" and so on. Other players' museums say "<name>'s Museum".
            if (ItemStore.title(s).startsWith("Museum")) {
               this.read(s);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private void read(AbstractContainerScreen<?> s) {
      Catalog c = catalog();
      if (c == null) {
         return;
      }
      Set<String> donated = ItemStore.profile().museum;
      boolean changed = false;
      for (ItemStack st : ItemStore.menuItems(s)) {
         if (st.isEmpty()) {
            continue;
         }
         // Not donated is a gray dye; donated shows the item itself (sets: a piece, or a lime dye with the set's name).
         String path = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
         String entry = path.equals("gray_dye") ? null : c.byItem.get(ItemData.id(st));
         String named = c.byName.get(squash(st.getHoverName().getString()));
         if (path.equals("gray_dye")) {
            // Taken back out of the museum since we last looked.
            changed |= named != null && donated.remove(named);
         } else if (entry != null || path.equals("lime_dye") && named != null) {
            changed |= donated.add(entry != null ? entry : named);
         }
      }
      if (changed) {
         ItemStore.changed();
      }
   }

   static String squash(String name) {
      return Skyblock.strip(name).toLowerCase(Locale.ROOT).replaceAll("\\b(armor|set|outfit)\\b", "").replaceAll("[^a-z0-9]", "");
   }

   private static Catalog catalog() {
      ItemRepo.load(false);
      if (catalog == null && !loading && ItemRepo.ready()) {
         loading = true;
         ItemStore.async(() -> {
            try {
               String json = ItemRepo.constant("museum.json");
               if (json != null) {
                  catalog = load(new Gson().fromJson(json, JsonObject.class));
               }
            } catch (Exception e) {
               org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("Museum data failed to load", e);
            } finally {
               loading = false;
            }
         });
      }
      return catalog;
   }

   static Catalog load(JsonObject o) {
      Map<String, Integer> xp = new LinkedHashMap<>();
      Map<String, List<String>> pieces = new HashMap<>();
      Map<String, String> category = new HashMap<>();
      Map<String, String> child = new HashMap<>();
      Map<String, String> byItem = new HashMap<>();
      Map<String, String> byName = new HashMap<>();
      JsonObject xpOf = o.getAsJsonObject("itemToXp");
      JsonObject sets = o.getAsJsonObject("sets_to_items");
      for (Map.Entry<String, JsonElement> cat : o.getAsJsonObject("items").entrySet()) {
         for (JsonElement el : cat.getValue().getAsJsonArray()) {
            String id = el.getAsString();
            if (!xpOf.has(id)) {
               continue; // special wing: no SkyBlock XP
            }
            xp.put(id, xpOf.get(id).getAsInt());
            category.put(id, Character.toUpperCase(cat.getKey().charAt(0)) + cat.getKey().substring(1));
            List<String> items = new ArrayList<>();
            if (sets.has(id)) {
               sets.getAsJsonArray(id).forEach(x -> items.add(x.getAsString()));
            } else {
               items.add(id);
            }
            pieces.put(id, items);
            items.forEach(i -> byItem.put(i, id));
            byName.put(squash(id.replace('_', ' ')), id);
         }
      }
      o.getAsJsonObject("children").entrySet().forEach(e -> child.put(e.getKey(), e.getValue().getAsString()));
      o.getAsJsonObject("mapped_ids").entrySet().forEach(e -> {
         String to = byItem.get(e.getValue().getAsString());
         if (to != null) {
            byItem.putIfAbsent(e.getKey(), to);
         }
      });
      // Sets whose menu name isn't their id ("Necron's Armor" is POWER_WITHER).
      o.getAsJsonObject("set_exceptions").entrySet().forEach(e -> {
         if (xp.containsKey(e.getValue().getAsString())) {
            byName.put(squash(e.getKey().replace('_', ' ')), e.getValue().getAsString());
         }
      });
      return new Catalog(xp, pieces, category, child, byItem, byName);
   }

   /** Donated entries plus every lower tier they count for. */
   static Set<String> covered(Set<String> donated, Map<String, String> child) {
      Set<String> out = new HashSet<>();
      for (String d : donated) {
         String x = d;
         while (x != null && out.add(x)) {
            x = child.get(x);
         }
      }
      return out;
   }

   private static String nice(String id) {
      StringBuilder b = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
         if (!w.isEmpty()) {
            b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }
      return b.toString();
   }

   private static final class Missing extends RowScreen {
      private int donated;
      private int total;

      Missing() {
         super("Missing Museum");
      }

      @Override
      protected List<String> header() {
         return List.of(this.donated == 0 ? "§cOpen each museum page once so the mod knows what you donated"
            : "§7Donated §a" + this.donated + "§7/" + this.total + " §8(from the pages you've opened)");
      }

      @Override
      protected String emptyText() {
         return catalog() == null ? "Loading item data..." : "Everything is donated!";
      }

      private record Entry(String id, String name, int xp, double cost, boolean partial, String have) {
         double perXp() {
            return this.cost / Math.max(1, this.xp);
         }

         int rank() {
            return this.have != null ? 0 : this.cost > 0 && !this.partial ? 1 : 2;
         }
      }

      @Override
      protected List<Row> build() {
         Catalog c = catalog();
         if (c == null) {
            return List.of();
         }
         Set<String> done = covered(ItemStore.profile().museum, c.child);
         done.retainAll(c.xp.keySet());
         this.donated = done.size();
         this.total = c.xp.size();
         Map<String, String> where = ItemStore.whereAll();
         BuyCost costs = new BuyCost(Set.of());
         List<Entry> list = new ArrayList<>();
         for (Map.Entry<String, Integer> e : c.xp.entrySet()) {
            String id = e.getKey();
            if (done.contains(id)) {
               continue;
            }
            List<String> pieces = c.pieces.get(id);
            double cost = 0;
            boolean partial = false;
            Set<String> places = new java.util.LinkedHashSet<>();
            int have = 0;
            for (String p : pieces) {
               if (where.containsKey(p)) {
                  have++;
                  places.add(where.get(p));
                  continue;
               }
               double pc = costs.of(p).coins();
               partial |= pc <= 0;
               cost += pc;
            }
            ItemRepo.Entry entry = pieces.size() == 1 ? ItemRepo.get(id) : null;
            String name = entry != null ? entry.name : "§f" + nice(id) + (pieces.size() > 1 ? " Set" : "");
            list.add(new Entry(id, name, e.getValue(), cost, partial, have == pieces.size() ? String.join(", ", places) : null));
         }
         list.sort(Comparator.comparingInt(Entry::rank).thenComparingDouble(Entry::perXp).thenComparing(Entry::id));
         List<Row> rows = new ArrayList<>();
         for (Entry e : list) {
            List<String> pieces = c.pieces.get(e.id);
            String cat = c.category.get(e.id);
            String sub = e.have != null ? "§aYou have it in: " + e.have : cat + " §8• §7"
               + (e.rank() == 1 ? ItemValue.shortNum(e.perXp()) + " per XP" : e.cost > 0 ? "some pieces aren't sold" : "not sold");
            String right = "§b+" + e.xp + " XP" + (e.cost > 0 ? " §6" + ItemValue.shortNum(e.cost) : "");
            List<String> tip = new ArrayList<>();
            tip.add(e.name);
            tip.add("§7Museum: §f" + cat);
            if (pieces.size() > 1) {
               for (String p : pieces) {
                  ItemRepo.Entry pe = ItemRepo.get(p);
                  double pc = costs.of(p).coins();
                  tip.add((pe == null ? "§f" + nice(p) : pe.name) + " §8- " + (where.containsKey(p) ? "§aowned" : pc > 0 ? "§6" + ItemValue.shortNum(pc) : "§cnot sold"));
               }
            }
            boolean recipe = pieces.size() == 1 && e.cost <= 0;
            String action = e.have == null ? ItemOpts.action(e.id, recipe) : null;
            if (action != null) {
               tip.add("");
               tip.add(action);
            }
            String plain = pieces.size() > 1 ? nice(e.id) : e.name;
            rows.add(Row.of(icon(pieces.get(0)), e.name, sub, right, tip,
               action == null ? null : () -> ItemOpts.buy(this, e.id, plain, recipe)));
         }
         return rows;
      }
   }
}
