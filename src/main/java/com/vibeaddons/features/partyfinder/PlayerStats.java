package com.vibeaddons.features.partyfinder;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.profileviewer.PvItems;
import com.vibeaddons.features.profileviewer.PvLevels;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

/**
 * A player's dungeon stats, read from Hypixel's skyblock/profiles answer (their selected profile).
 * Times are in ms, indexed by floor 0-7, 0 = no run. magicalPower is -1 when Hypixel doesn't give it.
 * selectedClass is as Hypixel writes it ("mage"), or "".
 */
public record PlayerStats(double cata, double classAverage, long secrets, int runs, int magicalPower, long[] s, long[] sPlus, long[] masterS,
                          long[] masterSPlus, boolean inventoryApi, List<ItemStack> armor, List<ItemStack> hotbar, Set<String> items, String selectedClass) {
   private static final String[] CLASSES = {"healer", "mage", "berserk", "archer", "tank"};

   /** Best S+ time on a floor in ms, 0 = none. */
   public long sPlusOn(int floor, boolean master) {
      return at(master ? this.masterSPlus : this.sPlus, floor);
   }

   public long sOn(int floor, boolean master) {
      return at(master ? this.masterS : this.s, floor);
   }

   private static long at(long[] a, int floor) {
      return floor < 0 || floor >= a.length ? 0L : a[floor];
   }

   /** The class picked in game as "Mage", or "". Can be a minute or so behind. */
   String className() {
      return this.selectedClass.isEmpty() ? "" : this.selectedClass.substring(0, 1).toUpperCase(Locale.ROOT) + this.selectedClass.substring(1);
   }

   public double secretsPerRun() {
      return this.runs <= 0 ? 0.0 : (double)this.secrets / this.runs;
   }

   /**
    * Whether the player owns an item. "want" is an id or part of a name; "a|b" accepts either. Only meaningful when
    * {@link #inventoryApi} is on.
    */
   public boolean owns(String want) {
      for (String alt : want.split("\\|")) {
         String w = key(alt);
         if (w.isEmpty()) {
            continue;
         }
         for (String have : this.items) {
            if (have.contains(w)) {
               return true;
            }
         }
      }
      return false;
   }

   /** "Necron's Handle" and NECRON_HANDLE style text to one comparable form. */
   static String key(String s) {
      StringBuilder b = new StringBuilder(s.length());
      for (char c : Skyblock.strip(s).toUpperCase(Locale.ROOT).toCharArray()) {
         if (c >= 'A' && c <= 'Z' || c >= '0' && c <= '9') {
            b.append(c);
         } else if ((c == ' ' || c == '_') && b.length() > 0 && b.charAt(b.length() - 1) != '_') {
            b.append('_');
         }
      }
      String out = b.toString();
      return out.endsWith("_") ? out.substring(0, out.length() - 1) : out;
   }

   /** The stats in a skyblock/profiles answer, or null when the player has no SkyBlock profile. */
   static PlayerStats parse(JsonObject root, String uuid) {
      if (!root.has("profiles") || !root.get("profiles").isJsonArray()) {
         return null;
      }
      JsonArray profiles = root.getAsJsonArray("profiles");
      JsonObject member = null;
      for (JsonElement e : profiles) {
         JsonObject p = e.getAsJsonObject();
         JsonObject m = obj(obj(p, "members"), uuid);
         if (m.isEmpty()) {
            continue;
         }
         boolean selected = p.has("selected") && p.get("selected").getAsBoolean();
         if (member == null || selected) {
            member = m;
         }
         if (selected) {
            break;
         }
      }
      return member == null ? null : member(member);
   }

   private static PlayerStats member(JsonObject m) {
      JsonObject d = obj(m, "dungeons");
      JsonObject normal = obj(obj(d, "dungeon_types"), "catacombs");
      JsonObject master = obj(obj(d, "dungeon_types"), "master_catacombs");
      double avg = 0;
      for (String c : CLASSES) {
         avg += PvLevels.dungeonLevel(num(obj(obj(d, "player_classes"), c), "experience", 0));
      }
      int runs = 0;
      for (int f = 0; f <= 7; f++) {
         runs += (int)num(obj(normal, "tier_completions"), String.valueOf(f), 0) + (int)num(obj(master, "tier_completions"), String.valueOf(f), 0);
      }
      JsonObject inv = obj(m, "inventory");
      List<ItemStack> armor = new ArrayList<>(items(inv, "inv_armor"));
      java.util.Collections.reverse(armor); // Hypixel lists boots first
      List<ItemStack> main = items(inv, "inv_contents");
      Set<String> owned = new HashSet<>();
      collect(owned, armor);
      collect(owned, main);
      for (String k : new String[]{"equipment_contents", "ender_chest_contents", "wardrobe_contents", "personal_vault_contents"}) {
         collect(owned, items(inv, k));
      }
      if (m.has("loadout")) {
         collect(owned, PvItems.wardrobe(m));
      }
      JsonObject packs = obj(inv, "backpack_contents");
      for (String k : packs.keySet()) {
         collect(owned, items(packs, k));
      }
      return new PlayerStats(PvLevels.dungeonLevel(num(normal, "experience", 0)), avg / CLASSES.length, (long)num(d, "secrets", 0), runs,
         (int)num(obj(m, "accessory_bag_storage"), "highest_magical_power", -1),
         times(normal, "fastest_time_s"), times(normal, "fastest_time_s_plus"), times(master, "fastest_time_s"), times(master, "fastest_time_s_plus"),
         inv.has("inv_contents"), armor, List.copyOf(main.subList(0, Math.min(9, main.size()))), owned, text(d, "selected_dungeon_class"));
   }

   private static long[] times(JsonObject type, String key) {
      JsonObject t = obj(type, key);
      long[] out = new long[8];
      for (int f = 0; f <= 7; f++) {
         out[f] = (long)num(t, String.valueOf(f), 0);
      }
      return out;
   }

   private static List<ItemStack> items(JsonObject parent, String key) {
      JsonElement data = obj(parent, key).get("data");
      return data == null || !data.isJsonPrimitive() ? List.of() : PvItems.decode(data.getAsString());
   }

   private static void collect(Set<String> out, List<ItemStack> stacks) {
      for (ItemStack st : stacks) {
         if (!st.isEmpty()) {
            out.add(key(ItemData.id(st)));
            out.add(key(st.getHoverName().getString()));
         }
      }
   }

   private static JsonObject obj(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
   }

   private static String text(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
   }

   private static double num(JsonObject o, String key, double def) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : def;
   }

   /** 295000 ms as "4:55". */
   public static String time(long ms) {
      return ms <= 0 ? "-" : ms / 60000L + ":" + String.format(Locale.ROOT, "%02d", ms / 1000L % 60L);
   }
}
