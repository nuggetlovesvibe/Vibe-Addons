package com.vibeaddons.features.experiments;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.PacketHooks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Auto Experiment: plays Chronomatron and Ultrasequencer at the Experimentation Table by itself.
 * Port of Ionic's Auto Experiment (Copyright (c) 2025, Starred, https://github.com/skies-starred/Ionic),
 * BSD-3-Clause: see licenses/LICENSE-Ionic-BSD-3.txt.
 */
public final class AutoExperiment extends Feature {
   public static final AutoExperiment INSTANCE = new AutoExperiment();

   private Solver current;
   private int containerId = -1;
   private long lastClick;
   private long nextDelay;

   private AutoExperiment() {
      super("autoexperiment", "Auto Experiment", "Automatically does Chronomatron and Ultrasequencer for you", Category.MISC, false);
   }

   public static final class Config {
      private static Config instance;
      public int minDelay = 200;
      public int maxDelay = 250;
      public boolean autoClose = false;
      public int serums = 0;
      public boolean getMax = false;

      public static Config get() {
         if (instance == null) instance = JsonConfig.load("autoexperiment", Config.class, Config::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("autoexperiment", this);
      }
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public String icon() {
      return "\u2697";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Auto Experiment", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Header("SkyHanni's experiment solver may break this"));
            this.rows.add(new Slider("Min click delay", 100, 1000, 10, () -> c.minDelay, v -> c.minDelay = (int) v, v -> (int) v + "ms"));
            this.rows.add(new Slider("Max click delay", 100, 1000, 10, () -> c.maxDelay, v -> c.maxDelay = (int) v, v -> (int) v + "ms"));
            this.rows.add(new Toggle("Auto close", () -> c.autoClose, v -> c.autoClose = v));
            this.rows.add(new Slider("Serums applied", 0, 3, 1, () -> c.serums, v -> c.serums = (int) v, v -> String.valueOf((int) v)));
            this.rows.add(new Toggle("Get max", () -> c.getMax, v -> c.getMax = v));
         }

         @Override
         protected void save() {
            c().save();
         }
      };
   }

