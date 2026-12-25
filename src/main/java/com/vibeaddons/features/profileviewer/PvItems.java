package com.vibeaddons.features.profileviewer;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

/** Turns Hypixel's base64 item data (gzipped 1.8 NBT) into stacks with their SkyBlock names and lore. */
public final class PvItems {
   private static final Map<Integer, Item> OLD = Map.ofEntries(
      Map.entry(397, Items.PLAYER_HEAD), Map.entry(144, Items.PLAYER_HEAD),
      Map.entry(298, Items.LEATHER_HELMET), Map.entry(299, Items.LEATHER_CHESTPLATE), Map.entry(300, Items.LEATHER_LEGGINGS), Map.entry(301, Items.LEATHER_BOOTS),
      Map.entry(302, Items.CHAINMAIL_HELMET), Map.entry(303, Items.CHAINMAIL_CHESTPLATE), Map.entry(304, Items.CHAINMAIL_LEGGINGS), Map.entry(305, Items.CHAINMAIL_BOOTS),
      Map.entry(306, Items.IRON_HELMET), Map.entry(307, Items.IRON_CHESTPLATE), Map.entry(308, Items.IRON_LEGGINGS), Map.entry(309, Items.IRON_BOOTS),
      Map.entry(310, Items.DIAMOND_HELMET), Map.entry(311, Items.DIAMOND_CHESTPLATE), Map.entry(312, Items.DIAMOND_LEGGINGS), Map.entry(313, Items.DIAMOND_BOOTS),
      Map.entry(314, Items.GOLDEN_HELMET), Map.entry(315, Items.GOLDEN_CHESTPLATE), Map.entry(316, Items.GOLDEN_LEGGINGS), Map.entry(317, Items.GOLDEN_BOOTS),
      Map.entry(267, Items.IRON_SWORD), Map.entry(268, Items.WOODEN_SWORD), Map.entry(272, Items.STONE_SWORD), Map.entry(276, Items.DIAMOND_SWORD), Map.entry(283, Items.GOLDEN_SWORD),
      Map.entry(256, Items.IRON_SHOVEL), Map.entry(257, Items.IRON_PICKAXE), Map.entry(258, Items.IRON_AXE), Map.entry(269, Items.WOODEN_SHOVEL), Map.entry(270, Items.WOODEN_PICKAXE),
      Map.entry(271, Items.WOODEN_AXE), Map.entry(273, Items.STONE_SHOVEL), Map.entry(274, Items.STONE_PICKAXE), Map.entry(275, Items.STONE_AXE), Map.entry(277, Items.DIAMOND_SHOVEL),
      Map.entry(278, Items.DIAMOND_PICKAXE), Map.entry(279, Items.DIAMOND_AXE), Map.entry(284, Items.GOLDEN_SHOVEL), Map.entry(285, Items.GOLDEN_PICKAXE), Map.entry(286, Items.GOLDEN_AXE),
      Map.entry(290, Items.WOODEN_HOE), Map.entry(291, Items.STONE_HOE), Map.entry(292, Items.IRON_HOE), Map.entry(293, Items.DIAMOND_HOE), Map.entry(294, Items.GOLDEN_HOE),
      Map.entry(261, Items.BOW), Map.entry(262, Items.ARROW), Map.entry(346, Items.FISHING_ROD), Map.entry(369, Items.BLAZE_ROD), Map.entry(280, Items.STICK),
      Map.entry(288, Items.FEATHER), Map.entry(399, Items.NETHER_STAR), Map.entry(341, Items.SLIME_BALL), Map.entry(264, Items.DIAMOND), Map.entry(388, Items.EMERALD),
      Map.entry(377, Items.BLAZE_POWDER), Map.entry(368, Items.ENDER_PEARL), Map.entry(381, Items.ENDER_EYE), Map.entry(339, Items.PAPER), Map.entry(340, Items.BOOK),
      Map.entry(403, Items.ENCHANTED_BOOK), Map.entry(263, Items.COAL), Map.entry(265, Items.IRON_INGOT), Map.entry(266, Items.GOLD_INGOT), Map.entry(331, Items.REDSTONE),
      Map.entry(371, Items.GOLD_NUGGET), Map.entry(166, Items.BARRIER), Map.entry(160, Items.GLASS_PANE), Map.entry(384, Items.PAPER),
      Map.entry(373, Items.POTION), Map.entry(287, Items.STRING), Map.entry(352, Items.BONE), Map.entry(334, Items.LEATHER), Map.entry(359, Items.SHEARS),
      Map.entry(375, Items.SPIDER_EYE), Map.entry(409, Items.PRISMARINE_SHARD), Map.entry(410, Items.PRISMARINE_CRYSTALS), Map.entry(351, Items.INK_SAC),
      Map.entry(345, Items.COMPASS), Map.entry(347, Items.CLOCK), Map.entry(54, Items.CHEST), Map.entry(130, Items.ENDER_CHEST), Map.entry(116, Items.ENCHANTING_TABLE),
      Map.entry(322, Items.GOLDEN_APPLE), Map.entry(260, Items.APPLE), Map.entry(296, Items.WHEAT), Map.entry(338, Items.SUGAR_CANE), Map.entry(86, Items.PUMPKIN),
      Map.entry(103, Items.MELON), Map.entry(391, Items.CARROT), Map.entry(392, Items.POTATO), Map.entry(372, Items.NETHER_WART), Map.entry(349, Items.COD),
      Map.entry(406, Items.QUARTZ), Map.entry(378, Items.MAGMA_CREAM), Map.entry(370, Items.GHAST_TEAR), Map.entry(289, Items.GUNPOWDER), Map.entry(46, Items.TNT),
      Map.entry(2, Items.GRASS_BLOCK), Map.entry(1, Items.STONE), Map.entry(4, Items.COBBLESTONE), Map.entry(17, Items.OAK_LOG), Map.entry(49, Items.OBSIDIAN),
      Map.entry(57, Items.DIAMOND_BLOCK), Map.entry(41, Items.GOLD_BLOCK), Map.entry(42, Items.IRON_BLOCK), Map.entry(133, Items.EMERALD_BLOCK), Map.entry(152, Items.REDSTONE_BLOCK),
      Map.entry(138, Items.BEACON), Map.entry(122, Items.DRAGON_EGG), Map.entry(325, Items.BUCKET), Map.entry(326, Items.WATER_BUCKET), Map.entry(327, Items.LAVA_BUCKET),
      Map.entry(398, Items.CARROT_ON_A_STICK), Map.entry(420, Items.LEAD), Map.entry(421, Items.NAME_TAG), Map.entry(329, Items.SADDLE), Map.entry(354, Items.CAKE),
      Map.entry(357, Items.COOKIE), Map.entry(395, Items.MAP), Map.entry(358, Items.FILLED_MAP), Map.entry(386, Items.WRITABLE_BOOK), Map.entry(387, Items.WRITTEN_BOOK));

