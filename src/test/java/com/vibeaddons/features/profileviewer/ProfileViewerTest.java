package com.vibeaddons.features.profileviewer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

class ProfileViewerTest {
   private static PvData data(String json) {
      return PvData.parse(JsonParser.parseString(json).getAsJsonObject(), "Steve", "aa");
   }

   @Test
   void readsOwnLevels() {
      PvData d = data("{\"profiles\":[{\"profile_id\":\"1\",\"cute_name\":\"Kiwi\",\"members\":{\"aa\":{\"slayer\":{\"slayer_bosses\":{\"zombie\":{\"xp\":5000}}},"
         + "\"mining_core\":{\"experience\":12000}}}},{\"profile_id\":\"2\",\"cute_name\":\"Pear\",\"members\":{\"aa\":{}}}]}");
      java.util.Map<String, Integer> l = OwnLevels.levels(d.profiles().get(0));
      assertEquals(5, l.get("Zombie Slayer"));
      assertEquals(0, l.get("Spider Slayer"));
      assertEquals(3, l.get("Heart of the Mountain"));
      assertEquals(java.util.Map.of(), OwnLevels.levels(d.profiles().get(1)));
   }

   @Test
   void readsHypixelProfiles() {
      PvData d = data("{\"profiles\":["
         + "{\"profile_id\":\"1\",\"cute_name\":\"Kiwi\",\"selected\":false,\"game_mode\":\"ironman\",\"members\":{\"aa\":{\"x\":3}}},"
         + "{\"profile_id\":\"2\",\"cute_name\":\"Mango\",\"selected\":true,\"banking\":{\"balance\":12.5},\"members\":{\"aa\":{\"x\":{\"y\":1}},\"bb\":{}}},"
         + "{\"cute_name\":\"Pear\",\"selected\":false,\"members\":{\"bb\":{}}}]}");
      assertEquals(2, d.profiles().size());
      PvProfile kiwi = d.profiles().get(0), mango = d.profiles().get(1);
      assertEquals("ironman", kiwi.mode);
      assertEquals(-1, kiwi.bank);
      assertEquals("normal", mango.mode);
      assertEquals(2, mango.members);
      assertEquals(12.5, mango.bank);
      assertEquals(1, mango.num("x.y"));
      assertEquals(0, mango.num("x.y.z"));
      assertEquals(0, mango.num("missing.path"));
      assertEquals(1, d.index(""));
      assertEquals(0, d.index("1"));
   }

   @Test
   void noProfiles() {
      assertTrue(data("{\"success\":true,\"profiles\":null}").profiles().isEmpty());
   }

   @Test
   void gardenLevels() {
      assertEquals(15, PvLevels.level(60120, PvLevels.GARDEN, PvLevels.GARDEN.length, 0));
      assertEquals(1, (int) PvLevels.level(69, PvLevels.GARDEN, PvLevels.GARDEN.length, 0));
   }

   private static int petLevel(String type, String tier, String held, double xp) {
      return PvProfile.petLevel(JsonParser.parseString("{\"type\":\"" + type + "\",\"tier\":\"" + tier + "\",\"heldItem\":" + (held == null ? "null" : "\"" + held + "\"")
         + ",\"exp\":" + xp + "}").getAsJsonObject());
   }

   private static String pack(CompoundTag root) {
      try {
         ByteArrayOutputStream out = new ByteArrayOutputStream();
         NbtIo.writeCompressed(root, out);
         return Base64.getEncoder().encodeToString(out.toByteArray());
      } catch (java.io.IOException e) {
         throw new java.io.UncheckedIOException(e);
      }
   }

   private static CompoundTag extra(String id) {
      CompoundTag extra = new CompoundTag();
      extra.putString("id", id);
      return extra;
   }

   /** {"type":0,"data":"..."} holding one item, the way Hypixel packs it. */
   private static String item(String id) {
      CompoundTag tag = new CompoundTag(), item = new CompoundTag(), root = new CompoundTag();
      tag.put("ExtraAttributes", extra(id));
      item.putShort("id", (short) 299);
      item.put("tag", tag);
      ListTag list = new ListTag();
      list.add(item);
      root.put("i", list);
      return "{\"type\":0,\"data\":\"" + pack(root) + "\"}";
   }

   private static String id(CompoundTag item) {
      return item.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes").getStringOr("id", "");
   }

   private static PvProfile profile(String member) {
      return data("{\"profiles\":[{\"profile_id\":\"1\",\"selected\":true,\"members\":{\"aa\":{" + member + "}}}]}").profiles().get(0);
   }

   @Test
   void wardrobeSets() {
      String member = "{\"loadout\":{\"armor\":{\"1\":{\"HELMET\":" + item("A") + ",\"BOOTS\":" + item("B") + "},\"11\":{\"CHESTPLATE\":" + item("C") + "},\"12\":{}},"
         + "\"equipment\":{\"2\":{\"EQUIPMENT_SLOT_4\":" + item("D") + ",\"EQUIPMENT_SLOT_1\":{\"data\":\"\"}}}}}";
      List<CompoundTag> armor = PvTags.loadout(JsonParser.parseString(member).getAsJsonObject(), "armor");
      // Two pages of nine columns, one set per column: helmet, chestplate, leggings, boots.
      assertEquals(72, armor.size());
      assertEquals("A", id(armor.get(0)));
      assertEquals("B", id(armor.get(27)));
      assertEquals("C", id(armor.get(36 + 9 + 1)));
      assertEquals(3, armor.stream().filter(t -> !t.isEmpty()).count());
      List<CompoundTag> equipment = PvTags.loadout(JsonParser.parseString(member).getAsJsonObject(), "equipment");
      assertEquals(36, equipment.size());
      assertEquals("D", id(equipment.get(27 + 1)));
      assertTrue(PvTags.loadout(new com.google.gson.JsonObject(), "armor").isEmpty());
   }

