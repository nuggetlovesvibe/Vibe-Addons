package com.vibeaddons.features.itemtools;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemvalue.ItemValue;
import com.vibeaddons.features.profileviewer.OwnLevels;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
 * cheapest coins per Accessory Power first. Each upgrade line is one row showing its max tier; clicking it drops down
 * the lower tiers. Reads your bag when you open it; the accessory list and upgrade chains
 * come from the NEU item repository.
 */
public final class MissingAccessories extends Feature {
   public static final MissingAccessories INSTANCE = new MissingAccessories();
   static final String ID = "missingaccessories";
   private static volatile Catalog catalog;
   private static volatile boolean loading;

   /**
    * power: every accessory's Accessory Power; family: id → name of the group where only the best one counts;
    * lines: family → its accessories, max tier first; left: id → how many tiers are above it; ignored: give no power (Rift).
    */
   record Catalog(Map<String, Integer> power, Map<String, String> family, Map<String, List<String>> lines, Map<String, Integer> left, Set<String> ignored) {
   }

   private MissingAccessories() {
      super(ID, "Missing Accessories", "/missingmp lists the max tier of accessories you're missing and recombs, cheapest Magical Power first. Click one for its lower tiers. Open every Accessory Bag page once", Category.MISC, false);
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
            if (p > 0 && !ignored.contains(e.id)) {
               power.put(e.id, p);
            }
         }
      }
      // The repo's upgrade list misses some lines (Fish Affinity, Wolf Artifact), but their recipes use the tier below.
      for (String id : power.keySet()) {
         for (ItemRepo.Recipe r : ItemRepo.get(id).recipes) {
            if (r.type != ItemRepo.RecipeType.CRAFTING && r.type != ItemRepo.RecipeType.FORGE || r.output == null || !r.output.id().equals(id)) {
               continue;
            }
            Set<String> from = new HashSet<>();
            r.inputs.forEach(s -> {
               if (s != null && !s.id().equals(id) && power.containsKey(s.id())) {
                  from.add(s.id());
               }
            });
            if (from.size() == 1) {
               upgrades.computeIfAbsent(from.iterator().next(), k -> new ArrayList<>()).add(id);
            }
         }
      }
      Map<String, String> family = AccessoryMath.families(power.keySet(), upgrades);
      Map<String, List<String>> lines = new HashMap<>();
      Map<String, Integer> left = new HashMap<>();
      for (String id : power.keySet()) {
         lines.computeIfAbsent(family.get(id), k -> new ArrayList<>()).add(id);
         left.put(id, AccessoryMath.above(id, upgrades, power.keySet()).size());
      }
      lines.values().forEach(l -> l.sort(Comparator.comparingInt((String id) -> -power.get(id)).thenComparing(left::get).thenComparing(id -> id)));
      return new Catalog(power, family, lines, left, ignored);
   }

   private static final AccessoryCost.Prices PRICES = new AccessoryCost.Prices() {
      @Override
      public double bazaar(String id) {
         return ItemValue.bazaarPrice(id);
      }

      @Override
      public double listed(String id) {
         return ItemValue.listedBin(id);
      }

      @Override
      public double usual(String id) {
         return ItemValue.usualBin(id);
      }

      @Override
      public boolean soulbound(String id) {
         ItemRepo.Entry e = ItemRepo.get(id);
         return e != null && e.lore.stream().anyMatch(l -> l.contains("Soulbound *"));
      }
   };

   private static List<AccessoryCost.Craft> crafts(String id) {
      ItemRepo.Entry e = ItemRepo.get(id);
      List<AccessoryCost.Craft> out = new ArrayList<>();
      if (e != null) {
         for (ItemRepo.Recipe r : e.recipes) {
            if ((r.type == ItemRepo.RecipeType.CRAFTING || r.type == ItemRepo.RecipeType.FORGE) && r.output != null && r.output.id().equals(id)) {
               Map<String, Double> parts = new HashMap<>();
               r.inputs.forEach(s -> {
                  if (s != null) {
                     parts.merge(s.id(), s.amount(), Double::sum);
                  }
               });
               out.add(new AccessoryCost.Craft(parts, r.output.amount()));
            }
         }
      }
      return out;
   }

   /** Something to get: gain = extra Accessory Power, cost 0 = no known price, about = the lowest BIN is still being looked up, unmet = you can't use it yet. */
   record Deal(String id, String name, int gain, double cost, boolean craft, boolean about, boolean unlisted, String kind, String note,
      AccessoryNeed need, boolean unmet) {
      double perPower() {
         return this.cost / Math.max(1, this.gain);
      }

      boolean available() {
         return this.cost > 0 || this.note != null;
      }

      /** Best got by crafting, or not sold at all. */
      boolean recipe() {
         return this.cost <= 0 || this.craft;
      }
   }

   /** One row of the list: the max tier and the tiers it drops down. */
   private record Line(Deal top, List<Deal> lower, String family) {
   }

   private static final class Deals extends RowScreen {
      private int power;
      private int pages;
      /** Accessories in the bag that give nothing yet, because you don't meet their requirement. */
      private int locked;
      /** Bag pages the mod hasn't read yet (unopened since the bag grew, or empty). */
      private final List<Integer> unread = new ArrayList<>();
      /** Bag pages to open again, because accessories moved between pages. */
      private final List<Integer> stale = new ArrayList<>();
      /** Families whose lower tiers are dropped down. */
      private final Set<String> open = new HashSet<>();

      Deals() {
         super("Missing Accessories");
      }

      @Override
      protected List<String> header() {
         List<String> out = new ArrayList<>();
         out.add(this.pages == 0 ? "§cOpen your Accessory Bag once (every page) so the mod knows what you have"
            : "§7Accessory Power from your bag: §6" + this.power + " §8(" + this.pages + (this.pages == 1 ? " page" : " pages") + " read)");
         if (this.locked > 0) {
            out.add("§e" + this.locked + (this.locked == 1 ? " accessory gives" : " accessories give") + " no power: requirement not met");
         }
         if (!this.unread.isEmpty()) {
            out.add("§eNot opened yet: " + pageList(this.unread));
         }
         if (!this.stale.isEmpty()) {
            out.add("§eYour bag changed, open again: " + pageList(this.stale));
         }
         return out;
      }

      private static String pageList(List<Integer> pages) {
         return (pages.size() == 1 ? "page " : "pages ") + pages.stream().sorted().map(String::valueOf).collect(java.util.stream.Collectors.joining(", "));
      }

      @Override
      protected String secondButtonLabel() {
         return "Open my bag";
      }

      @Override
      protected void secondButtonPressed() {
         ItemTools.run("accessories");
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
         int total = 0;
         Set<Integer> read = new HashSet<>();
         this.stale.clear();
         for (Map.Entry<String, ItemStore.Place> e : ItemStore.profile().places.entrySet()) {
            if (e.getKey().startsWith(ItemStore.BAG)) {
               this.pages++;
               total = Math.max(total, e.getValue().pages);
               int n = Integer.parseInt(e.getKey().substring(ItemStore.BAG.length()));
               read.add(n);
               if (e.getValue().stale) {
                  this.stale.add(n);
               }
               e.getValue().items.forEach(i -> own(cat, i, best, owned));
            }
         }
         ItemStore.profile().moved.forEach(i -> own(cat, i, best, owned));
         this.unread.clear();
         for (int n = 1; n <= total; n++) {
            if (!read.contains(n)) {
               this.unread.add(n);
            }
         }
         // Only the bag gives power; accessories in your inventory count as owned, but not here.
         this.power = best.values().stream().mapToInt(i -> i.locked ? 0 : i.power).sum();
         this.locked = (int) best.values().stream().filter(i -> i.locked).count();
         ItemStore.inventory().items.forEach(i -> own(cat, i, best, owned));
         Map<String, String> where = ItemStore.whereAll();
         AccessoryNeed.Levels levels = levels();
         AccessoryCost costs = new AccessoryCost(PRICES, MissingAccessories::crafts, owned);
         List<Line> list = new ArrayList<>();
         for (Map.Entry<String, List<String>> e : cat.lines.entrySet()) {
            ItemStore.Item have = best.get(e.getKey());
            List<Deal> tiers = new ArrayList<>();
            for (String id : e.getValue()) {
               ItemRepo.Entry entry = ItemRepo.get(id);
               int p = cat.power.get(id);
               // Upgrading keeps the recombobulator.
               int gain = (have != null && have.recomb ? AccessoryMath.recombed(p) : p) - (have == null ? 0 : have.power);
               AccessoryCost.Cost c = costs.of(id);
               String place = where.get(id);
               AccessoryNeed need = need(id);
               tiers.add(new Deal(id, entry == null ? id : entry.name, gain, place != null ? 0 : c.coins(), c.craft(), c.about(), c.unlisted(), have == null ? "New" : "Upgrade",
                  owned.contains(id) ? "§aOwned" : place != null ? "§aYou have it in: " + place : null, need, levels.unmet(need)));
            }
            // The max tier you can use, or just the max tier when that one is no use to you.
            Deal top = max(cat, tiers.stream().filter(d -> !d.unmet).toList());
            if (top == null || top.gain <= 0 || owned.contains(top.id)) {
               top = max(cat, tiers);
            }
            if (top.gain <= 0 || owned.contains(top.id)) {
               continue;
            }
            tiers.remove(top);
            list.add(new Line(top, tiers, e.getKey()));
         }
         double recomb = ItemValue.unitPrice("RECOMBOBULATOR_3000", true);
         if (Opts.b(ID, "recomb", true) && recomb > 0) {
            for (ItemStore.Item i : best.values()) {
               int gain = AccessoryMath.recombed(i.power) - i.power;
               if (!i.recomb && gain > 0 && !AccessoryMath.noRecomb(i.id)) {
                  list.add(new Line(new Deal(i.id, i.name, gain, recomb, false, false, false, "Recombobulate", null, null, i.locked), List.of(), null));
               }
            }
         }
         if (!Opts.b(ID, "nobuy", true)) {
            list.removeIf(l -> !l.top.available() && l.lower.stream().noneMatch(d -> d.gain > 0 && d.available()));
         }
         list.sort(Comparator.comparing(Line::top, Comparator.comparingInt((Deal d) -> rank(d)).thenComparingDouble(Deal::perPower).thenComparingInt(d -> -d.gain).thenComparing(Deal::id)));
         // Live prices: what's dropped down first, then the list from the top, then parts of crafts.
         Set<String> want = new LinkedHashSet<>();
         list.forEach(l -> {
            if (this.open.contains(l.family)) {
               l.lower.forEach(d -> want.add(d.id));
            }
         });
         list.forEach(l -> want.add(l.top.id));
         want.addAll(costs.parts);
         want.removeIf(id -> PRICES.soulbound(id) || PRICES.bazaar(id) > 0);
         ItemValue.wantListed(want);
         List<Row> rows = new ArrayList<>();
         for (Line l : list) {
            StringBuilder names = new StringBuilder(l.top.name + " " + l.top.kind);
            l.lower.forEach(d -> names.append(' ').append(d.name));
            String search = Skyblock.strip(names.toString()).toLowerCase(Locale.ROOT);
            boolean shown = this.open.contains(l.family);
            Runnable shop = shopping(l.top) == null ? null : () -> this.shop(l.top);
            if (l.lower.isEmpty()) {
               rows.add(new Row(icon(l.top.id), l.top.name, sub(l.top), right(l.top), tip(l.top, null), shop, null, false, search));
               continue;
            }
            Runnable toggle = () -> {
               if (!this.open.remove(l.family)) {
                  this.open.add(l.family);
               }
               this.rebuildRows();
            };
            rows.add(new Row(icon(l.top.id), l.top.name, sub(l.top), right(l.top) + (shown ? " §e[-]" : " §e[+]"),
               tip(l.top, shown ? "§eClick to hide the other tiers" : "§eClick to show the other tiers"), toggle, shop, false, search));
            if (shown) {
               for (Deal d : l.lower) {
                  boolean useful = d.note != null || d.gain > 0;
                  rows.add(new Row(icon(d.id), d.name, useful ? sub(d) : "§8You have a better one", useful ? right(d) : "", tip(d, null),
                     shopping(d) == null ? null : () -> this.shop(d), null, true, search));
               }
            }
         }
         return rows;
      }

      /** The highest tier. Groups of equals (Abicases) have several: the cheapest one. */
      private static Deal max(Catalog cat, List<Deal> tiers) {
         Deal top = null;
         for (Deal d : tiers) {
            if (top == null || cat.power.get(d.id).equals(cat.power.get(top.id)) && cat.left.get(d.id).equals(cat.left.get(top.id)) && better(d, top)) {
               top = d;
            }
         }
         return top;
      }

      private static AccessoryNeed need(String id) {
         ItemRepo.Entry e = ItemRepo.get(id);
         return e == null ? null : AccessoryNeed.of(e.lore);
      }

      /** Your levels: from Hypixel with an API key, and from which accessories in your bag work. */
      private static AccessoryNeed.Levels levels() {
         AccessoryNeed.Levels out = new AccessoryNeed.Levels(OwnLevels.get(ItemStore.profileName()));
         ItemStore.profile().places.forEach((k, p) -> {
            if (k.startsWith(ItemStore.BAG)) {
               p.items.stream().filter(i -> i.power > 0).forEach(i -> out.seen(need(i.id), i.locked));
            }
         });
         return out;
      }

      private static String sub(Deal d) {
         String s = price(d);
         return d.need != null && (d.note == null || d.unmet) ? s + " §8• " + (d.unmet ? "§c" : "§7") + "needs " + d.need.text() : d.unmet ? s + " §8• §crequirement not met" : s;
      }

      private static String price(Deal d) {
         return d.note != null ? d.note : d.cost <= 0 ? d.kind + (d.unlisted ? " §8• §7no BIN right now" : " §8• not sold")
            : d.kind + (d.craft ? " §8• §7craft" : "") + " §8• §7" + ItemValue.shortNum(d.perPower()) + " per power";
      }

      private static String right(Deal d) {
         return (d.gain > 0 ? "§a+" + d.gain : "") + (d.cost > 0 ? " §6" + (d.about ? "~" : "") + ItemValue.shortNum(d.cost) : "");
      }

      /** The tooltip line for buying or crafting it, or null when there's nothing to open. */
      private static String shopping(Deal d) {
         return d.note != null ? null : ItemOpts.action(d.id, d.recipe());
      }

      /** Already owned somewhere first, then anything with a price, then the rest, then what you can't use yet. */
      private static int rank(Deal d) {
         return d.unmet ? 3 : d.note != null ? 0 : d.cost > 0 ? 1 : 2;
      }

      private static boolean better(Deal a, Deal b) {
         int r = Integer.compare(rank(a), rank(b));
         if (r != 0) {
            return r < 0;
         }
         return a.cost > 0 && b.cost > 0 ? a.perPower() < b.perPower() : a.gain < b.gain;
      }

      private static void own(Catalog cat, ItemStore.Item i, Map<String, ItemStore.Item> best, Set<String> owned) {
         if (i.power <= 0 || cat.ignored.contains(i.id)) {
            return;
         }
         owned.add(i.id);
         String fam = i.id.equals("ABICASE") ? "ABICASE" : cat.family.getOrDefault(i.id, i.id);
         best.merge(fam, i, (a, b) -> b.power > a.power ? b : a);
      }

      /** @param toggle what a left click does when it isn't buying, or null */
      private static List<String> tip(Deal d, String toggle) {
         List<String> out = new ArrayList<>();
         ItemRepo.Entry e = ItemRepo.get(d.id);
         out.add(d.name);
         if (e != null) {
            out.addAll(e.lore);
            if (!e.requires.isEmpty()) {
               out.add("§c" + e.requires);
            }
         }
         String action = shopping(d);
         if (toggle != null || action != null) {
            out.add("");
         }
         if (toggle != null) {
            out.add(toggle);
         }
         if (action != null) {
            out.add(toggle == null ? action : action.replace("Click", "Right-click"));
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
