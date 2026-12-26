package com.vibeaddons.features.itemvalue;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.vibeaddons.core.util.ItemData;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Prices from SkyCofl (sky.coflnet.com). All requests run on one background thread, are batched (the price estimate and
 * craft breakdown endpoints take many items per request) and stay under Cofl's public limits (30 per 10s, 100 per
 * minute per IP) with a local limit of 15 per 10s / 60 per minute, plus a pause on HTTP 429.
 */
final class CoflPrices {
   private static final String API = "https://sky.coflnet.com/api";
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;
   private static final Gson GSON = new Gson();
   private static final long AH_TTL = 300_000L;
   private static final long BZ_TTL = 60_000L;
   private static final long FAIL_TTL = 60_000L;
   private static final int BATCH = 16;
   private static final int MAX_PENDING = 64;
   private static final Set<String> SKIP_KEYS = Set.of("uuid", "uid", "timestamp", "originTag", "bossId", "spawnedFor");

   /**
    * Auction House estimate: lowest matching BIN, median of similar sales, 24h volume, full craft cost (-1 = unknown) and
    * the full value breakdown (clean lowest BIN + every modifier; null when unknown).
    */
   record Ah(long lbin, long median, double volume, long craft, ValueBreakdown breakdown) {
   }

   /** Bazaar prices per item: instant buy, instant sell, weekly buy / sell volume, craft cost per item (-1 = unknown). */
   record Bz(double buy, double sell, long buyWeek, long sellWeek, long craft) {
   }

   private record Entry<T>(T value, long at) {
   }

   /** What a batch needs to send for one item. */
   private record Pending(String key, JsonObject slot, JsonObject represent) {
   }

   private static final Map<String, Entry<Ah>> AH = new ConcurrentHashMap<>();
   private static final Map<String, Entry<Bz>> BZ = new ConcurrentHashMap<>();
   private static final Map<String, Entry<Long>> BZ_CRAFT = new ConcurrentHashMap<>();
   private static final Map<String, Entry<Long>> LIVE = new ConcurrentHashMap<>();
   private static final Set<String> LIVE_PENDING = ConcurrentHashMap.newKeySet();
   private static final long LIVE_TTL = 60_000L;
   private static final Map<String, Pending> AH_PENDING = new ConcurrentHashMap<>();
   private static final Map<String, Pending> CRAFT_PENDING = new ConcurrentHashMap<>();
   private static final Set<String> BZ_PENDING = ConcurrentHashMap.newKeySet();
   private static volatile Set<String> bazaarTags = Set.of();
   private static volatile long tagsAt;
   private static volatile long pausedUntil;
   private static long prunedAt;
   private static final Deque<Long> SENT = new ArrayDeque<>();
   private static ScheduledExecutorService worker;

   private CoflPrices() {
   }

