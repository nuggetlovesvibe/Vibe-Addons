package com.vibeaddons.features.profileviewer;

import com.vibeaddons.features.itemlist.ItemRepo;
import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Bestiary islands, mobs and tier brackets from the NEU repo (constants/bestiary.json). */
final class PvBestiary {
   record Mob(String name, String plain, ItemStack icon, int cap, int bracket, List<String> ids) {
   }

   record Island(String key, String name, ItemStack icon, List<Mob> mobs) {
   }

   private static List<Island> islands = List.of();
   private static final Map<Integer, long[]> BRACKETS = new HashMap<>();
   private static long tried;

   private PvBestiary() {
   }

   static List<Island> islands() {
      if (islands.isEmpty() && System.currentTimeMillis() - tried > 5000) {
         tried = System.currentTimeMillis();
         try {
            String txt = ItemRepo.constant("bestiary.json");
            if (txt != null) {
               parse(JsonParser.parseString(txt).getAsJsonObject());
            }
         } catch (Exception ignored) {
         }
      }
      return islands;
   }

   private static void parse(JsonObject root) {
      for (Map.Entry<String, JsonElement> b : root.getAsJsonObject("brackets").entrySet()) {
         var arr = b.getValue().getAsJsonArray();
         long[] t = new long[arr.size()];
         for (int i = 0; i < t.length; i++) {
            t[i] = arr.get(i).getAsLong();
         }
         BRACKETS.put(Integer.parseInt(b.getKey()), t);
      }
      List<Island> out = new ArrayList<>();
      for (Map.Entry<String, JsonElement> e : root.entrySet()) {
         if (e.getKey().equals("brackets") || e.getKey().equals("bracketSets") || !e.getValue().isJsonObject()) {
            continue;
         }
         JsonObject o = e.getValue().getAsJsonObject();
         if (o.has("hasSubcategories") && o.get("hasSubcategories").getAsBoolean()) {
            for (Map.Entry<String, JsonElement> sub : o.entrySet()) {
               if (sub.getValue().isJsonObject() && sub.getValue().getAsJsonObject().has("mobs")) {
                  JsonObject so = sub.getValue().getAsJsonObject();
                  out.add(island(e.getKey() + "/" + sub.getKey(), o.get("name").getAsString() + ": " + so.get("name").getAsString(), so));
               }
            }
         } else if (o.has("mobs")) {
            out.add(island(e.getKey(), o.get("name").getAsString(), o));
         }
      }
      islands = out;
   }

   private static Island island(String key, String name, JsonObject o) {
      List<Mob> mobs = new ArrayList<>();
      for (JsonElement me : o.getAsJsonArray("mobs")) {
         JsonObject m = me.getAsJsonObject();
         List<String> ids = new ArrayList<>();
         m.getAsJsonArray("mobs").forEach(x -> ids.add(x.getAsString()));
         String n = m.get("name").getAsString();
         mobs.add(new Mob(n, n.replaceAll("§.", ""), icon(m), m.has("cap") ? m.get("cap").getAsInt() : 0, m.has("bracket") ? m.get("bracket").getAsInt() : 1, ids));
      }
      return new Island(key, name.replaceAll("§.", ""), o.has("icon") ? icon(o.getAsJsonObject("icon")) : new ItemStack(Items.MAP), mobs);
   }

   private static ItemStack icon(JsonObject o) {
      if (o.has("texture")) {
         ItemStack s = new ItemStack(Items.PLAYER_HEAD);
         String tex = o.get("texture").getAsString();
         s.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(UUID.nameUUIDFromBytes(tex.getBytes(StandardCharsets.UTF_8)), "VibePv",
            new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", tex))))));
         return s;
      }
      if (o.has("item")) {
         Item it = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(o.get("item").getAsString().toLowerCase()));
         return new ItemStack(it == null || it == Items.AIR ? Items.PAPER : it);
      }
      return new ItemStack(Items.PAPER);
   }

   static long kills(Mob m, JsonObject kills) {
      long k = 0;
      for (String id : m.ids()) {
         JsonElement e = kills.get(id);
         if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            k += e.getAsLong();
         }
      }
      return k;
   }

   private static long[] br(Mob m) {
      return BRACKETS.getOrDefault(m.bracket(), new long[0]);
   }

   static int maxTier(Mob m) {
      long[] b = br(m);
      int t = 0;
      while (t < b.length && b[t] <= m.cap()) {
         t++;
      }
      return Math.max(1, t);
   }

   static int tier(Mob m, long kills) {
      long[] b = br(m);
      int max = maxTier(m), t = 0;
      while (t < max && t < b.length && kills >= b[t]) {
         t++;
      }
      return t;
   }

   static long next(Mob m, int tier) {
      long[] b = br(m);
      return tier < b.length ? b[tier] : 0;
   }
}
