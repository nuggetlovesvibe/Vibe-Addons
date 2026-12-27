package com.vibeaddons.features.itemtools;

import com.google.gson.Gson;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeFiles;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.TabLines;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * What was in each storage menu the last time you opened it: Ender Chest, backpacks, sacks, wardrobe, accessory bag,
 * other bags, pets and chests on your island. Kept per account and SkyBlock profile, on this PC only. Reads menus you
 * open yourself; it never opens or clicks anything.
 */
public final class ItemStore {
   static final class Item {
      /** Price-list key: the SkyBlock id, TYPE;tier for pets, NAME;level for books. */
      String id;
      /** Name with colour codes. */
      String name;
      long count;
      /** Accessory Power, 0 for anything else. */
      int power;
      boolean recomb;
      /** An accessory whose requirement you don't meet: it gives no power until you do. */
      boolean locked;
   }

   static final class Place {
      String label;
      /** Command that opens it, or null (island chests). */
      String command;
      int[] pos;
      /** How many pages the menu had when this page was read (0 = one-page menu or not known). */
      int pages;
      /** Accessory Bag: read before items moved between pages, so it needs opening again. */
      boolean stale;
      List<Item> items = new ArrayList<>();
   }

   static final class Timer {
      String label;
      long end;
   }

   static final class Profile {
      Map<String, Place> places = new LinkedHashMap<>();
      /** Accessories that left the bag page they were on and haven't turned up on another one yet. */
      List<Item> moved = new ArrayList<>();
      Set<String> museum = new HashSet<>();
      Map<String, Timer> timers = new LinkedHashMap<>();
   }

   static final class Data {
      Map<String, Profile> profiles = new HashMap<>();
      /** Last SkyBlock profile seen per account, for when the tab list doesn't show it. */
      Map<String, String> last = new HashMap<>();
   }

