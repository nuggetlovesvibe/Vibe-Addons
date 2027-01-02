package com.vibeaddons.features.itemlist;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class WikiObtainTest {
   private static List<String> parse(String html, String item) {
      return WikiObtain.parse(html, item, npc -> npc.equals("Rusty") ? "Gold Mine (1, 2, 3)" : "");
   }

   @Test
   void readsTheObtainingSectionOnly() {
      assertEquals(List.of("§fHas a 0.1% chance to drop from Runic Mobs & more.", "§7• §fAlso in a Gift Bag"), parse(
         "<p>A Runebook is an accessory.</p><h2 id=\"o\">Obtaining</h2><span class=\"mw-editsection\"><span>[</span><a>edit</a><span>]</span></span>"
            + "<p>Has a 0.1% chance to <b>drop</b> from <a>Runic&#160;Mobs</a> &amp; more.</p><ul><li>Also in a Gift Bag</li></ul>"
            + "<h3>Game Message</h3><p>You found it!</p><h2>History</h2><p>Added.</p>", "Runebook"));
   }

   @Test
   void shopTablesNameTheNpc() {
      assertEquals(List.of("§eShop Purchase", "§7• §fBuy from Rusty for 500,000 Coins", "§fGold Mine (1, 2, 3)"), parse(
         "<h2>Obtaining</h2><h3>Shop Purchase</h3><table><tr><th>Merchant</th><th>Cost</th><th>Stock</th><th>Requirement</th></tr>"
            + "<tr><td>Rusty</td><td>500,000 Coins</td><td></td><td>Already Unlocked</td></tr></table>", "King Talisman"));
   }

   @Test
   void sharedPagesUseTheItemsRow() {
      assertEquals(List.of("§7• §fSource: Winter Bundle", "§fMinion Skins are cosmetic."), parse(
         "<p>Minion Skins are cosmetic.</p><h2>Minion Skins</h2><table><tr><th>Name</th><th>Source</th></tr>"
            + "<tr><td>Beheaded</td><td>Black Friday</td></tr><tr><td>Fishy Penguin</td><td>Winter Bundle</td></tr></table>", "Fishy Penguin Minion Skin"));
   }

   @Test
   void punctuationInNamesStillMatches() {
      assertEquals(List.of("§7• §fSource: Fire Sale"), parse(
         "<h2>List</h2><table><tr><th>Name</th><th>Source</th></tr><tr><td>Rat-stronaut Jr.</td><td>Fire Sale</td></tr></table>", "◆ Rat-stronaut Jr."));
   }

   @Test
   void unknownPriceKeepsTheShop() {
      assertEquals(List.of("§7• §fBuy from Rusty for ???", "§fGold Mine (1, 2, 3)", "§7• §fBuy from Ann for 5 Coins"), parse(
         "<h2>Obtaining</h2><table><tr><th>Merchant</th><th>Cost</th></tr><tr><td>Rusty</td><td>???</td></tr><tr><td>Ann</td><td>5 Coins</td></tr></table>", "X"));
      assertEquals(List.of("§fSold."), parse(
         "<h2>Obtaining</h2><p>Sold.</p><table><tr><th>Buy</th></tr><tr><td>??? coins</td></tr></table>", "X"));
   }
}
