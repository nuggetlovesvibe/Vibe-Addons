package com.vibeaddons.features.equipment;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.features.custominventory.CustomInventory;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vibeaddons.core.util.SafeEvents;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.vibeaddons.core.util.ItemData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Equipment Display: shows your SkyBlock equipment (necklace, cloak, belt, gloves) beside your inventory. */
public final class EquipmentDisplay extends Feature {
   public static final EquipmentDisplay INSTANCE = new EquipmentDisplay();
   private static final int[] SLOTS = {10, 19, 28, 37};
   private final ItemStack[] items = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
   private static final Pattern TYPE = Pattern.compile("\\b(NECKLACE|CLOAK|BELT|GLOVES|BRACELET|GAUNTLET)\\b");
   private boolean loaded;
   private int heldSlot = -1;
   private ItemStack held = ItemStack.EMPTY;
   private long tick;
   private long useTick = -100;

   public static final class Cfg {
      public List<String> items = new ArrayList<>();
   }

   private EquipmentDisplay() {
      super("equipmentdisplay", "Equipment Display", "Shows your equipped necklace, cloak, belt and gloves next to your inventory (open /equipment once to load them)", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⛨";
   }

   private void load() {
      if (loaded) return;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) return;
      loaded = true;
      try {
         Cfg c = JsonConfig.load("equipmentdisplay", Cfg.class, Cfg::new);
         var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
         for (int i = 0; i < 4 && i < c.items.size(); i++) {
            items[i] = ItemStack.OPTIONAL_CODEC.parse(ops, JsonParser.parseString(c.items.get(i))).result().orElse(ItemStack.EMPTY);
            if (isPlaceholder(items[i])) items[i] = ItemStack.EMPTY; // drops the menu button older versions saved
         }
      } catch (Throwable ignored) {
      }
   }

   private void save() {
      try {
         Minecraft mc = Minecraft.getInstance();
         var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
         Cfg c = new Cfg();
         for (ItemStack st : items) {
            c.items.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, st).result().map(Object::toString).orElse("{}"));
         }
         JsonConfig.save("equipmentdisplay", c);
      } catch (Throwable ignored) {
      }
   }

   @Override
   public void init() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
         if (screen instanceof InventoryScreen inv) {
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
               if (!this.isEnabled()) return;
               load();
               int x = inv.leftPos - 24;
               int y = inv.topPos + 6;
               boolean clear = CustomInventory.transparent(inv);
               if (clear) {
                  CustomInventory.outlineWindow(g, x, y, 22, 4 * 18 + 4);
               } else {
                  Theme.panel(g, x, y, 22, 4 * 18 + 4);
               }
               ItemStack hover = null;
               for (int i = 0; i < 4; i++) {
                  int sx = x + 3, sy = y + 2 + i * 18;
                  if (clear) {
                     CustomInventory.outlineSlot(g, sx - 1, sy - 1);
                  } else {
                     g.fill(sx, sy, sx + 16, sy + 16, 0x55000000);
                  }
                  if (!items[i].isEmpty()) {
                     g.item(items[i], sx, sy);
                     if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) hover = items[i];
                  }
               }
               if (hover != null) {
                  List<ClientTooltipComponent> lines = new ArrayList<>();
                  for (Component line : net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), hover)) {
                     lines.add(ClientTooltipComponent.create(line.getVisualOrderText()));
                  }
                  g.nextStratum();
                  com.vibeaddons.core.util.Compat.tooltip(g, mc.font, lines, mx, my, DefaultTooltipPositioner.INSTANCE, null);
               }
            });
            return;
         }
         // Learn the equipment from Hypixel's "Stats & Equipment" menu (column 1) or the "Equipment Sets" menu (the equipped set's column).
         String title = cs.getTitle().getString();
         boolean sets = title.contains("Equipment Sets");
         if (!sets && !title.contains("Equipment")) return;
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
            if (!this.isEnabled()) return;
            var slots = cs.getMenu().slots;
            if (slots.size() < 45) return;
            int[] idx;
            if (sets) {
               int col = -1;
               for (int i = 36; i < 45; i++) {
                  if ("lime_dye".equals(BuiltInRegistries.ITEM.getKey(slots.get(i).getItem().getItem()).getPath())) col = i % 9;
               }
               if (col < 0) return;
               idx = new int[]{col, 9 + col, 18 + col, 27 + col};
            } else {
               idx = SLOTS;
            }
            load();
            boolean changed = false;
            for (int i = 0; i < 4; i++) {
               ItemStack st = slots.get(idx[i]).getItem();
               if (isPlaceholder(st)) st = ItemStack.EMPTY;
               changed |= set(i, st);
            }
            if (changed) save();
         });
      });
      // Right-click equipping from the hotbar: the held equipment piece is swapped with the old one (or nothing).
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         LocalPlayer p = mc.player;
         if (p == null || !this.isEnabled()) {
            heldSlot = -1;
            return;
         }
         tick++;
         if (mc.options.keyUse.isDown()) useTick = tick;
         int slot = p.getInventory().getSelectedSlot();
         ItemStack now = p.getMainHandItem();
         if (slot == heldSlot && tick - useTick <= 20 && !ItemStack.matches(now, held)) {
            int t = type(held);
            if (t >= 0 && (now.isEmpty() || type(now) == t)) {
               load();
               if (set(t, held)) save();
            }
         }
         heldSlot = slot;
         held = now.copy();
      });
   }

   private boolean set(int i, ItemStack st) {
      if (ItemStack.matches(st, items[i])) return false;
      items[i] = st.copy();
      return true;
   }

   /** Hypixel fills empty equipment slots with panes/dyes named "Empty ..." or "Slot ...". */
   private static boolean isPlaceholder(ItemStack st) {
      if (st.isEmpty()) return true;
      String name = ChatFormatting.stripFormatting(st.getHoverName().getString()).trim().toLowerCase(Locale.ROOT);
      return name.startsWith("empty") || name.startsWith("slot ") || type(st) < 0;
   }

   /** Equipment slot (0 necklace, 1 cloak, 2 belt, 3 gloves/bracelet/gauntlet) from the rarity line, or -1. */
   private static int type(ItemStack st) {
      if (st.isEmpty()) return -1;
      List<String> lore = ItemData.lore(st);
      for (int i = lore.size() - 1; i >= Math.max(0, lore.size() - 3); i--) {
         Matcher m = TYPE.matcher(ChatFormatting.stripFormatting(lore.get(i)));
         if (m.find()) {
            return switch (m.group(1)) {
               case "NECKLACE" -> 0;
               case "CLOAK" -> 1;
               case "BELT" -> 2;
               default -> 3;
            };
         }
      }
      return -1;
   }
}

