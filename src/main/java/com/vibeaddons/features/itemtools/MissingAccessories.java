package com.vibeaddons.features.itemtools;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Missing Accessories (/missingmp): accessories you don't have yet or can upgrade, and ones worth recombobulating,
 * cheapest coins per Accessory Power first. Reads your bag when you open it; the accessory list and upgrade chains
 * come from the NEU item repository.
 */
public final class MissingAccessories extends Feature {
   public static final MissingAccessories INSTANCE = new MissingAccessories();
   static final String ID = "missingaccessories";
   private static volatile Catalog catalog;
   private static volatile boolean loading;

   /** power: every accessory's Accessory Power; family: id → name of the group where only the best one counts. */
   record Catalog(Map<String, Integer> power, Map<String, String> family, Set<String> ignored) {
   }

   private MissingAccessories() {
      super(ID, "Missing Accessories", "/missingmp lists accessories you don't own, upgrades and recombs, cheapest Magical Power first. Open every Accessory Bag page once", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("button", "Button in the Accessory Bag", true)
         .toggle("recomb", "List recombobulating what you own", true)
         .toggle("nobuy", "List accessories with no known price (last)", true));
   }

   @Override
   public void init() {
      ItemStore.use(this::isEnabled);
      ItemTools.command("missingmp", this, Deals::new);
      menuButton(this, "Accessory Bag", "Missing Accessories", Deals::new);
   }

