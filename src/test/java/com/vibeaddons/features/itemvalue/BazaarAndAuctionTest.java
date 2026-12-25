package com.vibeaddons.features.itemvalue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BazaarAndAuctionTest {
   @Test
   void readsAnOrder() {
      BazaarOrder o = BazaarOrder.read("SELL Enchanted Diamond", List.of("Worth 1M coins", "", "Offer amount: 1,024x", "Filled: 512/1,024 50%!",
         "Price per unit: 1,234.5 coins", "You have 632,064 coins to claim!"));
      assertTrue(o.sell());
      assertEquals("Enchanted Diamond", o.name());
      assertEquals(1234.5 * 512, o.open(), 0.01);
      assertEquals(632_064, o.coinsToClaim(), 0.01);
      assertTrue(o.beaten(new double[]{1234.4, 1000}));
      assertFalse(o.beaten(new double[]{1234.5, 1000}));
      assertFalse(o.beaten(null));
      BazaarOrder b = BazaarOrder.read("BUY Enchanted Coal", List.of("Order amount: 64x", "Price per unit: 10 coins", "You have 3 items to claim!"));
      assertFalse(b.sell());
      assertEquals(3, b.itemsToClaim());
      assertTrue(b.beaten(new double[]{12, 10.1}));
      assertNull(BazaarOrder.read("Go Back", List.of("To Bazaar")));
   }

   @Test
   void bookNamesBecomeBazaarIds() {
      assertEquals(List.of("ENCHANTMENT_WISE_5", "ENCHANTMENT_ULTIMATE_WISE_5"), BazaarOrder.bookIds("Wise V"));
      assertEquals(List.of(), BazaarOrder.bookIds("Enchanted Diamond"));
   }

   @Test
   void guardOnlyStopsBadPrices() {
      assertTrue(AuctionGuard.bad(true, 1_000_000, 10_000_000, 30));
      assertFalse(AuctionGuard.bad(true, 9_500_000, 10_000_000, 30));
      assertTrue(AuctionGuard.bad(false, 20_000_000, 10_000_000, 50));
      assertFalse(AuctionGuard.bad(false, 14_000_000, 10_000_000, 50));
      assertFalse(AuctionGuard.bad(true, 1, 0, 30));
      assertFalse(AuctionGuard.bad(true, 0, 10_000_000, 30));
   }

   @Test
   void suggestionsPutTheClosestNameFirst() {
      List<SearchSuggestions.Item> items = List.of(item("Enchanted Diamond Block", "B"), item("Diamond", "D"), item("Diamond Sword", "S"), item("Wolf", "W0"), item("Wolf", "W1"));
      List<SearchSuggestions.Hit> hits = SearchSuggestions.find(items, "diamond", 5, k -> k.equals("S") ? 0 : 10);
      assertEquals(List.of("Diamond", "Enchanted Diamond Block"), hits.stream().map(h -> h.item().name()).toList());
      List<SearchSuggestions.Hit> wolf = SearchSuggestions.find(items, "wolf", 5, k -> k.equals("W0") ? 10 : 5);
      assertEquals(1, wolf.size());
      assertEquals(5, wolf.get(0).price(), 0.01);
   }

   private static SearchSuggestions.Item item(String name, String key) {
      return new SearchSuggestions.Item(name, name.toLowerCase(), name, key);
   }

   @Test
   void unsoldSkinsAreSuggestedWithoutAPrice() {
      List<SearchSuggestions.Item> items = List.of(item("Tactical Wolfhound Helmet Skin", "WOLFHOUND_TACTICAL"), item("Wolfhound Helmet", "WOLFHOUND_HELMET"));
      List<SearchSuggestions.Hit> hits = SearchSuggestions.find(items, "wolfhound", 5, k -> k.equals("WOLFHOUND_TACTICAL") ? SearchSuggestions.NO_PRICE : 10);
      assertEquals(2, hits.size());
      assertEquals("WOLFHOUND_TACTICAL", hits.get(1).item().key());
   }
}
