package com.vibeaddons.features.fossil;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.KeyMapping;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/** Auto Excavator: clicks random undug tiles on the Fossil Excavator board (or the solver's hint). */
public final class AutoExcavator extends Feature {
   public static final AutoExcavator INSTANCE = new AutoExcavator();
   /** Give up waiting for the board to update after a click after this long. */
   private static final long UPDATE_TIMEOUT = 1500;
   private static final Pattern CHARGES = Pattern.compile("Chisel Charges Remaining: (\\d+)");

   private long lastClick;
   private long nextDelay;
   private List<String> clickedBoard;
   private int containerId = -1;
   private int charges = -1;
   /** Highlighted tiles already clicked on this board (never clicked twice). */
   private final java.util.Set<Integer> clickedSpecial = new java.util.HashSet<>();
   /** Tiles seen as plain Dirt on this board: once dug they are never bonus tiles. */
   private final java.util.Set<Integer> seenDirt = new java.util.HashSet<>();
   private List<String> board;
   /** When the charges ran out on this board, or 0. */
   private long outAt;

   private AutoExcavator() {
      super("autoexcavator", "Auto Excavator", "Fossil Excavator: auto starts it with scrap, then clicks random undug tiles until your charges run out", Category.MINING, false);
   }

   public static final class Config {
      private static Config instance;
      public int minDelay = 250;
      public int maxDelay = 400;
      public boolean followSolver = false;
      public boolean autoStart = true;
      public boolean instaNext = true;
      public int instaNextDelay = 3000;

      public static Config get() {
         if (instance == null) instance = JsonConfig.load("autoexcavator", Config.class, Config::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("autoexcavator", this);
      }
   }

   @Override
   public String icon() {
      return "\u26cf";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Auto Excavator", parent) {
         @Override
         protected void buildRows() {
            Config c = Config.get();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Slider("Min click delay", 100, 1500, 10, () -> c.minDelay, v -> c.minDelay = (int) v, v -> (int) v + "ms"));
            this.rows.add(new Slider("Max click delay", 100, 1500, 10, () -> c.maxDelay, v -> c.maxDelay = (int) v, v -> (int) v + "ms"));
            this.rows.add(new Toggle("Auto start (puts in scrap, clicks Start)", () -> c.autoStart, v -> c.autoStart = v));
            this.rows.add(new Toggle("Insta Next (close + reopen when out of charges)", () -> c.instaNext, v -> c.instaNext = v));
            this.rows.add(new Slider("Insta Next delay", 500, 6000, 100, () -> c.instaNextDelay, v -> c.instaNextDelay = (int) v, v -> String.format(java.util.Locale.ROOT, "%.1fs", v / 1000)));
            this.rows.add(new Toggle("Click solver's tile (needs Solver on)", () -> c.followSolver, v -> c.followSolver = v));
         }

