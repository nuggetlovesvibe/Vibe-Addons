// Ported from NoammAddons 1.3.7 by Noamm9 (https://github.com/Noamm9/NoammAddons), CC0-1.0.
package com.vibeaddons.features.protectitem;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Keys;
import com.vibeaddons.core.util.Skyblock;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** Protect Item: stops protected items being dropped, sold or salvaged. Toggle with /protectitem or a key. */
public final class ProtectItem extends Feature {
   public static final ProtectItem INSTANCE = new ProtectItem();
   public static KeyMapping protectKey;

   public enum Type { UUID, SKYBLOCK_ID, STARRED, RECOMBOBULATED, NONE }

   private ProtectItem() {
      super("protectitem", "Protect Item", "Stops protected items being dropped, sold or salvaged. Use /protectitem or the key", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⛨";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ProtectItemScreen(parent);
   }

   private static ProtectItemConfig c() {
      return ProtectItemConfig.get();
   }

   private static void blocked(String title) {
      if (c().notify) {
         HudMessage.show("§c" + title + " §7- §fThis item is protected!", 1500L);
      }
   }

   @Override
   public void init() {
      ProtectItemConfig.get();
      protectKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibeaddons.protectitem", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, VibeAddons.KEY_CATEGORY));

      ContainerHooks.SLOT_INPUTS.add(this::onSlotInput);
      ContainerHooks.KEYS.add((screen, e) -> this.isEnabled() && Keys.matches(protectKey, e.key(), false) && this.protectHovered(screen));
      ContainerHooks.CLICKS.add((screen, e) -> this.isEnabled() && Keys.matches(protectKey, e.button(), true) && this.protectHovered(screen));
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> drawMarker(g, slot.getItem(), slot.x, slot.y));

      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (!this.isEnabled() || lines.isEmpty()) {
            return;
         }
         Type t = type(stack);
         if (t != Type.NONE) {
            lines.add(1, Component.literal("§aItem Protected §7(" + t.name() + ")"));
         }
      });

      ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
         ClientCommands.literal("protectitem").executes(cc -> {
            if (!this.isEnabled()) {
               Chat.mod("§cEnable Protect Item in /vibe first.");
               return 0;
            }
            ItemStack held = Minecraft.getInstance().player.getMainHandItem();
            if (held.isEmpty()) {
               Chat.mod("§cYou need to be holding an item.");
               return 0;
            }
            toggle(held);
            return 1;
         })
      ));
   }

   public static Type type(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return Type.NONE;
      }
      ProtectItemConfig c = c();
      if (c.protectUuid) {
         String uuid = ItemData.uuid(stack);
         if (!uuid.isBlank() && c.uuids.contains(uuid)) {
            return Type.UUID;
         }
      }
      if (c.protectId) {
         String id = ItemData.id(stack);
         if (!id.isBlank() && c.ids.contains(id)) {
            return Type.SKYBLOCK_ID;
         }
      }
      CompoundTag tag = ItemData.tag(stack);
      if (c.protectStarred && (tag.getIntOr("upgrade_level", 0) > 0 || stack.getHoverName().getString().contains("✪"))) {
         return Type.STARRED;
      }
      if (c.protectRecombobulated && tag.getIntOr("rarity_upgrades", 0) > 0) {
         return Type.RECOMBOBULATED;
      }
      return Type.NONE;
   }

   private boolean onSlotInput(AbstractContainerScreen<?> screen, int slotId, int button, ContainerInput input) {
      if (!this.isEnabled()) {
         return false;
      }
      Minecraft mc = Minecraft.getInstance();
      AbstractContainerMenu menu = mc.player.containerMenu;
      ItemStack stack;
      if (slotId == -999) {
         stack = menu.getCarried();
      } else if (slotId >= 0 && slotId < menu.slots.size()) {
         stack = menu.slots.get(slotId).getItem();
      } else {
         return false;
      }
      if (stack.isEmpty()) {
         return false;
      }
      if (isSalvageMenu(screen, stack) && menu instanceof ChestMenu chest) {
         int size = chest.getRowCount() * 9;
         for (Slot s : menu.slots) {
            if (s.index < size && type(s.getItem()) != Type.NONE) {
               if (c().notify) {
                  HudMessage.show("§cSalvage Blocked §7- §r" + ItemData.formatted(s.getItem().getHoverName()) + " §fis protected!", 2500L);
               }
               return true;
            }
         }
         return false;
      }
      if (type(stack) == Type.NONE) {
         return false;
      }
      boolean throwing = input == ContainerInput.THROW || slotId == -999;
      boolean selling = slotId >= 0 && menu.slots.get(slotId).container == mc.player.getInventory() && isSellMenu(menu);
      if (throwing || selling) {
         blocked("Action Blocked");
         return true;
      }
      return false;
   }

   /** Called from the keyboard mixin for the drop key outside screens. Returns true to cancel. */
   public static boolean onWorldKey(KeyEvent e) {
      if (!INSTANCE.isEnabled()) {
         return false;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.gui.screen() != null || !mc.options.keyDrop.matches(e)) {
         return false;
      }
      if (Skyblock.inArea("Catacombs")) {
         return false;
      }
      if (type(mc.player.getInventory().getSelectedItem()) != Type.NONE) {
         blocked("Drop Blocked");
         return true;
      }
      return false;
   }

   private static boolean isSellMenu(AbstractContainerMenu menu) {
      int n = Math.min(54, menu.slots.size());
      for (int i = 0; i < n; i++) {
         ItemStack s = menu.slots.get(i).getItem();
         if (s.isEmpty()) {
            continue;
         }
         if (s.is(Items.HOPPER) && s.getHoverName().getString().contains("Sell Item")) {
            return true;
         }
         for (String line : ItemData.lore(s)) {
            if (line.contains("Click to buyback")) {
               return true;
            }
         }
      }
      return false;
   }

   private static boolean isSalvageMenu(Screen screen, ItemStack clicked) {
      String title = screen.getTitle().getString();
      if (!title.equals("Salvage Items") && !title.equals("Draconic Sacrifice")) {
         return false;
      }
      String name = Skyblock.strip(clicked.getHoverName().getString());
      return name.equals("Salvage Items") || name.equals("Confirm Salvage") || name.equals("Draconic Altar");
   }

   private static void drawMarker(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
      if (!INSTANCE.isEnabled() || !c().showProtected || stack.isEmpty() || type(stack) == Type.NONE) {
         return;
      }
      g.pose().pushMatrix();
      g.pose().translate(x + 1, y + 1);
      g.pose().scale(0.75F, 0.75F);
      g.text(Minecraft.getInstance().font, "§aP", 0, 0, -1, true);
      g.pose().popMatrix();
   }

   private boolean protectHovered(AbstractContainerScreen<?> screen) {
      Slot s = ContainerHooks.hovered(screen);
      if (s == null || s.getItem().isEmpty()) {
         return false;
      }
      toggle(s.getItem());
      return true;
   }

   private static void toggle(ItemStack stack) {
      ProtectItemConfig c = c();
      String label = ItemData.formatted(stack.getHoverName());
      String uuid = ItemData.uuid(stack);
      String id = ItemData.id(stack);
      java.util.Set<String> set;
      String key;
      if (!uuid.isBlank()) {
         if (!c.protectUuid) {
            HudMessage.show("§cEnable \"Protect by UUID\" to protect this item.");
            return;
         }
         set = c.uuids;
         key = uuid;
      } else if (!id.isBlank()) {
         if (!c.protectId) {
            HudMessage.show("§cEnable \"Protect by SkyBlock ID\" to protect this item.");
            return;
         }
         set = c.ids;
         key = id;
      } else {
         HudMessage.show("§cThis item has no ID or UUID to protect.");
         return;
      }
      if (set.remove(key)) {
         HudMessage.show("§cNo longer protecting §r" + label);
      } else {
         set.add(key);
         HudMessage.show("§aNow protecting §r" + label);
      }
      c.save();
   }
}