   @Test
   void wardrobeIsCounted() {
      PvProfile now = profile("\"loadout\":{\"armor\":{\"1\":{\"HELMET\":" + item("A") + "}}}");
      assertEquals(List.of("loadout.armor", "loadout.equipment"), now.boxes("Wardrobe").stream().map(PvProfile.Box::path).toList());
      assertEquals(List.of("Wardrobe", "Equipment"), now.boxes("Wardrobe").stream().map(PvProfile.Box::category).toList());
      // Profiles nobody has opened since the change can still have the old one.
      assertEquals("inventory.wardrobe_contents.data", profile("\"inventory\":{}").boxes("Wardrobe").get(0).path());
   }

   @Test
   void backpackItemsCountButHaveNoPage() {
      PvProfile p = profile("\"inventory\":{\"backpack_contents\":{\"2\":" + item("A") + "},\"backpack_icons\":{\"2\":" + item("JUMBO_BACKPACK") + "}}");
      assertEquals(1, p.boxes("Backpacks").size());
      List<PvProfile.Box> icons = p.allBoxes().stream().filter(b -> b.path().contains("backpack_icons")).toList();
      assertEquals(1, icons.size());
      assertEquals("Backpacks", icons.get(0).category());
      assertEquals("Backpack 3", icons.get(0).where());
      assertEquals("JUMBO_BACKPACK", id(p.tags(icons.get(0).path()).get(0)));
   }

   @Test
   void museumLeavesOutBorrowedItems() {
      PvProfile p = profile("");
      p.museumAnswer(JsonParser.parseString("{\"members\":{\"aa\":{\"value\":5,\"items\":{\"X\":{\"items\":" + item("DONATED") + "},\"Y\":{\"borrowing\":true,\"items\":" + item("BORROWED")
         + "}},\"special\":[{\"items\":" + item("SPECIAL") + "}]},\"bb\":{}}}").getAsJsonObject());
      assertEquals(List.of("DONATED", "SPECIAL"), p.tags("museum.0").stream().map(ProfileViewerTest::id).toList());
      assertEquals(List.of("BORROWED"), p.tags("museum.borrowed").stream().map(ProfileViewerTest::id).toList());
      assertEquals(5, PvProfile.num(p.museum(), "value"));
      PvProfile off = profile("");
      off.museumAnswer(null);
      assertTrue(off.museum().isEmpty());
   }

   @Test
   void toolkits() {
      String kit = "{\"IS_UNLOCKED\":true,\"HOES\":{\"0\":{\"data\":\"" + pack(extra("USED")) + "\"},\"1\":{\"data\":\"" + pack(extra("STORED")) + "\"}},"
         + "\"AXES\":[{\"data\":\"" + pack(extra("AXE")) + "\"},null],\"IN_USE\":{\"HOES\":{\"0\":true,\"1\":false}}}";
      assertEquals(List.of("STORED", "AXE"), PvTags.toolkit(JsonParser.parseString(kit).getAsJsonObject()).stream().map(ProfileViewerTest::id).toList());
      assertTrue(PvTags.toolkit(JsonParser.parseString(kit.replace("\"IS_UNLOCKED\":true", "\"IS_UNLOCKED\":false")).getAsJsonObject()).isEmpty());
      PvProfile p = profile("\"foraging\":{\"hunting_toolkit\":" + kit + "}");
      assertEquals("Hunting Toolkit", p.boxes("Bags").get(4).where());
      assertEquals(2, p.tags("foraging.hunting_toolkit").size());
   }

   @Test
   void petLevels() {
      long to100 = 25_353_230, each = 1_886_700;
      for (String dragon : new String[]{"GOLDEN_DRAGON", "JADE_DRAGON", "ROSE_DRAGON"}) {
         assertEquals(200, petLevel(dragon, "LEGENDARY", "DWARF_TURTLE_SHELMET", 282_953_875));
         assertEquals(99, petLevel(dragon, "LEGENDARY", null, to100 - 1));
         assertEquals(100, petLevel(dragon, "LEGENDARY", null, to100));
         assertEquals(150, petLevel(dragon, "LEGENDARY", null, to100 + 50 * each));
         assertEquals(199, petLevel(dragon, "LEGENDARY", null, to100 + 100 * each - 1));
         assertEquals(200, petLevel(dragon, "LEGENDARY", null, to100 + 100 * each));
      }
      // Every other pet stops at 100 however much XP it has.
      assertEquals(100, petLevel("BLACK_CAT", "LEGENDARY", null, 282_953_875));
      assertEquals(1, petLevel("ROCK", "COMMON", null, 0));
   }

   @Test
   void petRarityChangesLevel() {
      // An epic pet with a Tier Boost needs legendary XP; Bingo pets always need common XP.
      assertEquals(petLevel("TIGER", "LEGENDARY", null, 10_000_000), petLevel("TIGER", "EPIC", "PET_ITEM_TIER_BOOST", 10_000_000));
      assertTrue(petLevel("TIGER", "EPIC", null, 10_000_000) > petLevel("TIGER", "LEGENDARY", null, 10_000_000));
      assertEquals(petLevel("BINGO", "COMMON", null, 1_000_000), petLevel("BINGO", "LEGENDARY", null, 1_000_000));
   }

   @Test
   void slayerLevels() {
      assertEquals(9, PvLevels.slayerLevel("zombie", 1_000_000));
      assertEquals(5, PvLevels.slayerLevel("vampire", 2400));
      assertEquals(0, PvLevels.slayerLevel("wolf", 9));
   }
}
