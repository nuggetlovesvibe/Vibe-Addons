package com.vibeaddons.features.trophyfish;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.util.SafeFiles;
import com.vibeaddons.core.util.TabLines;
import com.vibeaddons.features.partyfinder.HypixelStats;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/**
 * How many of each trophy fish you've caught, per account and SkyBlock profile. Filled from Hypixel's API (your own key)
 * and Odger's menu, and kept up to date from chat. Client thread only.
 */
final class TrophyCounts {
   static final class Profile {
      /** Fish key -> [bronze, silver, gold, diamond]. */
      Map<String, int[]> fish = new HashMap<>();
      /** When the full counts last came from the API or Odger; 0 = only catches seen in chat. */
      long synced;

      int[] of(Fish f) {
         int[] c = this.fish.get(f.key());
         return c == null || c.length != 4 ? new int[4] : c;
      }

      void set(Fish f, int tier, int count) {
         int[] c = this.of(f);
         c[tier] = count;
         this.fish.put(f.key(), c);
      }

      int total(Fish f) {
         int n = 0;
         for (int c : this.of(f)) {
            n += c;
         }
         return n;
      }

      /** How many of the 18 fish were caught in this tier. */
      int species(int tier) {
         int n = 0;
         for (Fish f : Fish.values()) {
            n += this.of(f)[tier] > 0 ? 1 : 0;
         }
         return n;
      }
   }

   static final class Data {
      Map<String, Profile> profiles = new HashMap<>();
      /** Last SkyBlock profile per account, for when the tab list doesn't show it. */
      Map<String, String> last = new HashMap<>();
   }

   static final Pattern CATCH = Pattern.compile("TROPHY FISH! You caught (?:an? )?(.+?) (BRONZE|SILVER|GOLD|DIAMOND)[.!]");
   private static final Pattern ODGER = Pattern.compile("(Bronze|Silver|Gold|Diamond) (?:✖|✔ \\(([0-9,]+)\\))");
   private static final Pattern PROFILE = Pattern.compile("Profile:\\s*([A-Za-z]+)");
   private static final long FRESH_MS = 3 * 60_000L;
   private static final Gson GSON = new Gson();

   private static Data data;
   private static boolean loading;
   private static String error;
   private static long loadedAt;
   private static String loadedFor = "";

   private TrophyCounts() {
   }

   private static Path file() {
      return FeatureConfig.dir().resolve("trophy_fish.json");
   }

   private static Data data() {
      if (data == null) {
         try {
            if (Files.exists(file())) {
               data = GSON.fromJson(Files.readString(file()), Data.class);
            }
         } catch (Exception ignored) {
         }
         if (data == null) data = new Data();
         if (data.profiles == null) data.profiles = new HashMap<>();
         if (data.last == null) data.last = new HashMap<>();
         data.profiles.values().removeIf(p -> p == null || p.fish == null);
      }
      return data;
   }

   private static void save() {
      try {
         Files.createDirectories(FeatureConfig.dir());
         SafeFiles.writeString(file(), GSON.toJson(data()));
      } catch (Exception ignored) {
      }
   }

   private static String account() {
      return Minecraft.getInstance().getUser().getProfileId().toString();
   }

   /** Name of the SkyBlock profile you're on (or were last on), "" if never seen. */
   static String profileName() {
      Data d = data();
      String line = TabLines.find("Profile:");
      Matcher m = line == null ? null : PROFILE.matcher(line);
      if (m != null && m.find()) {
         d.last.put(account(), m.group(1));
      }
      return d.last.getOrDefault(account(), "");
   }

   static Profile current() {
      return data().profiles.computeIfAbsent(account() + "/" + profileName(), k -> new Profile());
   }

   static boolean loading() {
      return loading;
   }

   /** Why the last API lookup failed, or null. */
   static String error() {
      return error;
   }

   // ----- chat -----
   static void chat(String plain) {
      Matcher m = CATCH.matcher(plain);
      Fish f = m.find() ? Fish.byName(m.group(1)) : null;
      if (f != null) {
         int tier = List.of(Fish.TIERS).indexOf(m.group(2));
         Profile p = current();
         p.set(f, tier, p.of(f)[tier] + 1);
         save();
      }
   }

   // ----- Odger's menu -----
   /** Reads one item of Odger's Trophy Fish menu. Returns whether it listed a fish's tiers. */
   static boolean odger(Profile p, String name, List<String> lore) {
      Fish f = Fish.byName(name);
      boolean any = false;
      if (f != null) {
         for (String l : lore) {
            Matcher m = ODGER.matcher(l);
            if (m.find()) {
               int tier = List.of(Fish.TIERS).indexOf(m.group(1).toUpperCase(java.util.Locale.ROOT));
               p.set(f, tier, m.group(2) == null ? 0 : Integer.parseInt(m.group(2).replace(",", "")));
               any = true;
            }
         }
      }
      return any;
   }

   static void odgerDone() {
      current().synced = System.currentTimeMillis();
      save();
   }

   // ----- API -----
   static void refresh(boolean force) {
      String who = account();
      if (loading || !HypixelStats.hasKey() || !force && who.equals(loadedFor) && System.currentTimeMillis() - loadedAt < FRESH_MS) {
         return;
      }
      loading = true;
      error = null;
      HypixelStats.profiles(Minecraft.getInstance().getUser().getName(), (root, name, uuid, err) -> Minecraft.getInstance().execute(() -> {
         loading = false;
         error = err;
         if (root == null) {
            return;
         }
         try {
            merge(data(), root, who, uuid, System.currentTimeMillis());
            loadedAt = System.currentTimeMillis();
            loadedFor = who;
            save();
         } catch (Exception e) {
            error = "lookup failed";
         }
      }));
   }

   /** Takes every profile's counts from a skyblock/profiles answer. The API lags behind chat, so the higher count wins. */
   static void merge(Data d, JsonObject root, String account, String uuid, long now) {
      if (!(root.get("profiles") instanceof JsonArray list)) {
         return;
      }
      for (JsonElement e : list) {
         if (!(e instanceof JsonObject o && o.get("cute_name") instanceof JsonPrimitive cute && o.get("members") instanceof JsonObject members
            && members.get(uuid) instanceof JsonObject member)) {
            continue;
         }
         if (o.get("selected") instanceof JsonPrimitive s && s.getAsBoolean()) {
            d.last.putIfAbsent(account, cute.getAsString());
         }
         Profile p = d.profiles.computeIfAbsent(account + "/" + cute.getAsString(), k -> new Profile());
         p.synced = now;
         if (member.get("trophy_fish") instanceof JsonObject caught) {
            for (Fish f : Fish.values()) {
               for (int t = 0; t < 4; t++) {
                  if (caught.get(f.key() + "_" + Fish.TIERS[t].toLowerCase(java.util.Locale.ROOT)) instanceof JsonPrimitive n && n.isNumber()) {
                     p.set(f, t, Math.max(p.of(f)[t], n.getAsInt()));
                  }
               }
            }
         }
      }
   }
}
