package com.vibeaddons.features.partyfinder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.vibeaddons.core.util.PartyTracker;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PartyFinderTest {
   private static final String UUID = "00000000000000000000000000000001";

   @Test
   void readsAParty() {
      FinderParty p = FinderParty.parse("[MVP+] Steve's Party", List.of("Dungeon: Master Mode The Catacombs", "Floor: Floor VII", "",
         "Note: sub 5 only, bring", "term and hype", "", "Class Level Required: 40", "Dungeon Level Required: 45", "", "Members:",
         " Steve: Mage (50)", " Alex: Archer (46)", " Empty", "", "Click to join!"));
      assertEquals("Steve", p.leader());
      assertEquals("M7", FinderParty.floorName(p.floor(), p.master()));
      assertEquals("sub 5 only, bring term and hype", p.note());
      assertEquals(40, p.classReq());
      assertEquals(45, p.cataReq());
      assertEquals(2, p.members().size());
      assertTrue(p.needs("Tank"));
      assertFalse(p.needs("Mage"));
      assertTrue(p.joinable(0));
      assertFalse(p.joinable(44));
   }

   @Test
   void noteEndsAtTheRequirements() {
      FinderParty p = FinderParty.parse("Steve's Party", List.of("Dungeon: MM The Catacombs", "Floor: Floor V", "", "Note: s+ iron", "man",
         "Class Level Required: 20", "Dungeon Level Required: 17", "", "Members:", " Steve: Mage (22)"));
      assertEquals("M5", FinderParty.floorName(p.floor(), p.master()));
      assertEquals("s+ iron man", p.note());
      assertEquals(20, p.classReq());
      assertEquals(17, p.cataReq());
      assertEquals(1, p.members().size());
   }

   @Test
   void ignoresOtherHeads() {
      assertNull(FinderParty.parse("Next Page", List.of("Page 2")));
   }

   @Test
   void floors() {
      assertEquals(0, FinderParty.floor("Entrance"));
      assertEquals(4, FinderParty.floor(" Floor IV"));
      assertEquals(7, FinderParty.floor("Floor 7"));
      assertEquals(-1, FinderParty.floor("Any"));
   }

   private static FinderParty party(String leader, String... names) {
      return new FinderParty(leader, 7, false, "note", 0, 35, java.util.Arrays.stream(names).map(n -> new FinderParty.Member(n, "Mage", 30)).toList(), false);
   }

   @Test
   void dropsLeaversFromYourParty() {
      FinderParty old = party("Panther", "Panther", "Ace", "Me", "Thee");
      FinderParty other = party("Panther2", "Panther2", "Bob");
      // Leader left, Hypixel still lists only the old party.
      List<FinderParty> r = FinderParty.withoutLeavers(List.of(other, old), "Me", "Ace", Set.of("Panther"));
      assertEquals(List.of(other, party("Ace", "Ace", "Me", "Thee")), r);
      // Relisted under the new leader too: the old card goes.
      FinderParty relisted = party("Ace", "Ace", "Me", "Thee");
      r = FinderParty.withoutLeavers(List.of(relisted, old), "Me", "Ace", Set.of("Panther"));
      assertEquals(relisted, r.get(0));
      assertNull(r.get(1));
      // You left: off the card, and your own old listing goes.
      r = FinderParty.withoutLeavers(List.of(old, party("Me", "Me", "Bob")), "Me", null, Set.of("Me"));
      assertEquals(party("Panther", "Panther", "Ace", "Thee"), r.get(0));
      assertNull(r.get(1));
      // The leaver's new party is not yours to change.
      FinderParty fresh = party("Panther", "Panther", "Zed");
      assertEquals(List.of(fresh), FinderParty.withoutLeavers(List.of(fresh), "Me", "Ace", Set.of("Panther")));
   }

   @Test
   void tracksWhoLeft() {
      PartyTracker.onChat("[MVP+] Panther joined the party.");
      PartyTracker.onChat("Ace joined the party.");
      PartyTracker.onChat("-----\nThe party was transferred to Ace because [MVP+] Panther left\n-----");
      assertEquals(Set.of("Panther"), PartyTracker.GONE);
      assertEquals("Ace", PartyTracker.leader);
      PartyTracker.onChat("Panther joined the party.");
      assertTrue(PartyTracker.GONE.isEmpty());
   }

   @Test
   void groupIsNotFullOnceSomeoneLeaves() {
      PartyTracker.onChat("Ace joined the party.");
      PartyTracker.onChat("Bob joined the party.");
      PartyQueue.onLine("Party Finder > Your dungeon group is full! Click here to warp to the dungeon!");
      assertTrue(PartyQueue.saidFull());
      PartyTracker.onChat("[MVP+] Bob has left the party.");
      assertFalse(PartyQueue.saidFull());
      PartyQueue.onLine("Party Finder > Your dungeon group is full! Click here to warp to the dungeon!");
      assertTrue(PartyQueue.saidFull());
   }

   @Test
   void partyEndsWhenYouLeave() {
      PartyTracker.onChat("Ace joined the party.");
      PartyTracker.onChat("You left the party.");
      // Hypixel sends this right after, also to the one who left.
      PartyTracker.onChat("The party was transferred to [MVP++] Ace because [MVP+] Me left");
      assertFalse(PartyTracker.inParty);
      assertTrue(PartyTracker.MEMBERS.isEmpty());
      for (String none : List.of("You are not in a party.", "You are not currently in a party.", "You are not in a party right now.")) {
         PartyTracker.onChat("Ace joined the party.");
         assertTrue(PartyTracker.inParty);
         PartyTracker.onChat(none);
         assertFalse(PartyTracker.inParty, none);
      }
   }

   @Test
   void partyListDropsMissedLeavers() {
      PartyTracker.onChat("Ace joined the party.");
      PartyTracker.onChat("Bob joined the party.");
      PartyTracker.onChat("Party Members (2)");
      PartyTracker.onChat("Party Leader: [MVP+] Ace ●");
      PartyTracker.onChat("Party Members: [VIP] Cid ● ");
      assertEquals(Set.of("Ace", "Cid"), Set.copyOf(PartyTracker.MEMBERS));
      PartyTracker.onChat("You left the party.");
   }

   @Test
   void readsYourCatacombsLevel() {
      assertEquals(37, SelfLevels.catacombs(" Catacombs 37: 45.2%"));
      assertEquals(38, SelfLevels.catacombs("The Catacombs XXXVIII"));
      assertEquals(50, SelfLevels.catacombs("Catacombs L ✯"));
      assertEquals(0, SelfLevels.catacombs("The Catacombs - Floor VII"));
      assertEquals(0, SelfLevels.catacombs("The Catacombs (F7)"));
      assertEquals(0, SelfLevels.catacombs("Catacombs Gate"));
   }

   private static PlayerStats stats(String extra) {
      return PlayerStats.parse(JsonParser.parseString("{\"profiles\":["
         + "{\"selected\":false,\"members\":{\"" + UUID + "\":{\"dungeons\":{\"secrets\":1}}}},"
         + "{\"selected\":true,\"members\":{\"" + UUID + "\":{\"dungeons\":{\"secrets\":30000,\"dungeon_types\":{"
         + "\"catacombs\":{\"experience\":569809640,\"tier_completions\":{\"7\":100.0}},"
         + "\"master_catacombs\":{\"tier_completions\":{\"7\":200},\"fastest_time_s_plus\":{\"7\":301000}}}}" + extra + "}}}]}").getAsJsonObject(), UUID);
   }

   @Test
   void readsTheSelectedProfile() {
      PlayerStats s = stats(",\"accessory_bag_storage\":{\"highest_magical_power\":1200}");
      assertEquals(30000, s.secrets());
      assertEquals(300, s.runs());
      assertEquals(50.0, s.cata(), 0.01);
      assertEquals(1200, s.magicalPower());
      assertEquals("5:01", PlayerStats.time(s.sPlusOn(7, true)));
      assertEquals(0, s.sPlusOn(7, false));
      assertFalse(s.inventoryApi());
      assertNull(PlayerStats.parse(JsonParser.parseString("{\"success\":true,\"profiles\":null}").getAsJsonObject(), UUID));
   }

   @Test
   void readsTheSelectedClass() {
      assertEquals("", stats("").className());
      PlayerStats s = PlayerStats.parse(JsonParser.parseString("{\"profiles\":[{\"selected\":true,\"members\":{\"" + UUID
         + "\":{\"dungeons\":{\"selected_dungeon_class\":\"archer\"}}}}]}").getAsJsonObject(), UUID);
      assertEquals("Archer", s.className());
   }

   @Test
   void requirements() {
      PartyRequirements.Req q = new PartyRequirements.Req();
      assertTrue(PartyRequirements.failures(q, 7, true, stats(""), true).isEmpty());
      q.sPlusSeconds = 301;
      q.secretsK = 30;
      q.cata = 50;
      q.magicalPower = 1300;
      // Unknown magical power is never a reason to kick.
      assertTrue(PartyRequirements.failures(q, 7, true, stats(""), false).isEmpty());
      q.sPlusSeconds = 300;
      q.secretsK = 31;
      assertEquals(List.of("S+ 5:01/5:00", "secrets 30.0k/31k", "MP 1200/1300"),
         PartyRequirements.failures(q, 7, true, stats(",\"accessory_bag_storage\":{\"highest_magical_power\":1200}"), false));
      assertEquals("no F7 S+", PartyRequirements.failures(q, 7, false, stats(""), false).get(0));
   }

   @Test
   void itemRequirements() {
      PartyRequirements.Req q = new PartyRequirements.Req();
      q.items = "Hyperion|Valkyrie, Terminator";
      assertTrue(PartyRequirements.failures(q, 7, true, stats(""), false).isEmpty());
      assertEquals(List.of("inventory API off"), PartyRequirements.failures(q, 7, true, stats(""), true));
      long[] none = new long[8];
      PlayerStats s = new PlayerStats(50, 50, 0, 0, 0, none, none, none, none, true, List.of(), List.of(), Set.of(PlayerStats.key("§dHeroic Valkyrie §6✪✪✪"), "BONEMERANG"), "");
      assertEquals(List.of("no Terminator"), PartyRequirements.failures(q, 7, true, s, false));
      assertEquals("NECRONS_HANDLE", PlayerStats.key("Necron's Handle"));
   }
}
