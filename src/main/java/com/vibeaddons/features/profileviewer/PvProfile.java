package com.vibeaddons.features.profileviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * One SkyBlock profile of the viewed player: safe reads from Hypixel's data, its items and its networth. Item data is
 * unpacked on the loading thread; stacks and prices are made on the client thread, a few milliseconds per frame.
 */
final class PvProfile {
   /**
    * A place items are kept. category is its part of the networth, pageSize splits it in the "where" text (0 = one page) and tab is the
    * Items page it's on, or null if it isn't on one.
    */
   record Box(String category, String where, String path, int pageSize, String tab) {
      Box(String category, String where, String path, int pageSize) {
         this(category, where, path, pageSize, category);
      }
   }

   record Found(ItemStack stack, String where) {
   }


   final String id;
   final String cute;
   final String mode;
   final boolean selected;
   final int members;
   /** Coins in the bank, or -1 when the player hides it. */
   final double bank;
   private final String uuid;
   private final JsonObject member;
   private final List<Box> boxes = new ArrayList<>();
   private final Map<String, List<CompoundTag>> tags = new ConcurrentHashMap<>();
   private final Map<String, List<ItemStack>> stacks = new HashMap<>();
   private final Map<ItemStack, Double> values = new IdentityHashMap<>();
   private final Map<ItemStack, Integer> rarities = new IdentityHashMap<>();
   private int builtFor = -1;

   PvProfile(String id, String cute, String mode, boolean selected, int members, double bank, String uuid, JsonObject member) {
      this.id = id;
      this.cute = cute;
      this.mode = mode;
      this.selected = selected;
      this.members = members;
      this.bank = bank;
      this.uuid = uuid;
      this.member = member;
      this.boxes.add(new Box("Armor", "Wearing", "inventory.inv_armor.data", 0, "Inventory"));
      this.boxes.add(new Box("Equipment", "Equipment", "inventory.equipment_contents.data", 0, "Inventory"));
      this.boxes.add(new Box("Inventory", "Inventory", "inventory.inv_contents.data", 0));
      this.boxes.add(new Box("Ender Chest", "Ender Chest", "inventory.ender_chest_contents.data", 45));
      this.obj("inventory.backpack_contents").keySet().stream().sorted(java.util.Comparator.comparingInt(PvProfile::number))
         .forEach(k -> this.boxes.add(new Box("Backpacks", "Backpack " + (number(k) + 1), "inventory.backpack_contents." + k + ".data", 0)));
      // The backpack items themselves, which can be worth millions.
      this.obj("inventory.backpack_icons").keySet().forEach(k -> this.boxes.add(new Box("Backpacks", "Backpack " + (number(k) + 1), "inventory.backpack_icons." + k + ".data", 0, null)));
      this.boxes.add(new Box("Wardrobe", "Wardrobe", this.obj("loadout.armor").isEmpty() ? "inventory.wardrobe_contents.data" : "loadout.armor", 36));
      this.boxes.add(new Box("Equipment", "Equipment Sets", "loadout.equipment", 36, "Wardrobe"));
      this.boxes.add(new Box("Accessories", "Accessory Bag", "inventory.bag_contents.talisman_bag.data", 0));
      this.boxes.add(new Box("Vault", "Personal Vault", "inventory.personal_vault_contents.data", 0));
      this.boxes.add(new Box("Bags", "Potion Bag", "inventory.bag_contents.potion_bag.data", 0));
      this.boxes.add(new Box("Bags", "Fishing Bag", "inventory.bag_contents.fishing_bag.data", 0));
      this.boxes.add(new Box("Bags", "Quiver", "inventory.bag_contents.quiver.data", 0));
      this.boxes.add(new Box("Bags", "Sack of Sacks", "inventory.bag_contents.sacks_bag.data", 0));
      String[][] rare = {{"Candy Bag", "shared_inventory.candy_inventory_contents.data"}, {"Carnival Masks", "shared_inventory.carnival_mask_inventory_contents.data"},
         {"Farming Toolkit", "garden_player_data.farming_toolkit"}, {"Hunting Toolkit", "foraging.hunting_toolkit"}};
      for (String[] r : rare) {
         if (at(member, r[1]) != null) {
            this.boxes.add(new Box("Bags", r[0], r[1], 0));
         }
      }
   }