   @Override
   public void init() {
      Config.get();
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundOpenScreenPacket p) {
            this.open(p.getContainerId(), p.getTitle().getString().replaceAll("\u00a7.", ""));
         } else if (this.current != null && this.isEnabled()) {
            // Hooks run before the packet is applied, so read the slots as they will be once it is.
            AbstractContainerMenu menu = this.menu();
            if (menu == null) return false;
            if (packet instanceof ClientboundContainerSetSlotPacket p && p.getContainerId() == this.containerId) {
               int idx = p.getSlot();
               ItemStack item = p.getItem();
               this.current.update(i -> i == idx ? item : slot(menu, i));
            } else if (packet instanceof ClientboundContainerSetContentPacket p && p.containerId() == this.containerId) {
               List<ItemStack> items = p.items();
               this.current.update(i -> i >= 0 && i < items.size() ? items.get(i) : ItemStack.EMPTY);
            }
         }
         return false;
      });
      ContainerHooks.CLICKS.add((screen, e) -> this.current != null && this.isEnabled() && this.menu() != null);
      ClientTickEvents.START_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable t) {
            this.current = null;
         }
      });
   }

   private void open(int id, String title) {
      Solver s = title.startsWith("Chronomatron (") ? Chronomatron.INSTANCE
         : title.startsWith("Ultrasequencer (") ? Ultrasequencer.INSTANCE : null;
      this.current = s;
      this.containerId = s == null ? -1 : id;
      if (s != null) s.reset();
   }

   private AbstractContainerMenu menu() {
      Minecraft mc = Minecraft.getInstance();
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return null;
      AbstractContainerMenu m = screen.getMenu();
      return m.containerId == this.containerId ? m : null;
   }

   private static ItemStack slot(AbstractContainerMenu m, int i) {
      return i >= 0 && i < m.slots.size() ? m.slots.get(i).getItem() : ItemStack.EMPTY;
   }

   private void tick(Minecraft mc) {
      Solver solver = this.current;
      if (solver == null || !this.isEnabled() || mc.player == null || mc.gameMode == null) return;
      AbstractContainerMenu menu = this.menu();
      if (menu == null) {
         if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>)) this.current = null;
         return;
      }
      long now = System.currentTimeMillis();
      if (now - this.lastClick < this.nextDelay) return;
      Integer slot = solver.next();
      if (slot != null) {
         mc.gameMode.handleContainerInput(menu.containerId, slot, 2, ContainerInput.CLONE, mc.player);
         this.lastClick = now;
         this.nextDelay = delay();
      }
      if (!solver.close() || !slot(menu, 49).is(Items.CLOCK)) return;
      mc.player.closeContainer();
      this.current = null;
   }

   private static long delay() {
      Config c = c();
      int min = c.minDelay, max = Math.max(min, c.maxDelay);
      return ThreadLocalRandom.current().nextLong(min, max + 1L);
   }

   private static boolean glint(ItemStack s) {
      return s.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) != null;
   }

   private interface Solver {
      /** Next slot to click, or null. */
      Integer next();

      /** Whether the game is done and may be closed. */
      boolean close();

      void update(IntFunction<ItemStack> slots);

      void reset();
   }

   private static final class Ultrasequencer implements Solver {
      static final Ultrasequencer INSTANCE = new Ultrasequencer();
      private final Map<Integer, Integer> order = new HashMap<>();
      private boolean ready;
      private int clicks;

      @Override
      public Integer next() {
         return this.ready ? null : this.order.get(this.clicks++);
      }

      @Override
      public boolean close() {
         Config c = c();
         return c.autoClose && this.order.size() >= (c.getMax ? 20 : 9 - c.serums);
      }

      @Override
      public void update(IntFunction<ItemStack> slots) {
         ItemStack center = slots.apply(49);
         if (center.is(Items.CLOCK)) {
            this.ready = false;
            return;
         }
         if (!center.is(Items.GLOWSTONE) || this.ready) return;
         this.order.clear();
         for (int i = 9; i <= 44; i++) {
            ItemStack s = slots.apply(i);
            if (s.isEmpty() || !s.getHoverName().getString().replaceAll("\u00a7.", "").matches("\\d+")) continue;
            this.order.put(s.getCount() - 1, i);
         }
         this.ready = true;
         this.clicks = 0;
      }

      @Override
      public void reset() {
         this.order.clear();
         this.ready = false;
         this.clicks = 0;
      }
   }

   private static final class Chronomatron implements Solver {
      static final Chronomatron INSTANCE = new Chronomatron();
      private final List<Integer> order = new ArrayList<>();
      private int last = -1;
      private boolean ready;
      private int clicks;
      private boolean done;

      @Override
      public Integer next() {
         return this.ready && this.clicks < this.order.size() ? this.order.get(this.clicks++) : null;
      }

      @Override
      public boolean close() {
         return c().autoClose && this.done && this.clicks >= this.order.size();
      }

      @Override
      public void update(IntFunction<ItemStack> slots) {
         ItemStack center = slots.apply(49);
         if (this.last != -1 && center.is(Items.GLOWSTONE) && !glint(slots.apply(this.last))) {
            Config c = c();
            this.done = this.order.size() >= (c.getMax ? 15 : 12 - c.serums);
            this.ready = false;
            return;
         }
         if (this.ready || !center.is(Items.CLOCK)) return;
         for (int i = 10; i <= 43; i++) {
            if (!glint(slots.apply(i))) continue;
            this.order.add(i);
            this.last = i;
            this.ready = true;
            this.clicks = 0;
            return;
         }
      }

      @Override
      public void reset() {
         this.order.clear();
         this.last = -1;
         this.ready = false;
         this.clicks = 0;
         this.done = false;
      }
   }
}