   static synchronized void start() {
      if (worker == null) {
         worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "VibeAddons-Cofl");
            t.setDaemon(true);
            return t;
         });
         worker.scheduleWithFixedDelay(CoflPrices::tick, 0L, 400L, TimeUnit.MILLISECONDS);
      }
   }

   static void clear() {
      AH.clear();
      BZ.clear();
      BZ_CRAFT.clear();
      LIVE.clear();
      LISTED.clear();
      tagsAt = 0L;
   }

   static int cached() {
      return AH.size() + BZ.size();
   }

   static boolean tagsLoaded() {
      return !bazaarTags.isEmpty();
   }

   static boolean onBazaar(String tag) {
      return tag != null && bazaarTags.contains(tag);
   }

   // ---- lookups (render thread) ----

   /** Cached estimate for an Auction House item, queuing a fetch when missing or stale. Null until loaded. */
   static Ah ah(ItemStack stack, String tag) {
      CompoundTag extra = ItemData.tag(stack);
      JsonObject plain = plain(extra, true);
      String key = tag + plain;
      Entry<Ah> e = AH.get(key);
      long now = System.currentTimeMillis();
      if ((e == null || now - e.at > (e.value == null ? FAIL_TTL : AH_TTL)) && !AH_PENDING.containsKey(key) && AH_PENDING.size() < MAX_PENDING) {
         AH_PENDING.put(key, new Pending(key, slot(stack, extra), represent(stack, tag, extra)));
      }
      return e == null ? null : e.value;
   }

   /**
    * Cheapest BIN currently listed for an item id, ignoring modifiers (live, unlike the smoothed bulk list). Null until
    * loaded or when nothing is listed.
    */
   static Long liveBin(String tag) {
      Entry<Long> e = LIVE.get(tag);
      if ((e == null || System.currentTimeMillis() - e.at > LIVE_TTL) && LIVE_PENDING.size() < MAX_PENDING) {
         LIVE_PENDING.add(tag);
      }
      return e == null ? null : e.value;
   }

   private static final long NEW_TTL = 540_000L;
   private static volatile int newPrices;

   /** Live lowest BIN of an item missing from the bulk price lists, looked up at most every few minutes. 0 until known. */
   static double newItemBin(String tag) {
      Entry<Long> e = LIVE.get(tag);
      if ((e == null || System.currentTimeMillis() - e.at > NEW_TTL) && LIVE_PENDING.size() < MAX_PENDING) {
         LIVE_PENDING.add(tag);
      }
      return e == null || e.value == null ? 0 : e.value;
   }

   /** Lowest BIN per item for the price lists: 0 = nothing listed. */
   private static final Map<String, Entry<Long>> LISTED = new ConcurrentHashMap<>();
   private static volatile Deque<String> listedQueue = new java.util.concurrent.ConcurrentLinkedDeque<>();

   /** Lowest BIN listed when it was last looked up: 0 = nothing listed, -1 = not looked up yet. Doesn't ask by itself. */
   static long listed(String tag) {
      Entry<Long> e = LISTED.get(tag);
      return e == null ? -1L : e.value;
   }

   /** Asks for the lowest BIN of these items, most wanted first, in the background. Replaces the previous wishes. */
   static void wantListed(java.util.Collection<String> tags) {
      long now = System.currentTimeMillis();
      Deque<String> q = new java.util.concurrent.ConcurrentLinkedDeque<>();
      for (String t : tags) {
         Entry<Long> e = LISTED.get(t);
         if (e == null || now - e.at > NEW_TTL) {
            q.add(t);
         }
      }
      listedQueue = q;
   }

   /** Whether a long list of look-ups may send one more: it leaves room for the items you hover. */
   private static synchronized boolean spare() {
      long now = System.currentTimeMillis();
      int recent = 0;
      for (long t : SENT) {
         if (now - t <= 60_000L) {
            recent++;
         }
      }
      return recent < 45;
   }

   /** Goes up when an item gets its first live price, so totals worked out without it can be redone. */
   static int newPrices() {
      return newPrices;
   }

   /** Cached Bazaar prices for a tag, queuing a fetch when missing or stale. Null until loaded. */
   static Bz bz(ItemStack stack, String tag) {
      long now = System.currentTimeMillis();
      Entry<Bz> e = BZ.get(tag);
      if ((e == null || now - e.at > BZ_TTL) && BZ_PENDING.size() < MAX_PENDING) {
         BZ_PENDING.add(tag);
      }
      Entry<Long> c = BZ_CRAFT.get(tag);
      if ((c == null || now - c.at > AH_TTL) && !CRAFT_PENDING.containsKey(tag) && CRAFT_PENDING.size() < MAX_PENDING) {
         CRAFT_PENDING.put(tag, new Pending(tag, null, represent(stack, tag, ItemData.tag(stack))));
      }
      if (e == null || e.value == null) {
         return null;
      }
      long craft = c == null || c.value == null ? -1L : c.value;
      Bz b = e.value;
      return craft == b.craft ? b : new Bz(b.buy, b.sell, b.buyWeek, b.sellWeek, craft);
   }

   // ---- worker ----

   private static void tick() {
      try {
         long now = System.currentTimeMillis();
         if (now < pausedUntil) {
            return;
         }
         if (now - prunedAt > 60_000L) {
            prunedAt = now;
            AH.values().removeIf(e -> now - e.at > 2 * AH_TTL);
            BZ.values().removeIf(e -> now - e.at > 10 * BZ_TTL);
            BZ_CRAFT.values().removeIf(e -> now - e.at > 2 * AH_TTL);
            LIVE.values().removeIf(e -> now - e.at > 10 * LIVE_TTL);
         }
         if (now - tagsAt > 3_600_000L && allow()) {
            tagsAt = now;
            loadTags();
            return;
         }
         if (!AH_PENDING.isEmpty() && allow(2)) {
            flushAh();
            return;
         }
         if (!BZ_PENDING.isEmpty() && allow()) {
            Iterator<String> it = BZ_PENDING.iterator();
            String tag = it.next();
            it.remove();
            loadSnapshot(tag);
            return;
         }
         if (!LIVE_PENDING.isEmpty() && allow()) {
            Iterator<String> it = LIVE_PENDING.iterator();
            String tag = it.next();
            it.remove();
            loadLive(tag);
            return;
         }
         if (!CRAFT_PENDING.isEmpty() && allow()) {
            flushCraft();
            return;
         }
         if (!listedQueue.isEmpty() && spare() && allow()) {
            String tag = listedQueue.poll();
            if (tag != null) {
               loadLive(tag);
            }
         }
      } catch (Throwable ignored) {
      }
   }

   private static boolean allow() {
      return allow(1);
   }

   /** Local rate limit: at most 15 requests per 10 seconds and 60 per minute. */
   private static synchronized boolean allow(int n) {
      long now = System.currentTimeMillis();
      while (!SENT.isEmpty() && now - SENT.peekFirst() > 60_000L) {
         SENT.pollFirst();
      }
      int recent = 0;
      for (long t : SENT) {
         if (now - t <= 10_000L) {
            recent++;
         }
      }
      if (recent + n > 15 || SENT.size() + n > 60) {
         return false;
      }
      for (int i = 0; i < n; i++) {
         SENT.addLast(now);
      }
      return true;
   }

   private static String send(HttpRequest.Builder b) throws Exception {
      HttpResponse<String> r = HTTP.send(b.timeout(Duration.ofSeconds(20)).header("User-Agent", "VibeAddons").build(),
         HttpResponse.BodyHandlers.ofString());
      if (r.statusCode() == 429) {
         long wait = r.headers().firstValue("Retry-After").map(v -> {
            try {
               return Long.parseLong(v.trim()) * 1000L;
            } catch (NumberFormatException e) {
               return 30_000L;
            }
         }).orElse(30_000L);
         pausedUntil = System.currentTimeMillis() + Math.max(10_000L, wait);
         return null;
      }
      return r.statusCode() == 200 ? r.body() : null;
   }

   private static String get(String path) throws Exception {
      return send(HttpRequest.newBuilder(URI.create(API + path)).GET());
   }

   private static String post(String path, JsonElement body) throws Exception {
      return send(HttpRequest.newBuilder(URI.create(API + path)).header("Content-Type", "application/json")
         .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))));
   }

   private static void loadTags() {
      try {
         String body = get("/items/bazaar/tags");
         if (body != null) {
            Set<String> out = new HashSet<>();
            for (JsonElement e : GSON.fromJson(body, JsonArray.class)) {
               out.add(e.getAsString());
            }
            if (!out.isEmpty()) {
               bazaarTags = out;
               return;
            }
         }
      } catch (Exception ignored) {
      }
      tagsAt = System.currentTimeMillis() - 3_540_000L; // retry in a minute
   }

   private static void loadSnapshot(String tag) {
      long now = System.currentTimeMillis();
      try {
         String body = get("/bazaar/" + tag + "/snapshot");
         if (body != null) {
            JsonObject o = GSON.fromJson(body, JsonObject.class);
            BZ.put(tag, new Entry<>(new Bz(num(o, "buyPrice"), num(o, "sellPrice"), (long) num(o, "buyMovingWeek"),
               (long) num(o, "sellMovingWeek"), -1L), now));
            return;
         }
      } catch (Exception ignored) {
      }
      Entry<Bz> old = BZ.get(tag);
      BZ.put(tag, new Entry<>(old == null ? null : old.value, now - BZ_TTL + FAIL_TTL / 2));
   }

   private static void loadLive(String tag) {
      long now = System.currentTimeMillis();
      try {
         String body = get("/item/price/" + tag + "/current");
         if (body != null) {
            JsonObject o = GSON.fromJson(body, JsonObject.class);
            long buy = (long) num(o, "buy");
            Long live = buy > 0 && num(o, "available") > 0 ? buy : null;
            LISTED.put(tag, new Entry<>(live == null ? 0L : live, now));
            Entry<Long> had = LIVE.put(tag, new Entry<>(live, now));
            if (live != null && (had == null || had.value == null)) {
               newPrices++;
            }
            return;
         }
      } catch (Exception ignored) {
      }
      Entry<Long> old = LIVE.get(tag);
      LIVE.put(tag, new Entry<>(old == null ? null : old.value, now - LIVE_TTL + FAIL_TTL / 2));
   }

   private static List<Pending> take(Map<String, Pending> pending) {
      List<Pending> batch = new ArrayList<>();
      for (Iterator<Pending> it = pending.values().iterator(); it.hasNext() && batch.size() < BATCH; ) {
         batch.add(it.next());
      }
      return batch;
   }

   private static void flushAh() {
      List<Pending> batch = take(AH_PENDING);
      long now = System.currentTimeMillis();
      JsonArray slots = new JsonArray();
      JsonArray reps = new JsonArray();
      for (Pending p : batch) {
         slots.add(p.slot);
         reps.add(p.represent);
      }
      JsonArray est = null;
      JsonArray craft = null;
      try {
         JsonObject inv = new JsonObject();
         inv.add("slots", slots);
         JsonObject req = new JsonObject();
         req.addProperty("jsonNbt", GSON.toJson(inv));
         String body = post("/price/nbt", req);
         est = body == null ? null : GSON.fromJson(body, JsonArray.class);
      } catch (Exception ignored) {
      }
      try {
         String body = post("/mod/pricing/breakdown", reps);
         craft = body == null ? null : GSON.fromJson(body, JsonArray.class);
      } catch (Exception ignored) {
      }
      for (int i = 0; i < batch.size(); i++) {
         Pending p = batch.get(i);
         AH_PENDING.remove(p.key);
         JsonElement e = est != null && i < est.size() ? est.get(i) : null;
         JsonElement ce = craft != null && i < craft.size() ? craft.get(i) : null;
         long craftCost = craftCost(ce);
         ValueBreakdown vb = ValueBreakdown.parse(ce);
         if (e == null || !e.isJsonObject()) {
            AH.put(p.key, new Entry<>(vb == null ? null : new Ah(0L, 0L, 0.0, craftCost, vb), now));
            continue;
         }
         JsonObject o = e.getAsJsonObject();
         AH.put(p.key, new Entry<>(new Ah((long) num(o, "lbin"), (long) num(o, "median"), num(o, "volume"), craftCost, vb), now));
      }
   }

   private static void flushCraft() {
      List<Pending> batch = take(CRAFT_PENDING);
      long now = System.currentTimeMillis();
      JsonArray reps = new JsonArray();
      for (Pending p : batch) {
         reps.add(p.represent);
      }
      JsonArray craft = null;
      try {
         String body = post("/mod/pricing/breakdown", reps);
         craft = body == null ? null : GSON.fromJson(body, JsonArray.class);
      } catch (Exception ignored) {
      }
      for (int i = 0; i < batch.size(); i++) {
         Pending p = batch.get(i);
         CRAFT_PENDING.remove(p.key);
         long c = craft != null && i < craft.size() ? craftCost(craft.get(i)) : -1L;
         BZ_CRAFT.put(p.key, new Entry<>(c, craft == null ? now - AH_TTL + FAIL_TTL : now));
      }
   }

   /**
    * Full craft cost from a pricing breakdown: the cost to craft the base item (its "id" modifier, or the base item price
    * when it has no recipe) plus every modifier (reforge, stars, enchants, recomb, gems, scrolls, ...).
    */
   private static long craftCost(JsonElement e) {
      if (e == null || !e.isJsonObject() || !e.getAsJsonObject().has("craftPrice")) {
         return -1L;
      }
      long base = 0L;
      long id = -1L;
      long mods = 0L;
      for (JsonElement el : e.getAsJsonObject().getAsJsonArray("craftPrice")) {
         JsonObject p = el.getAsJsonObject();
         long price = (long) num(p, "price");
         JsonElement attr = p.get("attribute");
         if (attr == null || attr.isJsonNull()) {
            base = price;
         } else if ("id".equals(attr.getAsString())) {
            id = price;
         } else {
            mods += Math.max(0L, price);
         }
      }
      long total = (id > 0 ? id : base) + mods;
      return total > 0 ? total : -1L;
   }

   private static double num(JsonObject o, String k) {
      JsonElement e = o.get(k);
      return e == null || e.isJsonNull() ? 0.0 : e.getAsDouble();
   }

   // ---- item conversion ----

   /** The item as a mineflayer inventory slot, the format /api/price/nbt reads. */
   private static JsonObject slot(ItemStack stack, CompoundTag extra) {
      JsonObject display = new JsonObject();
      display.add("Name", typed("string", new JsonPrimitive(ItemData.formatted(stack.getHoverName()))));
      JsonArray lore = new JsonArray();
      for (String l : ItemData.lore(stack)) {
         lore.add(l);
      }
      JsonObject loreList = new JsonObject();
      loreList.addProperty("type", "string");
      loreList.add("value", lore);
      display.add("Lore", typed("list", loreList));
      JsonObject root = new JsonObject();
      root.add("ExtraAttributes", typed(extra, true));
      root.add("display", typed("compound", display));
      JsonObject nbt = typed("compound", root);
      nbt.addProperty("name", "");
      JsonObject slot = new JsonObject();
      slot.addProperty("type", 1);
      slot.addProperty("count", 1);
      slot.addProperty("metadata", 0);
      slot.addProperty("name", "item");
      slot.add("nbt", nbt);
      return slot;
   }

   /** The item as an ItemRepresent, the format /api/mod/pricing/breakdown reads. */
   private static JsonObject represent(ItemStack stack, String tag, CompoundTag extra) {
      JsonObject o = new JsonObject();
      o.addProperty("itemName", stack.getHoverName().getString());
      o.addProperty("tag", tag);
      o.addProperty("count", 1);
      JsonObject attrs = plain(extra, true);
      o.add("extraAttributes", attrs);
      JsonElement ench = attrs.get("enchantments");
      o.add("enchantments", ench != null && ench.isJsonObject() ? ench : new JsonObject());
      return o;
   }

   private static JsonObject typed(String type, JsonElement value) {
      JsonObject o = new JsonObject();
      o.addProperty("type", type);
      o.add("value", value);
      return o;
   }

   /** Prismarine-nbt style typed JSON ({type, value}) of a tag. */
   private static JsonObject typed(Tag t, boolean top) {
      return switch (t.getId()) {
         case Tag.TAG_BYTE -> typed("byte", new JsonPrimitive(t.asNumber().orElse(0).byteValue()));
         case Tag.TAG_SHORT -> typed("short", new JsonPrimitive(t.asNumber().orElse(0).shortValue()));
         case Tag.TAG_INT -> typed("int", new JsonPrimitive(t.asNumber().orElse(0).intValue()));
         case Tag.TAG_LONG -> {
            long v = t.asNumber().orElse(0).longValue();
            JsonArray a = new JsonArray();
            a.add((int) (v >> 32));
            a.add((int) v);
            yield typed("long", a);
         }
         case Tag.TAG_FLOAT -> typed("float", new JsonPrimitive(t.asNumber().orElse(0).floatValue()));
         case Tag.TAG_DOUBLE -> typed("double", new JsonPrimitive(t.asNumber().orElse(0).doubleValue()));
         case Tag.TAG_STRING -> typed("string", new JsonPrimitive(t.asString().orElse("")));
         case Tag.TAG_LIST -> {
            String inner = "end";
            JsonArray a = new JsonArray();
            if (t instanceof ListTag l) {
               for (Tag el : l) {
                  JsonObject te = typed(el, false);
                  if (te != null) {
                     inner = te.get("type").getAsString();
                     a.add(te.get("value"));
                  }
               }
            }
            JsonObject v = new JsonObject();
            v.addProperty("type", inner);
            v.add("value", a);
            yield typed("list", v);
         }
         case Tag.TAG_COMPOUND -> {
            JsonObject v = new JsonObject();
            if (t instanceof CompoundTag c) {
               for (String k : c.keySet()) {
                  Tag el = c.get(k);
                  if (el == null || top && SKIP_KEYS.contains(k)) {
                     continue;
                  }
                  JsonObject te = typed(el, false);
                  if (te != null) {
                     v.add(k, te);
                  }
               }
            }
            yield typed("compound", v);
         }
         default -> null;
      };
   }

   /** Plain JSON of a compound (numbers, strings, arrays, objects), sorted so it works as a cache key. */
   private static JsonObject plain(CompoundTag c, boolean top) {
      JsonObject o = new JsonObject();
      List<String> keys = new ArrayList<>(c.keySet());
      keys.sort(null);
      for (String k : keys) {
         if (top && SKIP_KEYS.contains(k)) {
            continue;
         }
         JsonElement e = plain(c.get(k));
         if (e != null) {
            o.add(k, e);
         }
      }
      return o;
   }

   private static JsonElement plain(Tag t) {
      if (t == null) {
         return null;
      }
      return switch (t.getId()) {
         case Tag.TAG_BYTE, Tag.TAG_SHORT, Tag.TAG_INT, Tag.TAG_LONG -> new JsonPrimitive(t.asNumber().orElse(0).longValue());
         case Tag.TAG_FLOAT, Tag.TAG_DOUBLE -> new JsonPrimitive(t.asNumber().orElse(0).doubleValue());
         case Tag.TAG_STRING -> new JsonPrimitive(t.asString().orElse(""));
         case Tag.TAG_LIST -> {
            JsonArray a = new JsonArray();
            if (t instanceof ListTag l) {
               for (Tag el : l) {
                  JsonElement pe = plain(el);
                  a.add(pe == null ? JsonNull.INSTANCE : pe);
               }
            }
            yield a;
         }
         case Tag.TAG_COMPOUND -> t instanceof CompoundTag c ? plain(c, false) : null;
         default -> null;
      };
   }
}
