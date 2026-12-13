package com.vibeaddons.features.bookcombine;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ItemData;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Auto Book Combine: in the Hypixel Anvil, puts matching enchanted books (same enchant, same level) in and takes the
 * combined book out, pair after pair. Port of quoi!'s Auto Book Combine (jcnlk), GPL-3.0: see LICENSE-GPL-3.0.txt.
 */
public final class AutoBookCombine extends Feature {
   public static final AutoBookCombine INSTANCE = new AutoBookCombine();
   private static final int RESULT_SLOT = 22;

   private AbstractContainerMenu menu;
   private int[] pair;
   private int step;
   private int wait;
   private boolean combined;
   private boolean finished;

   private AutoBookCombine() {
      super("bookcombine", "Auto Book Combine", "Combines matching enchanted books in the Anvil for you", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "📖";
   }

   @Override
   public int iconColor() {
      return 0xFFB197FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable t) {
            this.reset();
         }
      });
   }

   private void reset() {
      this.menu = null;
      this.pair = null;
      this.step = 0;
      this.wait = 0;
      this.combined = false;
      this.finished = false;
   }

   private void tick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || mc.gameMode == null
         || !(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || !"Anvil".equals(s.getTitle().getString())) {
         if (this.menu != null) {
            this.reset();
         }
         return;
      }
      AbstractContainerMenu m = s.getMenu();
      if (m != this.menu) {
         this.reset();
         this.menu = m;
      }
      if (this.finished || --this.wait > 0) {
         return;
      }
      Config c = c();
      if (this.pair == null) {
         this.pair = findPair(m, mc);
         this.step = 0;
         if (this.pair == null) {
            this.finished = true;
            if (this.combined) {
               Chat.mod("§aFinished combining books!");
               if (c.closeAfter) {
                  s.onClose();
               }
               if (c.disableAfter) {
                  this.setEnabled(false);
               }
            }
            return;
         }
      }
      switch (this.step++) {
         case 0 -> {
            click(mc, m, this.pair[0], ContainerInput.QUICK_MOVE);
            this.wait = c.clickDelay;
         }
         case 1 -> {
            click(mc, m, this.pair[1], ContainerInput.QUICK_MOVE);
            this.wait = c.resultDelay;
         }
         case 2, 3 -> {
            // First click combines, the second takes the new book.
            click(mc, m, RESULT_SLOT, ContainerInput.PICKUP);
            this.wait = c.resultDelay;
            if (this.step == 4) {
               this.combined = true;
               this.pair = null;
            }
         }
         default -> this.pair = null;
      }
   }

   private static void click(Minecraft mc, AbstractContainerMenu m, int slot, ContainerInput input) {
      mc.gameMode.handleContainerInput(m.containerId, slot, 0, input, mc.player);
   }

   /** Two inventory slots (menu indices) holding books with the same single enchant and level. */
   private static int[] findPair(AbstractContainerMenu m, Minecraft mc) {
      Map<String, Integer> first = new HashMap<>();
      for (Slot slot : m.slots) {
         if (slot.container != mc.player.getInventory()) {
            continue;
         }
         String key = enchant(slot.getItem());
         if (key == null) {
            continue;
         }
         Integer prev = first.putIfAbsent(key, slot.index);
         if (prev != null) {
            return new int[]{prev, slot.index};
         }
      }
      return null;
   }

   /** "id:level" of a book with exactly one enchant that can still be combined, or null. */
   private static String enchant(ItemStack st) {
      if (st.isEmpty() || !st.is(Items.ENCHANTED_BOOK)) {
         return null;
      }
      CompoundTag e = ItemData.tag(st).getCompoundOrEmpty("enchantments");
      if (e.size() != 1) {
         return null;
      }
      String id = e.keySet().iterator().next();
      int level = e.getIntOr(id, -1);
      // Level 5 and 10 books can't go higher by combining.
      return level <= 0 || level == 5 || level == 10 ? null : id + ":" + level;
   }

   public static final class Config {
      private static Config instance;
      public int clickDelay = 4;
      public int resultDelay = 10;
      public boolean disableAfter = true;
      public boolean closeAfter = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("bookcombine", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("bookcombine", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Auto Book Combine", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Click delay", 1, 20, 1, () -> c.clickDelay, v -> c.clickDelay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Slider("Result delay", 2, 40, 1, () -> c.resultDelay, v -> c.resultDelay = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Toggle("Turn off when done", () -> c.disableAfter, v -> c.disableAfter = v));
         this.rows.add(new Toggle("Close the Anvil when done", () -> c.closeAfter, v -> c.closeAfter = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