   private static final Pattern PAGE = Pattern.compile("\\((\\d+)/(\\d+)\\)");
   private static final Pattern ENDER = Pattern.compile("^Ender Chest \\((\\d+)/\\d+\\)");
   private static final Pattern BACKPACK = Pattern.compile("Backpack.*\\(Slot #(\\d+)\\)");
   private static final Pattern STORED = Pattern.compile("Stored:\\s*([0-9,]+)");
   private static final Pattern GEM = Pattern.compile("^\\s*(Rough|Flawed|Fine|Flawless|Perfect):\\s*([0-9,]+)");
   private static final Pattern PROFILE = Pattern.compile("Profile:\\s*([A-Za-z]+)");
   private static final Pattern POWER = Pattern.compile("(?:Accessory|Magical) Power: \\+(\\d+)");
   /** Keys of Accessory Bag pages: this + the page number. */
   static final String BAG = "accessory_bag:";
   private static final Gson GSON = new Gson();
   private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "Vibe Addons Item Store");
      t.setDaemon(true);
      return t;
   });

   private static final List<BooleanSupplier> USERS = new ArrayList<>();
   private static Data data;
   private static boolean dirty;
   /** Goes up whenever stored contents change, so screens know to rebuild. */
   static int version;
   private static Screen screen;
   private static int openTicks;
   /** An Accessory Bag page that lost items, waiting for a second look in case it's still loading. */
   private static Place unsure;
   private static BlockPos lastBlock;
   private static long lastBlockAt;

   private ItemStore() {
   }

   /** Starts recording while any of the given modules is on. */
   static synchronized void use(BooleanSupplier enabled) {
      USERS.add(enabled);
      if (USERS.size() > 1) {
         return;
      }
      ItemTools.hook();
      UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
         if (level.isClientSide()) {
            lastBlock = hit.getBlockPos().immutable();
            lastBlockAt = System.currentTimeMillis();
         }
         return InteractionResult.PASS;
      });
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
         if (dirty) {
            write(GSON.toJson(data));
         }
      });
   }

   private static boolean wanted() {
      for (BooleanSupplier b : USERS) {
         if (b.getAsBoolean()) {
            return true;
         }
      }
      return false;
   }

   private static void tick(Minecraft mc) {
      if (mc.player == null) {
         return;
      }
      if (dirty && mc.player.tickCount % 100 == 0) {
         dirty = false;
         String json = GSON.toJson(data);
         IO.execute(() -> write(json));
      }
      Screen s = mc.gui.screen();
      if (s != screen) {
         screen = s;
         openTicks = 0;
         unsure = null;
      }
      openTicks++;
      // Menus fill a moment after they open; re-read twice a second to catch what you move.
      if ((openTicks % 10 == 5 || unsure != null && openTicks % 10 == 8) && s instanceof AbstractContainerScreen<?> cs && wanted() && Skyblock.inSkyblock()) {
         capture(cs);
      }
   }

   // ---- storage ----

   private static Path file() {
      return FeatureConfig.dir().resolve("items_seen.json");
   }

   private static void write(String json) {
      try {
         Files.createDirectories(FeatureConfig.dir());
         SafeFiles.writeString(file(), json);
      } catch (Exception ignored) {
      }
   }

   private static Data data() {
      if (data == null) {
         try {
            if (Files.exists(file())) {
               data = GSON.fromJson(Files.readString(file()), Data.class);
            }
         } catch (Exception ignored) {
         }
         if (data == null) {
            data = new Data();
         }
         if (data.profiles == null) data.profiles = new HashMap<>();
         if (data.last == null) data.last = new HashMap<>();
         data.profiles.values().removeIf(p -> p == null || p.places == null || p.moved == null || p.museum == null || p.timers == null);
      }
      return data;
   }

   /** The store of the SkyBlock profile you're on. */
   static Profile profile() {
      Data d = data();
      String account = Minecraft.getInstance().getUser().getProfileId().toString();
      String line = TabLines.find("Profile:");
      Matcher m = line == null ? null : PROFILE.matcher(line);
      String name = d.last.getOrDefault(account, "default");
      if (m != null && m.find() && !m.group(1).equals(name)) {
         name = m.group(1);
         d.last.put(account, name);
         changed();
      }
      return d.profiles.computeIfAbsent(account + "/" + name, k -> new Profile());
   }

   /** Name of the SkyBlock profile you're on ("Mango"), or "default" when it was never seen. */
   static String profileName() {
      profile();
      return data().last.getOrDefault(Minecraft.getInstance().getUser().getProfileId().toString(), "default");
   }

   static void changed() {
      dirty = true;
      version++;
   }

   // ---- reading menus ----

   static String title(Screen s) {
      return Skyblock.strip(s.getTitle().getString()).trim();
   }

   /** The menu's own slots, without your inventory. */
   static List<ItemStack> menuItems(AbstractContainerScreen<?> s) {
      List<ItemStack> out = new ArrayList<>();
      for (Slot slot : s.getMenu().slots) {
         if (!(slot.container instanceof Inventory)) {
            out.add(slot.getItem());
         }
      }
      return out;
   }

   private static void capture(AbstractContainerScreen<?> s) {
      String title = title(s);
      Place p = new Place();
      String key = null;
      Matcher m = ENDER.matcher(title);
      boolean sack = false;
      if (m.find()) {
         key = "ec:" + m.group(1);
         p.label = "Ender Chest " + m.group(1);
         p.command = "enderchest " + m.group(1);
      } else if ((m = BACKPACK.matcher(title)).find()) {
         key = "bp:" + m.group(1);
         p.label = "Backpack " + m.group(1);
         p.command = "backpack " + m.group(1);
      } else if (title.endsWith("Sack") || title.contains(" Sack (")) {
         sack = true;
         String name = PAGE.matcher(title).replaceAll("").trim();
         key = "sack:" + name + page(title);
         p.label = name;
         p.command = "sacks";
      } else if (title.equals("Chest") || title.equals("Large Chest")) {
         BlockPos pos = chestPos();
         if (pos == null) {
            return;
         }
         key = "chest:" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
         p.label = "Island chest at " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
         p.pos = new int[]{pos.getX(), pos.getY(), pos.getZ()};
      } else {
         String[][] menus = {{"Accessory Bag", "accessories"}, {"Wardrobe", "wardrobe"}, {"Pets", "pets"}, {"Quiver", "quiver"},
            {"Fishing Bag", "fishingbag"}, {"Potion Bag", "potionbag"}, {"Personal Vault", null}};
         for (String[] e : menus) {
            if (PAGE.matcher(title).replaceAll("").trim().equals(e[0])) {
               int page = page(title);
               key = prefix(e[0]) + page;
               p.label = e[0] + (page > 1 ? " page " + page : "");
               p.command = e[1];
               p.pages = pages(title);
               if (!key.startsWith(BAG)) {
                  dropPagesAfter(prefix(e[0]), title);
               }
               break;
            }
         }
      }
      if (key == null) {
         return;
      }
      List<ItemStack> stacks = menuItems(s);
      boolean any = false;
      for (ItemStack st : stacks) {
         any |= !st.isEmpty();
      }
      // Nothing at all: either the contents are still on their way or the chest really is empty. Give it a second.
      if (!any && openTicks < 25) {
         return;
      }
      for (ItemStack st : stacks) {
         if (st.isEmpty()) {
            continue;
         }
         if (sack) {
            sackItem(st, p.items);
         } else {
            Item it = read(st);
            if (it != null) {
               p.items.add(it);
            }
         }
      }
      if (key.startsWith(BAG)) {
         bagPage(key, p);
         return;
      }
      Map<String, Place> places = profile().places;
      Place old = places.get(key);
      if (p.items.isEmpty()) {
         if (old != null) {
            places.remove(key);
            changed();
         }
      } else if (old == null || old.pages != p.pages || !same(old.items, p.items)) {
         places.put(key, p);
         changed();
      }
   }

   private static void bagPage(String key, Place p) {
      Profile profile = profile();
      Place old = profile.places.get(key);
      if (old != null && !old.stale && old.pages == p.pages && same(old.items, p.items)) {
         unsure = null;
         return;
      }
      if (old != null && !ids(p.items).containsAll(ids(old.items)) && (unsure == null || !same(unsure.items, p.items))) {
         unsure = p;
         return;
      }
      unsure = null;
      bagPage(profile, key, p, ids(inventory().items));
      changed();
   }

   /**
    * Stores a page of the Accessory Bag. Adding or removing an accessory pushes others onto the next or previous page, so what
    * left this page still counts as owned until it turns up or every page was read again.
    *
    * @param carried ids in your inventory: taken out of the bag, not moved
    */
   static void bagPage(Profile profile, String key, Place now, Set<String> carried) {
      Map<String, Place> places = profile.places;
      List<Item> gone = new ArrayList<>();
      Place old = places.put(key, now);
      if (old != null) {
         gone.addAll(old.items);
      }
      places.entrySet().removeIf(e -> {
         boolean past = e.getKey().startsWith(BAG) && Integer.parseInt(e.getKey().substring(BAG.length())) > now.pages;
         if (past) {
            gone.addAll(e.getValue().items);
         }
         return past;
      });
      List<Place> bag = places.entrySet().stream().filter(e -> e.getKey().startsWith(BAG)).map(Map.Entry::getValue).toList();
      Set<String> known = new HashSet<>(carried);
      bag.forEach(b -> known.addAll(ids(b.items)));
      boolean lost = false;
      for (Item i : gone) {
         if (i.power > 0 && known.add(i.id)) {
            profile.moved.add(i);
            lost = true;
         }
      }
      // A page that was already due for another look is part of the same change; the ones read since are still right.
      if (lost && (old == null || !old.stale)) {
         bag.forEach(b -> b.stale = b != now);
      }
      Set<String> found = new HashSet<>(carried);
      bag.forEach(b -> found.addAll(ids(b.items)));
      profile.moved.removeIf(i -> found.contains(i.id));
      if (bag.size() >= now.pages && bag.stream().noneMatch(b -> b.stale)) {
         profile.moved.clear();
      }
      if (profile.moved.isEmpty()) {
         bag.forEach(b -> b.stale = false);
      }
   }

   private static Set<String> ids(List<Item> items) {
      Set<String> out = new HashSet<>();
      items.forEach(i -> out.add(i.id));
      return out;
   }

   static String prefix(String menu) {
      return menu.toLowerCase(Locale.ROOT).replace(' ', '_') + ":";
   }

   static int pages(String title) {
      Matcher m = PAGE.matcher(title);
      return m.find() ? Integer.parseInt(m.group(2)) : 1;
   }

   static int page(String title) {
      Matcher m = PAGE.matcher(title);
      return m.find() ? Integer.parseInt(m.group(1)) : 1;
   }

   /** Forgets pages past the last one, when a bag got shorter. */
   private static void dropPagesAfter(String prefix, String title) {
      Matcher m = PAGE.matcher(title);
      int last = m.find() ? Integer.parseInt(m.group(2)) : 1;
      if (profile().places.keySet().removeIf(k -> k.startsWith(prefix) && Integer.parseInt(k.substring(prefix.length())) > last)) {
         changed();
      }
   }

   /** The chest you just clicked on your island; the same position for both halves of a double chest. */
   private static BlockPos chestPos() {
      Minecraft mc = Minecraft.getInstance();
      if (lastBlock == null || mc.level == null || !Skyblock.inIsland("Private Island")) {
         return null;
      }
      // The click has to belong to this menu, not to an earlier block.
      if (System.currentTimeMillis() - lastBlockAt > openTicks * 50L + 3000L) {
         return null;
      }
      BlockState st = mc.level.getBlockState(lastBlock);
      if (!(st.getBlock() instanceof ChestBlock)) {
         return null;
      }
      if (st.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
         return lastBlock;
      }
      BlockPos other = lastBlock.relative(ChestBlock.getConnectedDirection(st));
      return other.compareTo(lastBlock) < 0 ? other : lastBlock;
   }

   static Item read(ItemStack st) {
      String id = ItemValue.priceKey(st);
      if (id == null) {
         return null; // menu buttons have no SkyBlock id
      }
      Item it = new Item();
      it.id = id;
      it.name = ItemData.formatted(st.getHoverName());
      it.count = st.getCount();
      it.recomb = ItemData.tag(st).getIntOr("rarity_upgrades", 0) > 0;
      List<String> lore = ItemData.lore(st);
      it.power = power(lore);
      it.locked = it.power > 0 && locked(lore);
      return it;
   }

   /** Whether the item says you're missing its requirement ("☠ Requires Zombie Slayer 6."). */
   static boolean locked(List<String> lore) {
      for (String l : lore) {
         String s = Skyblock.strip(l).trim();
         if (s.startsWith("☠ Requires ") || s.startsWith("❣ Requires ")) {
            return true;
         }
      }
      return false;
   }

   /** Accessory Power of an item from its lore (the printed number, else by rarity), 0 when it isn't an accessory. */
   static int power(List<String> lore) {
      // Old Personal Compactors only wait for /reclaim: they no longer count and nobody can get one.
      for (String l : lore) {
         if (Skyblock.strip(l).trim().equals("Legacy Item")) {
            return 0;
         }
      }
      for (int i = lore.size() - 1; i >= 0; i--) {
         String l = Skyblock.strip(lore.get(i)).trim();
         if (l.endsWith("ACCESSORY") || l.contains("ACCESSORY ")) {
            for (String x : lore) {
               Matcher m = POWER.matcher(Skyblock.strip(x));
               if (m.find()) {
                  return Integer.parseInt(m.group(1));
               }
            }
            return AccessoryMath.powerOf(l);
         }
      }
      return 0;
   }

   private static void sackItem(ItemStack st, List<Item> out) {
      String plain = Skyblock.strip(st.getHoverName().getString()).trim();
      for (String raw : ItemData.lore(st)) {
         String l = Skyblock.strip(raw);
         Matcher m = STORED.matcher(l);
         if (m.find()) {
            String id = ItemValue.priceKey(st);
            add(out, id == null ? ItemValue.idByName(plain) : id, ItemData.formatted(st.getHoverName()), m.group(1));
            return;
         }
         Matcher g = GEM.matcher(l);
         if (plain.endsWith("Gemstones") && g.find()) {
            String gem = plain.substring(0, plain.length() - "Gemstones".length()).trim();
            add(out, (g.group(1) + "_" + gem + "_GEM").toUpperCase(Locale.ROOT).replace(' ', '_'), "§f" + g.group(1) + " " + gem + " Gemstone", g.group(2));
         }
      }
   }

   private static void add(List<Item> out, String id, String name, String count) {
      Item it = new Item();
      it.id = id == null ? "" : id;
      it.name = name;
      it.count = Long.parseLong(count.replace(",", ""));
      if (it.count > 0) {
         out.add(it);
      }
   }

   private static boolean same(List<Item> a, List<Item> b) {
      if (a.size() != b.size()) {
         return false;
      }
      for (int i = 0; i < a.size(); i++) {
         Item x = a.get(i);
         Item y = b.get(i);
         if (x.count != y.count || x.power != y.power || x.recomb != y.recomb || x.locked != y.locked || !x.id.equals(y.id) || !x.name.equals(y.name)) {
            return false;
         }
      }
      return true;
   }

   // ---- asking ----

   /** Your inventory and armor right now. */
   static Place inventory() {
      Place p = new Place();
      p.label = "Inventory";
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         Inventory inv = mc.player.getInventory();
         for (int i = 0; i < inv.getContainerSize(); i++) {
            Item it = inv.getItem(i).isEmpty() ? null : read(inv.getItem(i));
            if (it != null) {
               p.items.add(it);
            }
         }
      }
      return p;
   }

   /** Every remembered place plus your inventory. Island chests that are gone are forgotten. */
   static List<Place> places() {
      Minecraft mc = Minecraft.getInstance();
      Map<String, Place> places = profile().places;
      if (mc.level != null && Skyblock.inIsland("Private Island")) {
         if (places.values().removeIf(p -> {
            if (p.pos == null) {
               return false;
            }
            BlockPos b = new BlockPos(p.pos[0], p.pos[1], p.pos[2]);
            return mc.level.isLoaded(b) && !(mc.level.getBlockState(b).getBlock() instanceof ChestBlock);
         })) {
            changed();
         }
      }
      List<Place> out = new ArrayList<>();
      out.add(inventory());
      out.addAll(places.values());
      return out;
   }

   /** Item id → where you have it (first place found). */
   static Map<String, String> whereAll() {
      Map<String, String> out = new HashMap<>();
      for (Place p : places()) {
         for (Item i : p.items) {
            out.putIfAbsent(i.id, p.label);
         }
      }
      return out;
   }

   /** Runs a slow load off the main thread. */
   static void async(Runnable r) {
      CompletableFuture.runAsync(r, IO);
   }
}
