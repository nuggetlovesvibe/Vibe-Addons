package com.vibeaddons.features.dungeons.terminals;

import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.features.dungeons.TerminalSolvers;
import com.vibeaddons.features.dungeons.terminals.Term.Click;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** NoammAddons' Terminal Simulator: practise each terminal offline with the solver's own menu. */
public abstract class TermSim {
   public static final List<TermSim> ALL = List.of(new Numbers(), new Colors(), new StartsWith(), new RedGreen(), new Rubix(), new Melody());
   private static TermSim current;
   private static long openTime;
   private static int fcDelay;

   public final Term terminal;
   protected final Map<Integer, ItemStack> items = new HashMap<>();
   protected String title = "";

   TermSim(Term terminal) {
      this.terminal = terminal;
   }

   public String key() {
      return this.terminal.name.replace(" ", "").replace("-", "").toLowerCase(Locale.ROOT);
   }

   public static TermSim current() {
      return current;
   }

   public static TermSim byKey(String k) {
      for (TermSim s : ALL) {
         if (s.key().equalsIgnoreCase(k.replace("-", "").replace("_", ""))) {
            return s;
         }
      }
      return null;
   }

   public static TermSim random() {
      return ALL.get(ThreadLocalRandom.current().nextInt(ALL.size()));
   }

   public static boolean firstClickDelay() {
      return System.currentTimeMillis() - openTime < fcDelay;
   }