   private static int number(String s) {
      try {
         return Integer.parseInt(s);
      } catch (NumberFormatException e) {
         return 99;
      }
   }

   /** Unpacks every item now. Called on the loading thread so opening the viewer doesn't stutter. */
   void unpack() {
      for (Box b : this.boxes) {
         this.tags(b.path());
      }
   }

   List<CompoundTag> tags(String path) {
      return this.tags.computeIfAbsent(path, p -> p.startsWith("loadout.") ? PvTags.loadout(this.member, p.substring(8))
         : p.endsWith("_toolkit") ? PvTags.toolkit(this.obj(p)) : PvTags.tags(this.str(p, null)));
   }

   List<Box> allBoxes() {
      return this.boxes;
   }

   List<Box> boxes(String tab) {
      return this.boxes.stream().filter(b -> tab.equals(b.tab())).toList();
   }

   // ----- reading -----
   static JsonElement at(JsonObject o, String path) {
      JsonElement e = o;
      int from = 0;
      while (from <= path.length()) {
         if (e == null || !e.isJsonObject()) {
            return null;
         }
         int dot = path.indexOf('.', from);
         e = e.getAsJsonObject().get(dot < 0 ? path.substring(from) : path.substring(from, dot));
         if (dot < 0) {
            return e;
         }
         from = dot + 1;
      }
      return e;
   }

   static double num(JsonObject o, String path) {
      return at(o, path) instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : 0;
   }

   static JsonObject obj(JsonObject o, String path) {
      return at(o, path) instanceof JsonObject x ? x : new JsonObject();
   }

   double num(String path) {
      return num(this.member, path);
   }

   JsonObject obj(String path) {
      return obj(this.member, path);
   }

   String str(String path, String def) {
      return at(this.member, path) instanceof JsonPrimitive p ? p.getAsString() : def;
   }

   boolean flag(String path) {
      return at(this.member, path) instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
   }

   int size(String path) {
      JsonElement e = at(this.member, path);
      return e instanceof JsonArray a ? a.size() : e instanceof JsonObject o ? o.size() : 0;
   }

   // ----- items -----
   /** The item list and resource packs can finish loading while the viewer is open: build the stacks again then. */
   private void checkLooks() {
      int now = PvModels.generation() * 2 + (ItemRepo.ready() ? 1 : 0);
      if (now != this.builtFor) {
         this.builtFor = now;
         this.stacks.clear();
         this.values.clear();
         this.rarities.clear();
         this.networth = null;
         this.building = null;
         this.found = null;
         this.museumItems = null;
      }
   }

   List<ItemStack> items(String path) {
      this.checkLooks();
      List<ItemStack> l = this.stacks.get(path);
      if (l == null) {
         l = PvItems.stacks(this.tags(path));
         this.stacks.put(path, l);
      }
      return l;
   }

   /** Inventory in the order the game shows it: hotbar last. */
   List<ItemStack> inventory(String path) {
      List<ItemStack> inv = this.items(path);
      if (inv.size() < 36) {
         return inv;
      }
      List<ItemStack> out = new ArrayList<>(inv.subList(9, 36));
      out.addAll(inv.subList(0, 9));
      return out;
   }

   /** Helmet first. */
   List<ItemStack> armor(String path) {
      List<ItemStack> a = new ArrayList<>(this.items(path));
      Collections.reverse(a);
      return a;
   }

   double value(ItemStack s) {
      if (s.isEmpty()) {
         return 0;
      }
      return this.values.computeIfAbsent(s, PvNetworth::value);
   }

   private static final String[] RARITY = {"VERY SPECIAL", "SPECIAL", "DIVINE", "MYTHIC", "LEGENDARY", "EPIC", "RARE", "UNCOMMON", "COMMON"};
   private static final int[] RARITY_RGB = {0xFF5555, 0xFF5555, 0x55FFFF, 0xFF55FF, 0xFFAA00, 0xAA00AA, 0x5555FF, 0x55FF55, 0xFFFFFF};

