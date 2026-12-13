package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.Dungeon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Terminal Solvers for the Floor 7 terminals: Colors, Numbers (Click in order), Starts With, Red Green (Correct all
 * the panes), Rubix (Change all to same color) and Melody. Highlights what to click in the normal terminal window and can
 * block wrong clicks. It never clicks for you. Logic ported from NoammAddons (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class TerminalSolvers extends Feature {
   public static final TerminalSolvers INSTANCE = new TerminalSolvers();

   private enum Kind {
      COLORS(Pattern.compile("^Select all the ([\\w ]+) items!$")),
      NUMBERS(Pattern.compile("^Click in order!$")),
      STARTS_WITH(Pattern.compile("^What starts with: '(\\w)'\\?$")),
      RED_GREEN(Pattern.compile("^Correct all the panes!$")),
      RUBIX(Pattern.compile("^Change all to same color!$")),
      MELODY(Pattern.compile("^Click the button on time!$"));

      final Pattern title;

      Kind(Pattern title) {
         this.title = title;
      }
   }

   private static final int[] RUBIX_SLOTS = {12, 13, 14, 21, 22, 23, 30, 31, 32};

   /** A click sent but not yet answered by the server: hides the highlight so fast clicking doesn't double up. */
   private static final class Pending {
      final Item item;
      final int count;
      final long time;
      int net;

      Pending(ItemStack st) {
         this.item = st.getItem();
         this.count = st.getCount();
         this.time = System.currentTimeMillis();
      }

      boolean stale(ItemStack now) {
         return now.getItem() != this.item || now.getCount() != this.count || System.currentTimeMillis() - this.time > c().pendingMs;
      }
   }

   private int containerId = -1;
   private Kind kind;
   private String title = "";
   private final Map<Integer, Pending> pending = new HashMap<>();
   private final Set<Integer> solved = new HashSet<>();
   /** slot -> what to draw: >0 clicks needed (Rubix: signed), order index for Numbers. */
   private final Map<Integer, Integer> solution = new HashMap<>();
   private int melodyButton = -1;
   private int melodyTarget = -1;
   private int melodyLime = -1;
   private boolean melodyAligned;

   private TerminalSolvers() {
      super("terminalsolvers", "Terminal Solvers", "Highlights the answers in every F7 terminal and blocks wrong clicks", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public int iconColor() {
      return 0xFF63E6BE;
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
      ContainerHooks.SLOT_PRE.add(this::drawSlot);
      ContainerHooks.SLOT_POST.add(this::drawText);
      ContainerHooks.SLOT_INPUTS.add(this::onSlotInput);
   }

   /** Re-solves the open terminal; false when it isn't one. */
   private boolean update(AbstractContainerScreen<?> screen) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.player == null || !Dungeon.inDungeon()) {
         this.kind = null;
         this.containerId = -1;
         return false;
      }
      AbstractContainerMenu menu = screen.getMenu();
      String t = screen.getTitle().getString();
      if (menu.containerId != this.containerId || !t.equals(this.title)) {
         this.containerId = menu.containerId;
         this.title = t;
         this.pending.clear();
         this.solved.clear();
         this.kind = null;
         for (Kind k : Kind.values()) {
            if (k.title.matcher(t).matches() && this.enabled(k)) {
               this.kind = k;
            }
         }
      }
      if (this.kind == null) {
         return false;
      }
      int size = menu.slots.size() - 36;
      List<ItemStack> items = new ArrayList<>(size);
      for (int i = 0; i < size; i++) {
         items.add(menu.slots.get(i).getItem());
      }
      // Clicks the server has answered: the slot changed (Starts With / Colors stay solved once clicked).
      this.pending.entrySet().removeIf(e -> {
         if (e.getKey() >= size || !e.getValue().stale(items.get(e.getKey()))) {
            return false;
         }
         ItemStack now = items.get(e.getKey());
         if (now.getItem() != e.getValue().item || now.getCount() != e.getValue().count) {
            this.solved.add(e.getKey());
         }
         return true;
      });
      this.solution.clear();
      switch (this.kind) {
         case COLORS -> this.colors(items);
         case NUMBERS -> this.numbers(items);
         case STARTS_WITH -> this.startsWith(items);
         case RED_GREEN -> {
            for (int i = 0; i < size; i++) {
               if (items.get(i).is(Items.STAINED_GLASS_PANE.red()) && !this.pending.containsKey(i)) {
                  this.solution.put(i, 1);
               }
            }
         }
         case RUBIX -> this.rubix(items);
         case MELODY -> this.melody(items);
      }
      return true;
   }

   private boolean enabled(Kind k) {
      Config c = c();
      return switch (k) {
         case COLORS -> c.colors;
         case NUMBERS -> c.numbers;
         case STARTS_WITH -> c.startsWith;
         case RED_GREEN -> c.redGreen;
         case RUBIX -> c.rubix;
         case MELODY -> c.melody;
      };
   }

   private static boolean naturalFoil(ItemStack st) {
      return st.getItem().components().has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) || st.is(Items.GOLDEN_APPLE);
   }

   private void colors(List<ItemStack> items) {
      Matcher m = Kind.COLORS.title.matcher(this.title);
      if (!m.matches()) {
         return;
      }
      String want = m.group(1).replace("SILVER", "LIGHT GRAY");
      DyeColor color = null;
      for (DyeColor d : DyeColor.values()) {
         if (d.name().replace('_', ' ').equalsIgnoreCase(want)) {
            color = d;
         }
      }
      if (color == null) {
         return;
      }
      List<String> prefixes = switch (color) {
         case BLACK -> List.of("black", "ink");
         case BLUE -> List.of("blue", "lapis");
         case BROWN -> List.of("brown", "cocoa");
         case WHITE -> List.of("white", "bone", "wool");
         case GREEN -> List.of("green", "cactus");
         case RED -> List.of("red", "rose");
         case YELLOW -> List.of("yellow", "dandelion");
         case LIGHT_GRAY -> List.of("silver", "light gray");
         default -> List.of(color.name().toLowerCase(Locale.ROOT).replace('_', ' '));
      };
      for (int i = 0; i < items.size(); i++) {
         ItemStack st = items.get(i);
         if (st.isEmpty() || st.is(Items.STAINED_GLASS_PANE.black()) || this.solved.contains(i) || this.pending.containsKey(i)) {
            continue;
         }
         if (st.hasFoil() && !naturalFoil(st)) {
            continue;
         }
         String name = st.getHoverName().getString().toLowerCase(Locale.ROOT);
         for (String p : prefixes) {
            if (name.startsWith(p)) {
               this.solution.put(i, 1);
               break;
            }
         }
      }
   }

   private void numbers(List<ItemStack> items) {
      List<Integer> red = new ArrayList<>();
      for (int i = 0; i < items.size(); i++) {
         if (items.get(i).is(Items.STAINED_GLASS_PANE.red()) && !this.pending.containsKey(i)) {
            red.add(i);
         }
      }
      red.sort((a, b) -> Integer.compare(items.get(a).getCount(), items.get(b).getCount()));
      for (int n = 0; n < red.size(); n++) {
         this.solution.put(red.get(n), n);
      }
   }

   private void startsWith(List<ItemStack> items) {
      Matcher m = Kind.STARTS_WITH.title.matcher(this.title);
      if (!m.matches()) {
         return;
      }
      String letter = m.group(1).toLowerCase(Locale.ROOT);
      for (int i = 0; i < items.size(); i++) {
         ItemStack st = items.get(i);
         if (st.isEmpty() || this.solved.contains(i) || this.pending.containsKey(i)) {
            continue;
         }
         if (!st.getHoverName().getString().toLowerCase(Locale.ROOT).startsWith(letter)) {
            continue;
         }
         if (!st.hasFoil() || naturalFoil(st)) {
            this.solution.put(i, 1);
         }
      }
   }

   private static final Item[] RUBIX = {Items.STAINED_GLASS_PANE.red(), Items.STAINED_GLASS_PANE.orange(), Items.STAINED_GLASS_PANE.yellow(),
      Items.STAINED_GLASS_PANE.green(), Items.STAINED_GLASS_PANE.blue()};

   private static int rubixIndex(ItemStack st) {
      for (int i = 0; i < RUBIX.length; i++) {
         if (st.is(RUBIX[i])) {
            return i;
         }
      }
      return -1;
   }

   private void rubix(List<ItemStack> items) {
      int[] cost = new int[5];
      for (int target = 0; target < 5; target++) {
         for (int s : RUBIX_SLOTS) {
            int idx = s < items.size() ? rubixIndex(items.get(s)) : -1;
            if (idx >= 0) {
               int d = Math.abs(target - idx);
               cost[target] += d > 2 ? 5 - d : d;
            }
         }
      }
      int origin = 0;
      for (int i = 1; i < 5; i++) {
         if (cost[i] < cost[origin]) {
            origin = i;
         }
      }
      for (int s : RUBIX_SLOTS) {
         int idx = s < items.size() ? rubixIndex(items.get(s)) : -1;
         if (idx < 0) {
            continue;
         }
         int diff = origin - idx;
         if (diff > 2) {
            diff -= 5;
         }
         if (diff < -2) {
            diff += 5;
         }
         Pending p = this.pending.get(s);
         if (p != null) {
            diff -= p.net;
         }
         if (diff != 0) {
            this.solution.put(s, diff);
         }
      }
   }

   private void melody(List<ItemStack> items) {
      this.melodyTarget = -1;
      this.melodyLime = -1;
      this.melodyButton = -1;
      for (int i = 0; i < Math.min(9, items.size()); i++) {
         if (items.get(i).is(Items.STAINED_GLASS_PANE.magenta())) {
            this.melodyTarget = i % 9;
         }
      }
      for (int i = 9; i < items.size(); i++) {
         if (items.get(i).is(Items.STAINED_GLASS_PANE.lime())) {
            this.melodyLime = i;
         }
      }
      if (this.melodyLime >= 0) {
         this.melodyButton = this.melodyLime / 9 * 9 + 7;
      }
      this.melodyAligned = this.melodyLime >= 0 && this.melodyLime % 9 == this.melodyTarget;
   }

   // ---------------------------------------------------------------- drawing & clicks

   private boolean topSlot(AbstractContainerScreen<?> screen, Slot slot) {
      return slot.index < screen.getMenu().slots.size() - 36 && slot.container != Minecraft.getInstance().player.getInventory();
   }

   private void drawSlot(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Slot slot) {
      if (slot.index == 0 && !this.update(screen) || this.kind == null || !this.topSlot(screen, slot)) {
         return;
      }
      Config c = c();
      int x = slot.x;
      int y = slot.y;
      if (this.kind == Kind.MELODY) {
         if (slot.index % 9 == this.melodyTarget && slot.index >= 9 && slot.index % 9 < 7) {
            g.fill(x, y, x + 16, y + 16, 0x80000000 | Palette.rgb(c.secondColor, 0));
         }
         if (slot.index == this.melodyLime) {
            g.fill(x, y, x + 16, y + 16, 0xC0000000 | (this.melodyAligned ? 0x55FF55 : 0xFFFFFF));
         }
         if (slot.index == this.melodyButton) {
            g.fill(x, y, x + 16, y + 16, 0xC0000000 | (this.melodyAligned ? 0x55FF55 : 0xFF5555));
         }
         return;
      }
      Integer v = this.solution.get(slot.index);
      if (v == null) {
         if (c.dimWrong && !slot.getItem().isEmpty() && !slot.getItem().is(Items.STAINED_GLASS_PANE.black())) {
            g.fill(x, y, x + 16, y + 16, 0xB0101010);
         }
         return;
      }
      int rgb;
      if (this.kind == Kind.NUMBERS) {
         if (v > 2) {
            return;
         }
         rgb = Palette.rgb(v == 0 ? c.firstColor : v == 1 ? c.secondColor : c.thirdColor, 0);
      } else if (this.kind == Kind.RUBIX) {
         rgb = v > 0 ? 0x55FF55 : 0xFF5555;
      } else {
         rgb = Palette.rgb(c.firstColor, 0);
      }
      g.fill(x, y, x + 16, y + 16, 0xA0000000 | rgb);
   }

   private void drawText(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Slot slot) {
      if (this.kind == null || !this.topSlot(screen, slot) || !(this.kind == Kind.RUBIX || this.kind == Kind.NUMBERS && c().showNumbers)) {
         return;
      }
      Integer v = this.solution.get(slot.index);
      if (v == null) {
         return;
      }
      String s = this.kind == Kind.RUBIX ? String.valueOf(v) : String.valueOf(slot.getItem().getCount());
      if (this.kind == Kind.NUMBERS && v > 2) {
         return;
      }
      var font = Minecraft.getInstance().font;
      g.text(font, s, slot.x + 8 - font.width(s) / 2, slot.y + 4, 0xFFFFFFFF, true);
   }

   private boolean onSlotInput(AbstractContainerScreen<?> screen, int slotId, int button, ContainerInput input) {
      if (!this.isEnabled() || this.kind == null || !this.update(screen)) {
         return false;
      }
      AbstractContainerMenu menu = screen.getMenu();
      int size = menu.slots.size() - 36;
      if (slotId < 0 || slotId >= size) {
         return false;
      }
      if (this.kind == Kind.MELODY) {
         return false; // timing depends on ping: never block
      }
      Integer v = this.solution.get(slotId);
      boolean right = v != null && (this.kind != Kind.NUMBERS || v == 0);
      if (!right) {
         return c().blockWrong;
      }
      ItemStack st = menu.slots.get(slotId).getItem();
      Pending p = this.pending.computeIfAbsent(slotId, k -> new Pending(st));
      if (this.kind == Kind.RUBIX) {
         // Left click moves one colour forward, right click one back.
         p.net += button == 1 ? -1 : 1;
      }
      return false;
   }

   // ---------------------------------------------------------------- config

   public static final class Config {
      private static Config instance;
      public boolean colors = true;
      public boolean numbers = true;
      public boolean startsWith = true;
      public boolean redGreen = true;
      public boolean rubix = true;
      public boolean melody = true;
      public boolean blockWrong = true;
      public boolean dimWrong = false;
      public boolean showNumbers = true;
      public int firstColor = 3;
      public int secondColor = 4;
      public int thirdColor = 5;
      public int pendingMs = 600;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("terminalsolvers", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("terminalsolvers", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Terminal Solvers", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Block wrong clicks", () -> c.blockWrong, v -> c.blockWrong = v));
         this.rows.add(new Toggle("Dim wrong items", () -> c.dimWrong, v -> c.dimWrong = v));
         this.rows.add(new Slider("Click lag allowance", 200, 1500, 50, () -> c.pendingMs, v -> c.pendingMs = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Header("Terminals"));
         this.rows.add(new Toggle("Colors (Select all the ... items)", () -> c.colors, v -> c.colors = v));
         this.rows.add(new Toggle("Numbers (Click in order)", () -> c.numbers, v -> c.numbers = v));
         this.rows.add(new Toggle("Numbers: show counts", () -> c.showNumbers, v -> c.showNumbers = v));
         this.rows.add(new Toggle("Starts With", () -> c.startsWith, v -> c.startsWith = v));
         this.rows.add(new Toggle("Red Green (Correct all the panes)", () -> c.redGreen, v -> c.redGreen = v));
         this.rows.add(new Toggle("Rubix (Change all to same color)", () -> c.rubix, v -> c.rubix = v));
         this.rows.add(new Toggle("Melody", () -> c.melody, v -> c.melody = v));
         this.rows.add(new Header("Colours"));
         this.rows.add(new ColorPicker("Next click", () -> c.firstColor, v -> c.firstColor = v));
         this.rows.add(new ColorPicker("Second (Numbers) / Melody column", () -> c.secondColor, v -> c.secondColor = v));
         this.rows.add(new ColorPicker("Third (Numbers)", () -> c.thirdColor, v -> c.thirdColor = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
