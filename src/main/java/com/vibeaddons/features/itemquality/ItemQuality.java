package com.vibeaddons.features.itemquality;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Skyblock;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Item Quality: adds a dungeon drop's stat boost (baseStatBoostPercentage, 0-50) and the floor it dropped on (item_tier)
 * to the bottom of its tooltip.
 */
public final class ItemQuality extends Feature {
   public static final ItemQuality INSTANCE = new ItemQuality();
   private static final int MAX_BOOST = 50;

   private ItemQuality() {
      super("itemquality", "Item Quality", "Dungeon drops: shows the item's quality (stat boost out of 50) and the floor it dropped on at the bottom of its lore", Category.DUNGEONS, true);
   }

   @Override
   public String icon() {
      return "✪";
   }

   @Override
   public void init() {
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (!this.isEnabled() || !Skyblock.inSkyblock()) return;
         try {
            append(stack, lines);
         } catch (Throwable ignored) {
         }
      });
   }

   private static void append(ItemStack stack, List<Component> lines) {
      if (stack == null || stack.isEmpty()) return;
      CustomData data = stack.get(DataComponents.CUSTOM_DATA);
      if (data == null) return;
      CompoundTag tag = data.tag;
      int boost = tag.getIntOr("baseStatBoostPercentage", -1);
      int tier = tag.getIntOr("item_tier", -1);
      if (boost < 0 && tier < 0) return;
      lines.add(Component.empty());
      if (boost >= 0) {
         lines.add(Component.literal("§7Item Quality: " + qualityColor(boost) + boost + "§8/" + MAX_BOOST
               + (boost >= MAX_BOOST ? " §6§lPERFECT" : "")));
      }
      if (tier >= 0) lines.add(Component.literal("§7Dropped On: §c" + floorName(tier)));
   }

   private static String qualityColor(int boost) {
      if (boost >= MAX_BOOST) return "§6";
      if (boost >= 40) return "§a";
      if (boost >= 25) return "§e";
      return "§c";
   }

   /** item_tier: 0 = Entrance, 1-7 = Floor 1-7; higher values come from Master Mode. */
   private static String floorName(int tier) {
      if (tier == 0) return "Entrance";
      if (tier <= 7) return "Floor " + tier;
      return "Master Mode (tier " + tier + ")";
   }
}
