package com.vibeaddons.features.profileviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.vibeaddons.features.partyfinder.HypixelStats;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** A looked up player. The last few are kept, so going back to someone is instant while newer data loads. */
record PvData(String name, String uuid, List<PvProfile> profiles) {
   /** One player's lookup. All fields change on the client thread only. */
   static final class Entry {
      String name;
      PvData data;
      /** Why the last lookup failed, or null. */
      String error;
      boolean loading;
      long at;
   }

   private static final int KEEP = 6;
   private static final long FRESH_MS = 3 * 60_000L;
   private static final Map<String, Entry> CACHE = new LinkedHashMap<>(16, 0.75F, true);

   /** The player's entry, starting a lookup if there is nothing recent (or force is set). */
   static Entry get(String name, boolean force) {
      String key = name.toLowerCase(Locale.ROOT);
      Entry e = CACHE.get(key);
      if (e == null) {
         e = new Entry();
         e.name = name;
         CACHE.put(key, e);
         if (CACHE.size() > KEEP) {
            CACHE.remove(CACHE.keySet().iterator().next());
         }
      }
      if (!e.loading && (force || e.data == null || System.currentTimeMillis() - e.at > FRESH_MS)) {
         load(e, name);
      }
      return e;
   }

   private static void load(Entry e, String name) {
      e.loading = true;
      e.error = null;
      HypixelStats.profiles(name, (root, realName, uuid, error) -> {
         PvData d = null;
         String err = error;
         try {
            if (root != null) {
               d = parse(root, realName, uuid);
               d.profiles().forEach(PvProfile::unpack);
               if (d.profiles().isEmpty()) {
                  d = null;
                  err = "no profiles";
               }
            }
         } catch (Exception ex) {
            d = null;
            err = "lookup failed";
         }
         PvData data = d;
         String problem = err;
         Minecraft.getInstance().execute(() -> {
            e.loading = false;
            e.error = problem;
            if (data != null) {
               e.data = data;
               e.name = data.name();
               e.at = System.currentTimeMillis();
            }
         });
      });
   }

   /** Players looked up this session, newest first. */
   static List<Entry> recent() {
      List<Entry> out = new ArrayList<>();
      for (Entry e : CACHE.values()) {
         if (e.data != null) {
            out.add(0, e);
         }
      }
      return out;
   }

   /** Hypixel's skyblock/profiles answer, keeping only this player's own part of each profile. */
   static PvData parse(JsonObject root, String name, String uuid) {
      List<PvProfile> out = new ArrayList<>();
      if (root.get("profiles") instanceof JsonArray list) {
         for (JsonElement e : list) {
            if (e instanceof JsonObject p && p.get("members") instanceof JsonObject members && members.get(uuid) instanceof JsonObject member) {
               String id = PvProfile.text(p, "profile_id"), cute = PvProfile.text(p, "cute_name"), mode = PvProfile.text(p, "game_mode");
               out.add(new PvProfile(id == null ? "" : id, cute == null ? "Unknown" : cute, mode == null ? "normal" : mode,
                  p.get("selected") instanceof JsonPrimitive s && s.getAsBoolean(), members.size(),
                  PvProfile.at(p, "banking.balance") instanceof JsonPrimitive b ? b.getAsDouble() : -1, uuid, member));
            }
         }
      }
      return new PvData(name, uuid, out);
   }

   /** Index of the profile with this id, else the selected one. */
   int index(String profileId) {
      int sel = 0;
      for (int i = 0; i < this.profiles.size(); i++) {
         if (!profileId.isEmpty() && this.profiles.get(i).id.equals(profileId)) {
            return i;
         }
         if (this.profiles.get(i).selected) {
            sel = i;
         }
      }
      return sel;
   }
}