   /** Adds a button above menus whose title starts with the given text. */
   static void menuButton(Feature f, String title, String label, java.util.function.Supplier<Screen> screen) {
      ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
         if (s instanceof AbstractContainerScreen<?> cs && f.isEnabled() && Opts.b(f.id, "button", true) && ItemStore.title(s).startsWith(title)) {
            int bw = mc.font.width(label) + 14;
            int right = ContainerHooks.left(cs) + cs.imageWidth;
            // No room above the menu on small windows: put it beside the menu instead of over its title.
            boolean above = ContainerHooks.top(cs) >= 18;
            int x = above ? right - bw : Math.min(right + 4, w - bw - 2);
            Screens.getWidgets(s).add(Button.builder(Component.literal(label), b -> ItemTools.open(screen))
               .bounds(x, above ? Math.max(2, ContainerHooks.top(cs) - 20) : ContainerHooks.top(cs) + 2, bw, 16).build());
         }
      });
   }

   private static Catalog catalog() {
      if (catalog == null && !loading && ItemRepo.ready()) {
         loading = true;
         ItemStore.async(() -> {
            try {
               String json = ItemRepo.constant("misc.json");
               if (json != null) {
                  catalog = load(new Gson().fromJson(json, JsonObject.class));
               }
            } catch (Exception e) {
               org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("Accessory data failed to load", e);
            } finally {
               loading = false;
            }
         });
      }
      return catalog;
   }

   private static Catalog load(JsonObject misc) {
      Map<String, List<String>> upgrades = new HashMap<>();
      for (Map.Entry<String, JsonElement> e : misc.getAsJsonObject("talisman_upgrades").entrySet()) {
         List<String> to = new ArrayList<>();
         e.getValue().getAsJsonArray().forEach(x -> to.add(x.getAsString()));
         upgrades.put(e.getKey(), to);
      }
      Set<String> ignored = new HashSet<>();
      misc.getAsJsonArray("ignored_talisman").forEach(x -> ignored.add(x.getAsString()));
      Map<String, Integer> power = new HashMap<>();
      for (ItemRepo.Entry e : ItemRepo.all()) {
         if (e.kind == ItemRepo.Kind.ITEM) {
            int p = ItemStore.power(e.lore);
            if (p > 0) {
               power.put(e.id, p);
            }
         }
      }
      return new Catalog(power, AccessoryMath.families(power.keySet(), upgrades), ignored);
   }

   /** Something to get: gain = extra Accessory Power, cost 0 = no known price. */
   record Deal(String id, String name, int gain, double cost, boolean craft, String kind, String note) {
      double perPower() {
         return this.cost / Math.max(1, this.gain);
      }

      /** Best got by crafting, or not sold at all. */
      boolean recipe() {
         return this.cost <= 0 || this.craft;
      }
   }

   private static final class Deals extends RowScreen {
      private int power;
      private int pages;

      Deals() {
         super("Missing Accessories");
      }

      @Override
      protected List<String> header() {
         return List.of(this.pages == 0 ? "§cOpen your Accessory Bag once (every page) so the mod knows what you have"
            : "§7Accessory Power from your bag: §6" + this.power + " §8(" + this.pages + (this.pages == 1 ? " page" : " pages") + " read)");
      }

      @Override
      protected String emptyText() {
         return catalog() == null ? "Loading item data..." : "You have every accessory!";
      }

      @Override
      protected String buttonLabel() {
         return Opts.b(ID, "recomb", true) ? "Recombs: shown" : "Recombs: hidden";
      }

      @Override
      protected void buttonPressed() {
         ItemOpts.flip(ID, "recomb", true);
      }

      @Override
      protected List<Row> build() {
         Catalog cat = catalog();
         if (cat == null) {
            return List.of();
         }
         // Best owned accessory of each family.
         Map<String, ItemStore.Item> best = new HashMap<>();
         Set<String> owned = new HashSet<>();
         this.pages = 0;
         for (Map.Entry<String, ItemStore.Place> e : ItemStore.profile().places.entrySet()) {
            if (e.getKey().startsWith("accessory_bag:")) {
               this.pages++;
               e.getValue().items.forEach(i -> own(cat, i, best, owned));
            }
         }
         ItemStore.inventory().items.forEach(i -> own(cat, i, best, owned));
         this.power = best.values().stream().mapToInt(i -> i.power).sum();
         Map<String, String> where = ItemStore.whereAll();
         BuyCost costs = new BuyCost(owned);
         // One row per family: the option with the cheapest power.
         Map<String, Deal> deals = new HashMap<>();
         for (Map.Entry<String, Integer> e : cat.power.entrySet()) {
            String id = e.getKey();
            if (cat.ignored.contains(id) || owned.contains(id)) {
               continue;
            }
            String fam = cat.family.getOrDefault(id, id);
            ItemStore.Item have = best.get(fam);
            // Upgrading keeps the recombobulator.
            int gain = (have != null && have.recomb ? AccessoryMath.recombed(e.getValue()) : e.getValue()) - (have == null ? 0 : have.power);
            if (gain <= 0) {
               continue;
            }
            BuyCost.Cost c = costs.of(id);
            ItemRepo.Entry entry = ItemRepo.get(id);
            String place = where.get(id);
            Deal d = new Deal(id, entry == null ? id : entry.name, gain, place != null ? 0 : c.coins(), c.craft(), have == null ? "New" : "Upgrade", place == null ? null : "§aYou have it in: " + place);
            deals.merge(fam, d, (a, b) -> better(b, a) ? b : a);
         }
         List<Deal> list = new ArrayList<>(deals.values());
         double recomb = ItemValue.unitPrice("RECOMBOBULATOR_3000", true);
         if (Opts.b(ID, "recomb", true) && recomb > 0) {
            for (ItemStore.Item i : best.values()) {
               int gain = AccessoryMath.recombed(i.power) - i.power;
               if (!i.recomb && gain > 0) {
                  list.add(new Deal(i.id, i.name, gain, recomb, false, "Recombobulate", null));
               }
            }
         }
         if (!Opts.b(ID, "nobuy", true)) {
            list.removeIf(d -> d.cost <= 0 && d.note == null);
         }
         list.sort(Comparator.comparingInt((Deal d) -> rank(d)).thenComparingDouble(Deal::perPower).thenComparingInt(d -> -d.gain).thenComparing(Deal::id));
         List<Row> rows = new ArrayList<>();
         for (Deal d : list) {
            String sub = d.note != null ? d.note : d.cost <= 0 ? d.kind + " §8• not sold"
               : d.kind + (d.craft ? " §8• §7craft" : "") + " §8• §7" + ItemValue.shortNum(d.perPower()) + " per power";
            String right = "§a+" + d.gain + (d.cost > 0 ? " §6" + ItemValue.shortNum(d.cost) : "");
            rows.add(Row.of(icon(d.id), d.name, sub, right, tip(d), d.note != null || ItemOpts.action(d.id, d.recipe()) == null ? null : () -> this.shop(d)));
         }
         return rows;
      }

      /** Already owned somewhere first, then anything with a price, then the rest. */
      private static int rank(Deal d) {
         return d.note != null ? 0 : d.cost > 0 ? 1 : 2;
      }

      private static boolean better(Deal a, Deal b) {
         int r = Integer.compare(rank(a), rank(b));
         if (r != 0) {
            return r < 0;
         }
         return a.cost > 0 && b.cost > 0 ? a.perPower() < b.perPower() : a.gain < b.gain;
      }

      private static void own(Catalog cat, ItemStore.Item i, Map<String, ItemStore.Item> best, Set<String> owned) {
         if (i.power <= 0) {
            return;
         }
         owned.add(i.id);
         String fam = i.id.equals("ABICASE") ? "ABICASE" : cat.family.getOrDefault(i.id, i.id);
         best.merge(fam, i, (a, b) -> b.power > a.power ? b : a);
      }

      private static List<String> tip(Deal d) {
         List<String> out = new ArrayList<>();
         ItemRepo.Entry e = ItemRepo.get(d.id);
         out.add(d.name);
         if (e != null) {
            out.addAll(e.lore);
            if (!e.requires.isEmpty()) {
               out.add("§c" + e.requires);
            }
         }
         String action = d.note == null ? ItemOpts.action(d.id, d.recipe()) : null;
         if (action != null) {
            out.add("");
            out.add(action);
         }
         return out;
      }

      private void shop(Deal d) {
         if (d.kind.equals("Recombobulate")) {
            ItemTools.run("bz Recombobulator 3000");
         } else {
            ItemOpts.buy(this, d.id, d.name, d.recipe());
         }
      }
   }
}