   private PvItems() {
   }

   /** The raw items, one per slot (empty tags for empty slots). Safe on any thread. */
   static List<CompoundTag> tags(String b64) {
      if (b64 == null || b64.isEmpty()) {
         return List.of();
      }
      List<CompoundTag> out = new ArrayList<>();
      try {
         ListTag list = NbtIo.readCompressed(new ByteArrayInputStream(Base64.getDecoder().decode(b64)), NbtAccounter.unlimitedHeap()).getListOrEmpty("i");
         for (int i = 0; i < list.size(); i++) {
            out.add(list.get(i) instanceof CompoundTag c ? c : new CompoundTag());
         }
      } catch (Exception ignored) {
      }
      return out;
   }

   static List<ItemStack> stacks(List<CompoundTag> tags) {
      List<ItemStack> out = new ArrayList<>(tags.size());
      for (CompoundTag c : tags) {
         ItemStack s;
         try {
            s = stack(c);
         } catch (Exception e) {
            s = ItemStack.EMPTY;
         }
         out.add(s);
      }
      return out;
   }

   /** One entry per slot; empty slots are ItemStack.EMPTY. */
   public static List<ItemStack> decode(String b64) {
      return stacks(tags(b64));
   }

   private static CompoundTag display0(CompoundTag tag) {
      return tag.getCompoundOrEmpty("display");
   }

   private static ItemStack stack(CompoundTag c) {
      if (c.isEmpty() || !c.contains("id")) {
         return ItemStack.EMPTY;
      }
      int id = c.getShortOr("id", (short) 0);
      Item item = OLD.getOrDefault(id, Items.PAPER);
      CompoundTag tag = c.getCompoundOrEmpty("tag");
      CompoundTag extra = tag.getCompoundOrEmpty("ExtraAttributes");
      String sbId = extra.getStringOr("id", "");
      int count = Math.max(1, c.getByteOr("Count", (byte) 1));
      // Use the SkyBlock item's own look (model, head texture) from the item repo when we know it.
      com.vibeaddons.features.itemlist.ItemRepo.Entry repo = sbId.isEmpty() ? null : com.vibeaddons.features.itemlist.ItemRepo.get(sbId);
      ItemStack s;
      if (repo != null) {
         s = repo.stack().copyWithCount(count);
         item = s.getItem();
      } else {
         s = new ItemStack(item, count);
      }
      net.minecraft.resources.Identifier packModel = PvModels.find(sbId);
      if (packModel != null) {
         s.set(DataComponents.ITEM_MODEL, packModel);
      }
      if (!extra.isEmpty()) {
         s.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(extra.copy()));
      }
      int color = display0(tag).getIntOr("color", -1);
      if (color >= 0) {
         s.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(color));
      }
      CompoundTag display = tag.getCompoundOrEmpty("display");
      String name = display.getStringOr("Name", "");
      if (!name.isEmpty()) {
         s.set(DataComponents.CUSTOM_NAME, Component.literal("§r" + name));
      }
      ListTag lore = display.getListOrEmpty("Lore");
      if (!lore.isEmpty()) {
         List<Component> lines = new ArrayList<>();
         for (int i = 0; i < lore.size(); i++) {
            Tag t = lore.get(i);
            lines.add(Component.literal("§r" + t.asString().orElse("")));
         }
         s.set(DataComponents.LORE, new ItemLore(lines));
      }
      if (item == Items.PLAYER_HEAD) {
         ListTag tex = tag.getCompoundOrEmpty("SkullOwner").getCompoundOrEmpty("Properties").getListOrEmpty("textures");
         if (!tex.isEmpty() && tex.get(0) instanceof CompoundTag t0) {
            String v = t0.getStringOr("Value", "");
            if (!v.isEmpty()) {
               try {
                  s.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(
                     UUID.nameUUIDFromBytes(v.getBytes(StandardCharsets.UTF_8)), "VibePv",
                     new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", v))))));
               } catch (Exception ignored) {
               }
            }
         }
      }
      // SkyBlock lore already lists the stats, vanilla's "When in Main Hand" lines are wrong.
      s.set(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
      if (tag.getCompoundOrEmpty("ench").size() > 0 || tag.contains("ench")) {
         s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
      }
      return s;
   }
}