   static int rarityColor(String rarity) {
      for (int i = 0; i < RARITY.length; i++) {
         if (RARITY[i].equals(rarity)) {
            return RARITY_RGB[i];
         }
      }
      return 0xAAAAAA;
   }

   /** RGB of the item's rarity, read from the last lore lines. -1 = none. */
   int rarity(ItemStack s) {
      return this.rarities.computeIfAbsent(s, k -> {
         List<String> lore = ItemData.lore(k);
         for (int i = lore.size() - 1; i >= Math.max(0, lore.size() - 4); i--) {
            String line = Skyblock.strip(lore.get(i));
            for (int r = 0; r < RARITY.length; r++) {
               // "§6§lLEGENDARY SWORD", also "a LEGENDARY SWORD a" when recombobulated.
               if ((' ' + line).contains(' ' + RARITY[r])) {
                  return RARITY_RGB[r];
               }
            }
         }
         return -1;
      });
   }

   // ----- item search -----
   private String foundFor = "";
   private List<Found> found;

   List<Found> find(String query) {
      this.checkLooks();
      if (this.found != null && this.foundFor.equals(query)) {
         return this.found;
      }
      List<Found> out = new ArrayList<>();
      for (Box b : this.boxes) {
         List<ItemStack> l = this.items(b.path());
         for (int i = 0; i < l.size(); i++) {
            ItemStack s = l.get(i);
            if (!s.isEmpty() && Skyblock.strip(s.getHoverName().getString()).toLowerCase(Locale.ROOT).contains(query)) {
               out.add(new Found(s, where(b, i)));
            }
         }
      }
      out.sort((a, b) -> Double.compare(this.value(b.stack()), this.value(a.stack())));
      this.foundFor = query;
      this.found = out;
      return out;
   }

   /** Everything on one tab of the Items page with its worth, most valuable first. where limits it to one container. */
   List<PvNetworth.Valued> valued(String tab, String where) {
      this.checkLooks();
      String key = tab + where;
      if (this.networth == null || this.valued != null && this.valuedFor.equals(key) && this.valuedAt == this.networth) {
         return this.networth == null ? List.of() : this.valued;
      }
      List<PvNetworth.Valued> out = new ArrayList<>();
      for (Box b : this.boxes) {
         if (tab.equals(b.tab()) && (where == null || b.where().equals(where))) {
            List<ItemStack> l = this.items(b.path());
            for (int i = 0; i < l.size(); i++) {
               double v = l.get(i).isEmpty() ? 0 : this.value(l.get(i));
               if (v > 0) {
                  out.add(new PvNetworth.Valued(l.get(i), v, where(b, i)));
               }
            }
         }
      }
      out.sort((a, b) -> Double.compare(b.value(), a.value()));
      this.valuedFor = key;
      this.valuedAt = this.networth;
      this.valued = out;
      return out;
   }

   private List<PvNetworth.Valued> valued;
   private String valuedFor;
   private PvNetworth valuedAt;

   private static String where(Box b, int slot) {
      return b.pageSize() <= 0 ? b.where() : b.where() + " " + (slot / b.pageSize() + 1);
   }

   // ----- networth -----
   /** Finished networth, or null while it's being worked out. */
   private PvNetworth networth;
   private PvNetworth building;
   private int box;
   private int slot;
   private boolean priced;
   private int newPrices;
   private boolean museumCounted;
   /** Something new to count: work the total out again behind the one shown. */
   private boolean stale;
   private long waitingSince;

   PvNetworth networth() {
      return this.networth;
   }

