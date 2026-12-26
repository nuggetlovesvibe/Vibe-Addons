package com.vibeaddons.features.profileviewer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** Unpacks the item data in Hypixel's answers. {@link PvItems} makes stacks of it. */
final class PvTags {
   private PvTags() {
   }

   /** The raw items, one per slot (empty tags for empty slots). Safe on any thread. */
   static List<CompoundTag> tags(String b64) {
      return slots(root(b64));
   }

   static List<CompoundTag> slots(CompoundTag root) {
      ListTag list = root.getListOrEmpty("i");
      List<CompoundTag> out = new ArrayList<>(list.size());
      for (int i = 0; i < list.size(); i++) {
         out.add(list.get(i) instanceof CompoundTag c ? c : new CompoundTag());
      }
      return out;
   }

   private static CompoundTag root(String b64) {
      try {
         return b64 == null || b64.isEmpty() ? new CompoundTag() : root(Base64.getDecoder().decode(b64));
      } catch (Exception e) {
         return new CompoundTag();
      }
   }

   static CompoundTag root(byte[] gzipped) {
      try {
         return NbtIo.readCompressed(new ByteArrayInputStream(gzipped), NbtAccounter.unlimitedHeap());
      } catch (Exception e) {
         return new CompoundTag();
      }
   }

   private static final String[] ARMOR_SET = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};
   private static final String[] EQUIPMENT_SET = {"EQUIPMENT_SLOT_1", "EQUIPMENT_SLOT_2", "EQUIPMENT_SLOT_3", "EQUIPMENT_SLOT_4"};

   /**
    * The wardrobe as Hypixel sends it now: loadout.armor (or loadout.equipment) has a numbered set for every column, each piece packed
    * on its own. Returned like the old wardrobe, in pages of 36 with one set per column. Safe on any thread.
    */
   static List<CompoundTag> loadout(JsonObject member, String kind) {
      if (!(member.get("loadout") instanceof JsonObject l) || !(l.get(kind) instanceof JsonObject sets)) {
         return List.of();
      }
      String[] rows = kind.equals("armor") ? ARMOR_SET : EQUIPMENT_SET;
      List<String> keys = sets.keySet().stream().filter(k -> k.matches("\\d{1,3}")).sorted(Comparator.comparingInt(Integer::parseInt)).toList();
      int first = keys.contains("0") ? 0 : 1;
      List<CompoundTag> out = new ArrayList<>();
      for (String k : keys) {
         int set = Integer.parseInt(k) - first;
         for (int row = 0; row < 4; row++) {
            if (!(sets.get(k) instanceof JsonObject o) || !(o.get(rows[row]) instanceof JsonObject piece) || !(piece.get("data") instanceof JsonPrimitive data)) {
               continue;
            }
            CompoundTag item = tags(data.getAsString()).stream().filter(t -> !t.isEmpty()).findFirst().orElse(null);
            if (item != null) {
               while (out.size() < (set / 9 + 1) * 36) {
                  out.add(new CompoundTag());
               }
               out.set(set / 9 * 36 + row * 9 + set % 9, item);
            }
         }
      }
      return out;
   }

   /** Tools put away in the farming or hunting toolkit. Ones in use are in the inventory already. Safe on any thread. */
   static List<CompoundTag> toolkit(JsonObject kit) {
      List<CompoundTag> out = new ArrayList<>();
      if (!(kit.get("IS_UNLOCKED") instanceof JsonPrimitive u) || !u.getAsBoolean()) {
         return out;
      }
      for (Map.Entry<String, JsonElement> group : kit.entrySet()) {
         JsonElement used = kit.get("IN_USE") instanceof JsonObject use ? use.get(group.getKey()) : null;
         if (group.getKey().equals("IN_USE") || !group.getValue().isJsonObject() && !group.getValue().isJsonArray()) {
            continue;
         }
         for (Map.Entry<String, JsonElement> tool : numbered(group.getValue()).entrySet()) {
            boolean inUse = used != null && numbered(used).get(tool.getKey()) instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
            if (inUse || !(tool.getValue() instanceof JsonObject o) || !(o.get("data") instanceof JsonPrimitive data)) {
               continue;
            }
            // Only the SkyBlock data is stored here, without the item around it.
            CompoundTag extra = root(data.getAsString());
            if (!extra.getStringOr("id", "").isEmpty()) {
               CompoundTag tag = new CompoundTag(), item = new CompoundTag();
               tag.put("ExtraAttributes", extra);
               item.putShort("id", (short) 339);
               item.putByte("Count", (byte) 1);
               item.put("tag", tag);
               out.add(item);
            }
         }
      }
      return out;
   }

   /** An object's entries, or an array's by index. */
   private static Map<String, JsonElement> numbered(JsonElement e) {
      Map<String, JsonElement> out = new LinkedHashMap<>();
      if (e instanceof JsonObject o) {
         o.entrySet().forEach(x -> out.put(x.getKey(), x.getValue()));
      } else if (e instanceof JsonArray a) {
         for (int i = 0; i < a.size(); i++) {
            out.put(String.valueOf(i), a.get(i));
         }
      }
      return out;
   }
}
