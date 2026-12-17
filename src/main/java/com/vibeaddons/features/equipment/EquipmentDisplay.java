package com.vibeaddons.features.equipment;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Theme;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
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
   private boolean loaded;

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
               Theme.panel(g, x, y, 22, 4 * 18 + 4);
               ItemStack hover = null;
               for (int i = 0; i < 4; i++) {
                  int sx = x + 3, sy = y + 2 + i * 18;
                  g.fill(sx, sy, sx + 16, sy + 16, 0x55000000);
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
         // Learn the equipment from Hypixel's "Your Equipment and Stats" menu.
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
            if (!this.isEnabled() || !cs.getTitle().getString().contains("Equipment")) return;
            var slots = cs.getMenu().slots;
            if (slots.size() <= 37) return;
            load();
            boolean changed = false;
            for (int i = 0; i < 4; i++) {
               ItemStack st = slots.get(SLOTS[i]).getItem();
               // Empty equipment slots are glass panes on Hypixel.
               if (!st.isEmpty() && st.getHoverName().getString().contains("Empty")) st = ItemStack.EMPTY;
               if (!ItemStack.matches(st, items[i])) {
                  items[i] = st.copy();
                  changed = true;
               }
            }
            if (changed) save();
         });
      });
   }
}