   /** Works on the networth for at most a few milliseconds. Call once per frame. */
   void work() {
      this.checkLooks();
      if (!this.museumCounted && this.museum() != null) {
         // The museum comes with its own request, so it joins the total once it's here.
         this.museumCounted = true;
         this.boxes.addAll(this.museumBoxes);
         this.found = null;
         this.stale = this.networth != null && this.building == null && !this.museumBoxes.isEmpty();
      }
      boolean sky = SkyNetworth.ready();
      int fresh = com.vibeaddons.features.itemvalue.ItemValue.newPrices();
      if (this.networth != null && this.building == null && this.priced == sky && this.newPrices == fresh && !this.stale) {
         return;
      }
      if (!sky) {
         // Give the price list a moment before falling back to our own estimate.
         long now = System.currentTimeMillis();
         if (this.waitingSince == 0) {
            this.waitingSince = now;
         }
         if (this.networth != null || now - this.waitingSince < 8000L) {
            return;
         }
      }
      if (this.building == null || this.priced != sky) {
         this.building = new PvNetworth();
         if (this.priced != sky) {
            this.networth = null; // a late price for one new item redoes the total behind the old one instead
         }
         if (this.priced != sky || this.newPrices != fresh) {
            this.values.clear();
         }
         this.stale = false;
         this.newPrices = fresh;
         this.priced = sky;
         this.box = 0;
         this.slot = 0;
      }
      long end = System.nanoTime() + 3_000_000L;
      while (System.nanoTime() < end) {
         if (this.box >= this.boxes.size()) {
            this.finish();
            return;
         }
         Box b = this.boxes.get(this.box);
         List<ItemStack> l = this.items(b.path());
         if (this.slot >= l.size()) {
            this.box++;
            this.slot = 0;
            continue;
         }
         ItemStack s = l.get(this.slot);
         this.building.item(b.category(), s, this.value(s), where(b, this.slot));
         this.slot++;
      }
   }

   private void finish() {
      PvNetworth n = this.building;
      for (Map.Entry<String, JsonElement> e : this.obj("inventory.sacks_counts").entrySet()) {
         if (e.getValue() instanceof JsonPrimitive p && p.isNumber()) {
            n.add("Sacks", p.getAsDouble() * PvNetworth.price(e.getKey()));
         }
      }
      for (Map.Entry<String, JsonElement> e : this.obj("currencies.essence").entrySet()) {
         if (e.getValue() instanceof JsonObject o) {
            n.add("Essence", num(o, "current") * PvNetworth.price("ESSENCE_" + e.getKey().toUpperCase(Locale.ROOT)));
         }
      }
      for (JsonObject p : this.pets()) {
         n.add("Pets", petValue(p));
      }
      n.add("Coins", this.coins());
      n.done();
      this.networth = n;
      this.building = null;
   }

   double coins() {
      return this.num("currencies.coin_purse") + Math.max(0, this.bank) + this.num("profile.bank_account");
   }

   // ----- pets -----
   private List<JsonObject> pets;

   /** Every pet with a type, rarity and XP; the active one first, then by XP. */
   List<JsonObject> pets() {
      if (this.pets == null) {
         List<JsonObject> out = new ArrayList<>();
         if (at(this.member, "pets_data.pets") instanceof JsonArray a) {
            for (JsonElement e : a) {
               if (e instanceof JsonObject p && p.has("type") && p.has("tier") && p.has("exp")) {
                  out.add(p);
               }
            }
         }
         out.sort((x, y) -> active(x) != active(y) ? active(x) ? -1 : 1 : Double.compare(y.get("exp").getAsDouble(), x.get("exp").getAsDouble()));
         this.pets = out;
      }
      return this.pets;
   }

   static boolean active(JsonObject pet) {
      return pet.get("active") instanceof JsonPrimitive p && p.getAsBoolean();
   }

   static String text(JsonObject o, String key) {
      return o.get(key) instanceof JsonPrimitive p ? p.getAsString() : null;
   }

   static int petMax(JsonObject pet) {
      String t = text(pet, "type");
      return "GOLDEN_DRAGON".equals(t) || "JADE_DRAGON".equals(t) || "ROSE_DRAGON".equals(t) ? 200 : 100;
   }

   static int petLevel(JsonObject pet) {
      // Bingo pets level like a common pet at every rarity.
      return PvLevels.petLevel(pet.get("exp").getAsDouble(), "BINGO".equals(text(pet, "type")) ? "COMMON" : petTier(pet), petMax(pet));
   }

   /** The rarity shown in game: a Tier Boost adds one to what Hypixel sends. */
   static String petTier(JsonObject pet) {
      String tier = text(pet, "tier");
      int i = TIERS.indexOf(tier);
      return "PET_ITEM_TIER_BOOST".equals(text(pet, "heldItem")) && !"PHOENIX".equals(text(pet, "type")) && i >= 0 && i + 1 < TIERS.size() ? TIERS.get(i + 1) : tier;
   }

