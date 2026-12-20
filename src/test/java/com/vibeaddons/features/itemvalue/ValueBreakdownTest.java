package com.vibeaddons.features.itemvalue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class ValueBreakdownTest {
   @Test
   void sumsBaseAndModifiers() {
      String json = """
         {"craftPrice":[
           {"price":800000000,"itemTag":"HYPERION","attribute":null,"formattedReson":"Base Item price","count":1},
           {"price":900000000,"itemTag":"HYPERION","attribute":"id","count":1},
           {"price":5000000,"itemTag":"ENCHANTMENT_ULTIMATE_WISE_5","attribute":"enchant_ultimate_wise","count":1},
           {"price":3000000,"itemTag":"ENCHANTMENT_SHARPNESS_7","attribute":"enchant_sharpness","count":1},
           {"price":7000000,"itemTag":"RECOMBOBULATOR_3000","attribute":"rarity_upgrades","count":1},
           {"price":20000000,"itemTag":"FIFTH_MASTER_STAR","attribute":"upgrade_level","count":1},
           {"price":30000000,"itemTag":"ESSENCE_WITHER","attribute":"upgrade_level","count":1500},
           {"price":2000000,"itemTag":"PERFECT_SAPPHIRE_GEM","attribute":"COMBAT_0","count":1},
           {"price":0,"itemTag":"HOT_POTATO_BOOK","attribute":"hot_potato_count","count":10}
         ]}""";
      ValueBreakdown b = ValueBreakdown.parse(JsonParser.parseString(json));
      assertEquals(800_000_000L, b.base());
      assertEquals(67_000_000L, b.modifiers());
      assertEquals(867_000_000L, b.total());
      assertEquals("Stars", b.groups().get(0).label());
      assertEquals(50_000_000L, b.groups().get(0).price());
      assertEquals(5, b.groups().size());
      assertEquals("Ultimate Wise 5", b.detail().stream().filter(p -> p.price() == 5_000_000L).findFirst().orElseThrow().label());
   }

   @Test
   void groupsAttributes() {
      assertEquals("Gemstones", ValueBreakdown.group("COMBAT_0"));
      assertEquals("Gemstones", ValueBreakdown.group("unlocked_slots"));
      assertEquals("Recombobulator", ValueBreakdown.group("rarity_upgrades"));
      assertEquals("Potato Books", ValueBreakdown.group("hot_potato_count"));
      assertEquals("Stars", ValueBreakdown.group("dungeon_item_level"));
      assertEquals("Enchants", ValueBreakdown.group("enchant_sharpness"));
      assertEquals("Gemstone Power Scroll", ValueBreakdown.group("gemstone_power_scroll"));
   }

   @Test
   void rejectsBadInput() {
      assertNull(ValueBreakdown.parse(JsonParser.parseString("{}")));
      assertNull(ValueBreakdown.parse(null));
   }
}
