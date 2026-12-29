package com.vibeaddons.features.itemvalue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.features.itemlist.ItemRepo;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

class ItemBreakdownTest {
   private static final JsonObject TERMINATOR = JsonParser.parseString("""
      {"category":"BOW","dungeon_item_conversion_cost":{"essence_type":"DRAGON","amount":300},
       "upgrade_costs":[[{"type":"ESSENCE","essence_type":"DRAGON","amount":100}],[{"type":"ESSENCE","essence_type":"DRAGON","amount":200}],
         [{"type":"ESSENCE","essence_type":"DRAGON","amount":300}],[{"type":"ESSENCE","essence_type":"DRAGON","amount":500}],[{"type":"ESSENCE","essence_type":"DRAGON","amount":750}]],
       "gemstone_slots":[{"slot_type":"JASPER","costs":[{"type":"COINS","coins":1000}]},{"slot_type":"COMBAT","costs":[{"type":"COINS","coins":50},{"type":"ITEM","item_id":"FLAWLESS_JASPER_GEM","amount":2}]}]}""").getAsJsonObject();

   private static ItemBreakdown of(CompoundTag tag, Map<String, Double> prices) {
      return ItemBreakdown.of(tag, 1000, id -> id.equals("TERMINATOR") ? TERMINATOR : null, id -> prices.getOrDefault(id, 0.0));
   }

   private static double part(List<ItemBreakdown.Part> parts, String name) {
      return parts.stream().filter(p -> p.label().replaceAll("§.", "").startsWith(name)).mapToDouble(ItemBreakdown.Part::price).findFirst().orElse(-1);
   }

   @Test
   void terminator() {
      CompoundTag t = new CompoundTag();
      t.putString("id", "TERMINATOR");
      t.putInt("rarity_upgrades", 1);
      t.putInt("hot_potato_count", 13);
      t.putInt("art_of_war_count", 1);
      t.putInt("dungeon_item", 1);
      t.putInt("upgrade_level", 7);
      CompoundTag gems = new CompoundTag();
      gems.putString("COMBAT_0", "PERFECT");
      gems.putString("COMBAT_0_gem", "JASPER");
      ListTag open = new ListTag();
      open.add(StringTag.valueOf("COMBAT_0"));
      gems.put("unlocked_slots", open);
      t.put("gems", gems);
      CompoundTag ench = new CompoundTag();
      ench.putInt("ultimate_soul_eater", 5);
      ench.putInt("power", 7);
      ench.putInt("toxophilite", 8);
      t.put("enchantments", ench);
      ItemBreakdown b = of(t, Map.ofEntries(Map.entry("RECOMBOBULATOR_3000", 10.0), Map.entry("HOT_POTATO_BOOK", 1.0), Map.entry("FUMING_POTATO_BOOK", 5.0),
         Map.entry("THE_ART_OF_WAR", 20.0), Map.entry("ESSENCE_DRAGON", 2.0), Map.entry("FIRST_MASTER_STAR", 30.0), Map.entry("SECOND_MASTER_STAR", 40.0),
         Map.entry("PERFECT_JASPER_GEM", 9.0), Map.entry("FLAWLESS_JASPER_GEM", 3.0), Map.entry("ENCHANTMENT_ULTIMATE_SOUL_EATER_5", 14.0),
         Map.entry("ENCHANTMENT_POWER_7", 100.0), Map.entry("ENCHANTMENT_TOXOPHILITE_1", 6.0)));
      assertEquals(10, part(b.parts(), "Recombobulated"));
      assertEquals(10, part(b.parts(), "Hot Potato Books 10/10"));
      assertEquals(15, part(b.parts(), "Fuming Potato Books 3/5"));
      assertEquals(20, part(b.parts(), "Art of War"));
      assertEquals(600, part(b.parts(), "Dungeonized"));
      assertEquals(3700, part(b.parts(), "Stars 5/5"));
      assertEquals(70, part(b.parts(), "Master Stars 2/5"));
      assertEquals(9, part(b.parts(), "Gem: Perfect Jasper"));
      assertEquals(56, part(b.parts(), "Gem slots unlocked 1"));
      assertEquals(100, b.enchants().get(0).price());
      assertEquals(14, part(b.enchants(), "Soul Eater 5"));
      assertEquals(6, part(b.enchants(), "Toxophilite 8"));
      assertEquals(1000 + 10 + 10 + 15 + 20 + 600 + 3700 + 70 + 9 + 56 + 120, b.total());
   }

   @Test
   void fraggedMidas() {
      ItemRepo.Stack frag = new ItemRepo.Stack("GOLDEN_FRAGMENT", 1);
      List<ItemRepo.Stack> recipe = Arrays.asList(frag, frag, frag, frag, new ItemRepo.Stack("MIDAS_SWORD", 1), frag, frag, frag, frag);
      List<ItemBreakdown.Part> frags = ItemBreakdown.frags(recipe, "MIDAS_SWORD", ItemBreakdown::title, id -> 11);
      assertEquals(88, part(frags, "Fragged: 8x Golden Fragment"));
      assertEquals(1, frags.size());
      assertTrue(ItemBreakdown.frags(recipe, "MIDAS_STAFF", ItemBreakdown::title, id -> 11).isEmpty());
      CompoundTag t = new CompoundTag();
      t.putString("id", "STARRED_MIDAS_SWORD");
      t.putInt("additional_coins", 500);
      ItemBreakdown b = ItemBreakdown.of(t, 9, frags, id -> null, id -> 0);
      assertEquals(9 + 88 + 500, b.total());
   }

   @Test
   void enchantLevelsNoBookHas() {
      CompoundTag t = new CompoundTag();
      t.putString("id", "HYPERION");
      CompoundTag ench = new CompoundTag();
      ench.putInt("scavenger", 6);
      ench.putInt("efficiency", 7);
      ench.putInt("lethality", 5);
      ench.putInt("sharpness", 7);
      t.put("enchantments", ench);
      ItemBreakdown b = of(t, Map.of("ENCHANTMENT_SCAVENGER_5", 3.0, "GOLDEN_BOUNTY", 50.0, "SIL_EX", 7.0, "ENCHANTMENT_EFFICIENCY_5", 1.0,
         "ENCHANTMENT_LETHALITY_3", 2.0, "ENCHANTMENT_SHARPNESS_6", 5.0));
      assertEquals(53, part(b.enchants(), "Scavenger 6"));
      assertEquals(15, part(b.enchants(), "Efficiency 7"));
      assertEquals(8, part(b.enchants(), "Lethality 5"));
      assertTrue(b.missing());
      assertEquals(0, part(b.enchants(), "Sharpness 7")); // two level 6 books don't make a level 7
   }

   @Test
   void petLinesAddUpToItsPrice() {
      JsonObject pet = JsonParser.parseString("{\"type\":\"TIGER\",\"heldItem\":\"PET_ITEM_TIGER_PLUSHIE\",\"skin\":null}").getAsJsonObject();
      ItemBreakdown b = ItemBreakdown.pet(pet, 100, id -> 30);
      assertEquals(70, b.base());
      assertEquals(100, b.total());
      assertTrue(!b.plain());
   }
}