   static final List<String> TIERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

   static double petValue(JsonObject p) {
      if (SkyNetworth.ready()) {
         return SkyNetworth.pet(p);
      }
      double v = PvNetworth.pet(text(p, "type"), Math.max(0, TIERS.indexOf(text(p, "tier"))), petLevel(p));
      String held = text(p, "heldItem"), skin = text(p, "skin");
      return v + (held == null ? 0 : PvNetworth.price(held)) + (skin == null ? 0 : PvNetworth.price("PET_SKIN_" + skin));
   }

   // ----- extra requests, made when their page is first opened -----
   private volatile JsonObject garden;
   private volatile JsonObject museum;
   private volatile boolean gardenDone;
   private volatile boolean museumDone;
   private boolean gardenAsked;
   private boolean museumAsked;

   /** The garden, null while loading; empty if there is none or it couldn't be loaded. */
   JsonObject garden() {
      if (!this.gardenAsked) {
         this.gardenAsked = true;
         com.vibeaddons.features.partyfinder.HypixelStats.data("garden?profile=" + this.id, r -> {
            this.garden = r == null ? new JsonObject() : obj(r, "garden");
            this.gardenDone = true;
         });
      }
      return this.gardenDone ? this.garden : null;
   }

   /** This player's museum, null while loading; empty if there is none, it's hidden or it couldn't be loaded. */
   JsonObject museum() {
      if (!this.museumAsked && !this.museumDone) {
         this.museumAsked = true;
         com.vibeaddons.features.partyfinder.HypixelStats.data("museum?profile=" + this.id, this::museumAnswer);
      }
      return this.museumDone ? this.museum : null;
   }

   private static final int MUSEUM_PAGE = 45;
   private volatile List<Box> museumBoxes = List.of();

   /** Unpacks the donated items (on the thread that asked for them) into boxes for the networth and item search. */
   void museumAnswer(JsonObject r) {
      JsonObject m = r == null ? new JsonObject() : obj(r, "members." + this.uuid);
      List<CompoundTag> donated = new ArrayList<>(), borrowed = new ArrayList<>();
      for (Map.Entry<String, JsonElement> e : obj(m, "items").entrySet()) {
         if (e.getValue() instanceof JsonObject o) {
            // A borrowed item is in the player's own storage and counted there.
            boolean out = o.get("borrowing") instanceof JsonPrimitive b && b.isBoolean() && b.getAsBoolean();
            unpack(o, out ? borrowed : donated);
         }
      }
      if (m.get("special") instanceof JsonArray special) {
         for (JsonElement e : special) {
            if (e instanceof JsonObject o) {
               unpack(o, donated);
            }
         }
      }
      List<Box> out = new ArrayList<>();
      for (int i = 0; i < donated.size(); i += MUSEUM_PAGE) {
         String path = "museum." + i / MUSEUM_PAGE;
         this.tags.put(path, donated.subList(i, Math.min(donated.size(), i + MUSEUM_PAGE)));
         out.add(new Box("Museum", "Museum", path, 0, null));
      }
      this.tags.put("museum.borrowed", borrowed);
      this.museumBoxes = out;
      this.museum = m;
      this.museumDone = true;
   }

   private static void unpack(JsonObject donation, List<CompoundTag> out) {
      if (at(donation, "items.data") instanceof JsonPrimitive p) {
         PvTags.tags(p.getAsString()).stream().filter(t -> !t.isEmpty()).forEach(out::add);
      }
   }

   private List<ItemStack> museumItems;

   /** Donated items, most valuable first. */
   List<ItemStack> museumItems() {
      this.checkLooks();
      if (this.museumItems == null) {
         List<ItemStack> out = new ArrayList<>();
         this.museumBoxes.forEach(b -> out.addAll(this.items(b.path())));
         out.addAll(this.items("museum.borrowed"));
         out.removeIf(ItemStack::isEmpty);
         out.sort((a, b) -> Double.compare(this.value(b), this.value(a)));
         this.museumItems = out;
      }
      return this.museumItems;
   }
}