         @Override
         protected void save() {
            Config.get().save();
         }
      };
   }

   @Override
   public void init() {
      Config.get();
      ContainerHooks.CLOSE.add(this::reset);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
   }

   private void reset() {
      this.clickedBoard = null;
      this.clickedSpecial.clear();
      this.seenDirt.clear();
      this.containerId = -1;
      this.charges = -1;
      this.board = null;
      this.outAt = 0;
   }

   private void tick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || mc.gameMode == null) return;
      Screen s = mc.gui.screen();
      if (!Excavator.isExcavator(s)) return;
      var menu = ((AbstractContainerScreen<?>) s).getMenu();
      if (menu.containerId != this.containerId) {
         this.reset();
         this.containerId = menu.containerId;
         this.lastClick = System.currentTimeMillis();
         this.nextDelay = delay();
      }
      if (Excavator.inStartMenu(s)) {
         this.startMenu(mc, menu);
         return;
      }
      List<String> names = new ArrayList<>();
      List<Integer> dirt = new ArrayList<>();
      List<Integer> special = new ArrayList<>();
      for (Slot slot : menu.slots) {
         if (!Excavator.top(slot) || slot.index >= FossilSolver.W * FossilSolver.H) continue;
         String n = Excavator.name(slot.getItem());
         names.add(n);
         if (n.equals("Dirt")) {
            this.seenDirt.add(slot.index);
            if (slot.getItem().hasFoil() && !this.clickedSpecial.contains(slot.index)) special.add(slot.index);
            else dirt.add(slot.index);
         } else if (!n.isEmpty() && !n.equals("Fossil") && !this.seenDirt.contains(slot.index)
            && !this.clickedSpecial.contains(slot.index) && hasCharges(slot)) {
            special.add(slot.index); // highlighted bonus tile
         }
      }
      long now = System.currentTimeMillis();
      if (this.instaNext(mc, menu, names, now)) return;
      if (dirt.isEmpty() && special.isEmpty()) return;
      // wait for the last click to register so the same tile is never clicked twice
      if (this.clickedBoard != null && names.equals(this.clickedBoard) && now - this.lastClick < UPDATE_TIMEOUT) return;
      if (now - this.lastClick < this.nextDelay) return;
      int target = -1;
      if (!special.isEmpty()) {
         target = special.get(0);
         this.clickedSpecial.add(target);
      } else if (Config.get().followSolver) {
         int h = FossilExcavatorSolver.INSTANCE.hintSlot();
         if (dirt.contains(h)) target = h;
      }
      if (target < 0) target = dirt.get(ThreadLocalRandom.current().nextInt(dirt.size()));
      mc.gameMode.handleContainerInput(menu.containerId, target, 2, ContainerInput.CLONE, mc.player);
      this.clickedBoard = names;
      this.lastClick = now;
      this.nextDelay = delay();
   }

   /**
    * Insta Next: once the chisel charges hit 0 the board slowly reveals itself; close it after a delay and right click
    * the excavator again. Returns true while out of charges (stop clicking tiles).
    */
   private boolean instaNext(Minecraft mc, net.minecraft.world.inventory.AbstractContainerMenu menu, List<String> names, long now) {
      if (this.outAt == 0) {
         int found = -1;
         for (Slot slot : menu.slots) {
            if (!Excavator.top(slot) || slot.index >= FossilSolver.W * FossilSolver.H || slot.getItem().isEmpty()) continue;
            for (String line : ItemData.lore(slot.getItem())) {
               Matcher m = CHARGES.matcher(Skyblock.strip(line));
               if (m.find()) {
                  found = Integer.parseInt(m.group(1));
                  break;
               }
            }
            if (found >= 0) break;
         }
         boolean changed = this.board != null && !names.equals(this.board);
         // charges shown as 0, or the board changed after the last charge was used
         if (found == 0 || changed && this.charges == 1 && found != 1) this.outAt = now;
         if (found >= 0) this.charges = found;
         this.board = names;
         if (this.outAt == 0) return false;
      }
      if (!Config.get().instaNext) return true;
      if (now - this.outAt < Config.get().instaNextDelay) return true;
      this.outAt = Long.MAX_VALUE / 2; // fire once
      mc.player.closeContainer();
      Ticks.later(6, () -> {
         Minecraft m = Minecraft.getInstance();
         if (m.player != null && m.gui.screen() == null) KeyMapping.click(m.options.keyUse.key);
      });
      return true;
   }

   /** A diggable board tile: its lore shows the chisel charges. */
   private static boolean hasCharges(Slot slot) {
      for (String line : ItemData.lore(slot.getItem())) {
         if (CHARGES.matcher(Skyblock.strip(line)).find()) return true;
      }
      return false;
   }

   /** Start menu: move a Suspicious Scrap into the machine, then press "Start Excavator". */
   private void startMenu(Minecraft mc, net.minecraft.world.inventory.AbstractContainerMenu menu) {
      if (!Config.get().autoStart) return;
      long now = System.currentTimeMillis();
      if (now - this.lastClick < this.nextDelay) return;
      int start = -1, invScrap = -1;
      boolean loaded = false;
      for (Slot slot : menu.slots) {
         boolean scrap = Excavator.SCRAP.equals(ItemData.id(slot.getItem()));
         if (Excavator.top(slot)) {
            if (scrap) loaded = true;
            else if (Excavator.name(slot.getItem()).equals("Start Excavator")) start = slot.index;
         } else if (scrap && invScrap < 0) {
            invScrap = slot.index;
         }
      }
      int target = loaded ? start : invScrap;
      if (target < 0) return; // no scrap anywhere
      mc.gameMode.handleContainerInput(menu.containerId, target, 0, ContainerInput.PICKUP, mc.player);
      this.lastClick = now;
      // give the server time to move the scrap / open the board
      this.nextDelay = Math.max(delay(), 400);
   }

   private static long delay() {
      Config c = Config.get();
      int min = c.minDelay, max = Math.max(min, c.maxDelay);
      return ThreadLocalRandom.current().nextLong(min, max + 1L);
   }
}