   public static void openSelector() {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.gui.setScreen(new Selector(null)));
   }

   public static void open(TermSim s) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.gui.setScreen(new SimScreen(s)));
   }

   static ItemStack pane(Item item) {
      return new ItemStack(item);
   }

   static ItemStack glint(ItemStack st) {
      ItemStack c = st.copy();
      c.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
      return c;
   }

   protected void fillBlack(int size) {
      this.items.clear();
      for (int i = 0; i < size; i++) {
         this.items.put(i, pane(Items.STAINED_GLASS_PANE.black()));
      }
   }

   protected abstract void generate();

   /** Applies a click; returns true when the terminal is done. */
   protected abstract boolean apply(Click c);

   void start() {
      this.terminal.reset();
      TerminalSolvers.resetLayout();
      this.generate();
      this.resolve(0, ItemStack.EMPTY);
   }

   void resolve(int slot, ItemStack item) {
      this.terminal.solve(this.items, this.title, slot, item);
   }

   public static void click(Click c) {
      TermSim s = current;
      if (s == null) {
         return;
      }
      TerminalSolvers.playClick();
      if (s.apply(c)) {
         float secs = (System.currentTimeMillis() - openTime) / 1000.0F;
         Chat.mod(String.format(Locale.ROOT, "§a%s completed in %.2fs", s.terminal.name, secs));
         TerminalSolvers.playCompletion();
         Minecraft mc = Minecraft.getInstance();
         mc.execute(() -> mc.gui.setScreen(TerminalSolvers.c().simAutoNext ? new SimScreen(random()) : null));
      }
   }

   void tick() {
   }

   // ---------------------------------------------------------------- the screen

   public static final class SimScreen extends Screen {
      final TermSim sim;

      SimScreen(TermSim sim) {
         super(Component.literal(sim.terminal.name));
         this.sim = sim;
      }

      @Override
      protected void init() {
         current = this.sim;
         openTime = System.currentTimeMillis();
         fcDelay = TerminalSolvers.randomIn(TerminalSolvers.c().fcDelayMin, TerminalSolvers.c().fcDelayMax);
         this.sim.start();
      }

      @Override
      public void tick() {
         this.sim.tick();
      }

      @Override
      public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
         TerminalSolvers.render(g, this.sim.terminal, this.sim.items, mx, my);
      }

      @Override
      public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
         if (firstClickDelay()) {
            return true;
         }
         Click c = TerminalSolvers.simHovered(this.sim.terminal);
         if (c != null) {
            click(c);
         }
         return true;
      }

      @Override
      public boolean keyPressed(KeyEvent e) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.options.keyDrop.matches(e) && !firstClickDelay()) {
            Click c = TerminalSolvers.simHovered(this.sim.terminal);
            if (c != null) {
               click(c);
            }
            return true;
         }
         if (mc.options.keyInventory.matches(e)) {
            this.onClose();
            return true;
         }
         return super.keyPressed(e);
      }

      @Override
      public void removed() {
         if (current == this.sim) {
            current = null;
         }
         this.sim.terminal.reset();
      }

      @Override
      public boolean isPauseScreen() {
         return false;
      }
   }

   public static final class Selector extends VibeScreen {
      public Selector(Screen parent) {
         super("Terminal Simulator", parent);
      }

      @Override
      protected void buildRows() {
         for (TermSim s : ALL) {
            this.rows.add(new Link(s.terminal.name, () -> "Start", () -> new SimScreen(s)));
         }
         this.rows.add(new Link("Random", () -> "Start", () -> new SimScreen(random())));
         this.rows.add(new Toggle("Auto next (random after each one)", () -> TerminalSolvers.c().simAutoNext, v -> TerminalSolvers.c().simAutoNext = v));
      }

      @Override
      protected void save() {
         TerminalSolvers.c().save();
      }
   }

   // ---------------------------------------------------------------- the six simulators

   static List<Integer> inner(int rows, int colFrom, int colTo) {
      List<Integer> out = new ArrayList<>();
      for (int r = 1; r <= rows; r++) {
         for (int col = colFrom; col <= colTo; col++) {
            out.add(r * 9 + col);
         }
      }
      return out;
   }

   static final class Numbers extends TermSim {
      Numbers() {
         super(Term.NUMBERS);
      }

      @Override
      protected void generate() {
         this.title = "Click in order!";
         this.fillBlack(36);
         List<Integer> slots = inner(2, 1, 7);
         List<Integer> nums = new ArrayList<>();
         for (int i = 1; i <= slots.size(); i++) {
            nums.add(i);
         }
         Collections.shuffle(nums);
         for (int i = 0; i < slots.size(); i++) {
            ItemStack st = pane(Items.STAINED_GLASS_PANE.red());
            st.setCount(nums.get(i));
            this.items.put(slots.get(i), st);
         }
      }

      @Override
      protected boolean apply(Click c) {
         ItemStack st = this.items.get(c.slot());
         ItemStack lime = pane(Items.STAINED_GLASS_PANE.lime());
         lime.setCount(st.getCount());
         this.items.put(c.slot(), lime);
         this.resolve(c.slot(), lime);
         return this.terminal.solution.isEmpty();
      }
   }

   static final class RedGreen extends TermSim {
      RedGreen() {
         super(Term.RED_GREEN);
      }

      @Override
      protected void generate() {
         this.title = "Correct all the panes!";
         this.fillBlack(45);
         List<Integer> slots = inner(3, 2, 6);
         for (int s : slots) {
            this.items.put(s, pane(ThreadLocalRandom.current().nextFloat() < 0.6F ? Items.STAINED_GLASS_PANE.red() : Items.STAINED_GLASS_PANE.lime()));
         }
         this.items.put(slots.get(ThreadLocalRandom.current().nextInt(slots.size())), pane(Items.STAINED_GLASS_PANE.red()));
      }

      @Override
      protected boolean apply(Click c) {
         ItemStack lime = pane(Items.STAINED_GLASS_PANE.lime());
         this.items.put(c.slot(), lime);
         this.resolve(c.slot(), lime);
         return this.terminal.solution.isEmpty();
      }
   }

   static final class Colors extends TermSim {
      static final DyeColor[] USED = {DyeColor.RED, DyeColor.BLUE, DyeColor.GREEN, DyeColor.YELLOW, DyeColor.WHITE, DyeColor.BROWN,
         DyeColor.ORANGE, DyeColor.LIGHT_GRAY, DyeColor.CYAN, DyeColor.PURPLE};

      Colors() {
         super(Term.COLORS);
      }

      @Override
      protected void generate() {
         ThreadLocalRandom r = ThreadLocalRandom.current();
         DyeColor want = USED[r.nextInt(USED.length)];
         this.title = "Select all the " + (want == DyeColor.LIGHT_GRAY ? "SILVER" : want.name().replace('_', ' ')) + " items!";
         this.fillBlack(54);
         List<Integer> slots = inner(4, 1, 7);
         for (int s : slots) {
            DyeColor d = USED[r.nextInt(USED.length)];
            Item item = r.nextBoolean() ? Items.STAINED_GLASS_PANE.pick(d) : Items.WOOL.pick(d);
            this.items.put(s, pane(item));
         }
         Item first = r.nextBoolean() ? Items.STAINED_GLASS_PANE.pick(want) : Items.WOOL.pick(want);
         this.items.put(slots.get(r.nextInt(slots.size())), pane(first));
      }

      @Override
      protected boolean apply(Click c) {
         ItemStack st = glint(this.items.get(c.slot()));
         this.items.put(c.slot(), st);
         this.resolve(c.slot(), st);
         return this.terminal.solution.isEmpty();
      }
   }

   static final class StartsWith extends TermSim {
      static final Item[] POOL = {Items.APPLE, Items.ARROW, Items.BOOK, Items.BONE, Items.BREAD, Items.CARROT, Items.COAL, Items.COMPASS,
         Items.DIAMOND, Items.EGG, Items.EMERALD, Items.FEATHER, Items.FLINT, Items.GOLD_INGOT, Items.IRON_INGOT, Items.LEATHER, Items.MELON_SLICE,
         Items.PAPER, Items.POTATO, Items.REDSTONE, Items.SALMON, Items.STICK, Items.STRING, Items.SUGAR, Items.WHEAT, Items.BOWL, Items.CLOCK,
         Items.PUMPKIN_PIE, Items.SADDLE, Items.SNOWBALL, Items.BLAZE_ROD, Items.GLOWSTONE_DUST, Items.SLIME_BALL};

      StartsWith() {
         super(Term.STARTS_WITH);
      }

      @Override
      protected void generate() {
         ThreadLocalRandom r = ThreadLocalRandom.current();
         this.fillBlack(45);
         List<Integer> slots = inner(3, 1, 7);
         for (int s : slots) {
            this.items.put(s, pane(POOL[r.nextInt(POOL.length)]));
         }
         ItemStack pick = this.items.get(slots.get(r.nextInt(slots.size())));
         char letter = Character.toUpperCase(pick.getHoverName().getString().charAt(0));
         this.title = "What starts with: '" + letter + "'?";
      }

      @Override
      protected boolean apply(Click c) {
         ItemStack st = glint(this.items.get(c.slot()));
         this.items.put(c.slot(), st);
         this.resolve(c.slot(), st);
         return this.terminal.solution.isEmpty();
      }
   }

   static final class Rubix extends TermSim {
      static final int[] SLOTS = {12, 13, 14, 21, 22, 23, 30, 31, 32};

      Rubix() {
         super(Term.RUBIX);
      }

      @Override
      protected void generate() {
         this.title = "Change all to same color!";
         this.fillBlack(45);
         do {
            for (int s : SLOTS) {
               this.items.put(s, pane(Term.Rubix.ORDER[ThreadLocalRandom.current().nextInt(5)]));
            }
            this.resolve(0, ItemStack.EMPTY);
         } while (this.terminal.solution.isEmpty());
      }

      @Override
      protected boolean apply(Click c) {
         int idx = Term.Rubix.index(this.items.get(c.slot()));
         if (idx < 0) {
            return false;
         }
         int next = Math.floorMod(idx + (c.btn() == 0 ? 1 : -1), 5);
         this.items.put(c.slot(), pane(Term.Rubix.ORDER[next]));
         this.resolve(c.slot(), this.items.get(c.slot()));
         return this.terminal.solution.isEmpty();
      }
   }

   static final class Melody extends TermSim {
      int row;
      int target;
      int pos;
      int dir = 1;
      int ticks;

      Melody() {
         super(Term.MELODY);
      }

      @Override
      protected void generate() {
         this.title = "Click the button on time!";
         this.row = 0;
         this.newRow();
      }

      void newRow() {
         this.fillBlack(54);
         this.target = ThreadLocalRandom.current().nextInt(5);
         this.pos = 0;
         this.dir = 1;
         this.ticks = 0;
         this.items.put(this.target + 1, pane(Items.STAINED_GLASS_PANE.magenta()));
         for (int i = 0; i < 3; i++) {
            this.items.put(16 + i * 9, pane(Items.TERRACOTTA));
         }
         this.place();
      }

      void place() {
         int base = (this.row + 1) * 9;
         for (int col = 1; col <= 5; col++) {
            this.items.put(base + col, pane(Items.STAINED_GLASS_PANE.red()));
         }
         ItemStack lime = pane(Items.STAINED_GLASS_PANE.lime());
         this.items.put(base + 1 + this.pos, lime);
         this.resolve(base + 1 + this.pos, lime);
      }

      @Override
      void start() {
         this.terminal.reset();
         TerminalSolvers.resetLayout();
         this.generate();
      }

      @Override
      void tick() {
         if (++this.ticks < 10) {
            return;
         }
         this.ticks = 0;
         if (this.pos + this.dir < 0 || this.pos + this.dir > 4) {
            this.dir = -this.dir;
         }
         this.pos += this.dir;
         this.place();
      }

      @Override
      protected boolean apply(Click c) {
         if (c.slot() != 16 + this.row * 9 || this.pos != this.target) {
            return false;
         }
         if (++this.row > 2) {
            return true;
         }
         this.newRow();
         return false;
      }
   }
}
