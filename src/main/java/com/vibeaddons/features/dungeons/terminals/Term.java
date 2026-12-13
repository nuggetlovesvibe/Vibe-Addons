package com.vibeaddons.features.dungeons.terminals;

import com.vibeaddons.features.dungeons.TerminalSolvers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * One Floor 7 terminal: how to read it, what to click, and how to draw it. Ported from NoammAddons' terminal
 * handlers (https://github.com/Noamm9/NoammAddons, CC0).
 */
public abstract class Term {
   /** A click: slot, and button (0 left; Rubix keeps the signed number of clicks left in btn). */
   public record Click(int slot, int btn) {
      public Click(int slot) {
         this(slot, 0);
      }
   }

   public final String name;
   public final Pattern title;
   public final int slotCount;
   public final int gridW;
   public final int gridH;
   protected boolean trackProgress = true;
   public final List<Click> solution = new ArrayList<>();
   private int total = -1;

   protected Term(String name, String title, int slotCount, int gridW, int gridH) {
      this.name = name;
      this.title = Pattern.compile(title);
      this.slotCount = slotCount;
      this.gridW = gridW;
      this.gridH = gridH;
   }

   protected abstract boolean update(Map<Integer, ItemStack> items, String title, int slot, ItemStack item);

   public boolean solve(Map<Integer, ItemStack> items, String title, int slot, ItemStack item) {
      this.solution.clear();
      if (!this.update(items, title, slot, item)) {
         return false;
      }
      if (this.trackProgress && this.total == -1) {
         this.total = this.remaining();
      }
      return true;
   }

   public void onSlotClick(int slot) {
   }

   public Click clickFor(int slot) {
      for (Click c : this.solution) {
         if (c.slot() == slot) {
            return c;
         }
      }
      return null;
   }

   public void predict(Click c) {
      this.solution.remove(c);
   }

   public void reset() {
      this.solution.clear();
      this.total = -1;
   }

   public void renderSlot(GuiGraphicsExtractor g, float x, float y, int index, Click c, int color) {
      TerminalSolvers.drawSlot(g, x, y, color, 16, 16);
   }

   /** Extra drawing on top of the solution; may set hovered[0] to a slot. */
   public void render(GuiGraphicsExtractor g, int color, IntFunction<float[]> slotPos, float mx, float my, int[] hovered) {
   }

   protected int remaining() {
      return this.solution.size();
   }

   public int max() {
      return this.total > 0 ? this.total : -1;
   }

   public int completed() {
      return this.total == -1 ? 0 : this.total - this.remaining();
   }

   public String suffix() {
      return "";
   }

   public static final Red RED_GREEN = new Red();
   public static final Colors COLORS = new Colors();
   public static final StartsWith STARTS_WITH = new StartsWith();
   public static final Rubix RUBIX = new Rubix();
   public static final Numbers NUMBERS = new Numbers();
   public static final Melody MELODY = new Melody();
   public static final List<Term> ALL = List.of(NUMBERS, COLORS, STARTS_WITH, RED_GREEN, RUBIX, MELODY);

   public static Term fromTitle(String title) {
      for (Term t : ALL) {
         if (t.title.matcher(title).matches()) {
            return t;
         }
      }
      return null;
   }

   static boolean naturalFoil(ItemStack st) {
      return st.getItem().components().has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) || st.is(Items.GOLDEN_APPLE);
   }

   // ---------------------------------------------------------------- the six terminals

   public static final class Colors extends Term {
      Colors() {
         super("Colors", "^Select all the ([\\w ]+) items!$", 54, 7, 4);
      }

      static List<String> prefixes(DyeColor d) {
         return switch (d) {
            case BLACK -> List.of("black", "ink");
            case BLUE -> List.of("blue", "lapis");
            case BROWN -> List.of("brown", "cocoa");
            case WHITE -> List.of("white", "bone", "wool");
            case GREEN -> List.of("green", "cactus");
            case RED -> List.of("red", "rose");
            case YELLOW -> List.of("yellow", "dandelion");
            case LIGHT_GRAY -> List.of("silver", "light gray");
            default -> List.of(d.name().toLowerCase(Locale.ROOT).replace('_', ' '));
         };
      }

      @Override
      protected boolean update(Map<Integer, ItemStack> items, String title, int slot, ItemStack item) {
         Matcher m = this.title.matcher(title);
         if (!m.find()) {
            return false;
         }
         String want = m.group(1).replace("SILVER", "LIGHT GRAY");
         DyeColor color = null;
         for (DyeColor d : DyeColor.values()) {
            if (d.name().replace('_', ' ').equalsIgnoreCase(want)) {
               color = d;
            }
         }
         if (color == null) {
            return false;
         }
         List<String> pre = prefixes(color);
         for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            ItemStack st = e.getValue();
            if (st.isEmpty() || st.is(Items.STAINED_GLASS_PANE.black()) || st.hasFoil()) {
               continue;
            }
            String n = st.getHoverName().getString().toLowerCase(Locale.ROOT);
            for (String p : pre) {
               if (n.startsWith(p)) {
                  this.solution.add(new Click(e.getKey()));
                  break;
               }
            }
         }
         return true;
      }
   }

   public static final class Melody extends Term {
      public static final int[] CLAY = {16, 25, 34};
      public Integer buttonRow;
      public Integer current;
      public Integer correct;

      Melody() {
         super("Melody", "^Click the button on time!$", 54, 6, 3);
         this.trackProgress = false;
      }

      @Override
      protected boolean update(Map<Integer, ItemStack> items, String title, int slot, ItemStack item) {
         if (slot < 9 && item.is(Items.STAINED_GLASS_PANE.magenta())) {
            // The target column moved: take it now rather than on the next indicator step.
            this.correct = slot - 1;
            return true;
         }
         if (!item.is(Items.STAINED_GLASS_PANE.lime())) {
            return true;
         }
         if (this.buttonRow != null && slot / 9 - 1 < this.buttonRow) {
            return true; // a stale pane from a finished row, not the moving indicator
         }
         Integer newCorrect = null;
         for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            if (e.getKey() < 9 && e.getValue().is(Items.STAINED_GLASS_PANE.magenta())) {
               newCorrect = e.getKey() - 1;
               break;
            }
         }
         this.buttonRow = slot / 9 - 1;
         this.current = slot % 9 - 1;
         if (newCorrect != null) {
            this.correct = newCorrect;
         }
         return true;
      }

      @Override
      public Click clickFor(int slot) {
         for (int c : CLAY) {
            if (c == slot) {
               return new Click(slot);
            }
         }
         return null;
      }

      @Override
      public int max() {
         return this.gridH;
      }

      @Override
      public int completed() {
         return this.buttonRow == null ? 0 : this.buttonRow;
      }

      @Override
      public String suffix() {
         if (this.current == null || this.correct == null) {
            return "";
         }
         StringBuilder sb = new StringBuilder(" §7[");
         for (int i = 0; i < this.gridW - 1; i++) {
            sb.append(i == this.current ? "§a=" : i == this.correct ? "§d=" : "§8=");
         }
         return sb.append("§7]").toString();
      }

      @Override
      public void render(GuiGraphicsExtractor g, int color, IntFunction<float[]> slotPos, float mx, float my, int[] hovered) {
         if (this.correct == null || this.current == null || this.buttonRow == null) {
            return;
         }
         TerminalSolvers.Config c = TerminalSolvers.c();
         float[] col = slotPos.apply(this.correct);
         float[] cur = slotPos.apply(this.buttonRow * 9 + this.current);
         TerminalSolvers.drawSlot(g, col[0], col[1], TerminalSolvers.argb(c.melodyColumn, c.melodyColumnAlpha), 16, TerminalSolvers.spanFor(this.gridH));
         TerminalSolvers.drawSlot(g, cur[0], cur[1], TerminalSolvers.argb(c.melodyIndicator, c.melodyIndicatorAlpha), 16, 16);
         for (int i = 0; i < this.gridH; i++) {
            float[] p = slotPos.apply(this.gridW + i * 9 - 1);
            int fill = i == this.buttonRow ? color : TerminalSolvers.argb(c.melodyWrong, c.melodyWrongAlpha);
            TerminalSolvers.drawSlot(g, p[0], p[1], fill, 16, 16);
            if (mx >= p[0] && mx <= p[0] + 16 && my >= p[1] && my <= p[1] + 16) {
               hovered[0] = CLAY[i];
            }
         }
      }

      @Override
      public void reset() {
         super.reset();
         this.buttonRow = null;
         this.current = null;
         this.correct = null;
      }
   }

   public static final class Numbers extends Term {
      private final Map<Integer, Integer> counts = new HashMap<>();

      Numbers() {
         super("Numbers", "^Click in order!$", 36, 7, 2);
      }

      @Override
      protected boolean update(Map<Integer, ItemStack> items, String title, int slot, ItemStack item) {
         List<Map.Entry<Integer, ItemStack>> red = new ArrayList<>();
         for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            if (e.getValue().is(Items.STAINED_GLASS_PANE.red())) {
               red.add(e);
            }
         }
         red.sort((a, b) -> Integer.compare(a.getValue().getCount(), b.getValue().getCount()));
         for (Map.Entry<Integer, ItemStack> e : red) {
            this.counts.put(e.getKey(), e.getValue().getCount());
            this.solution.add(new Click(e.getKey()));
         }
         return true;
      }

      @Override
      public Click clickFor(int slot) {
         return !this.solution.isEmpty() && this.solution.getFirst().slot() == slot ? this.solution.getFirst() : null;
      }

      @Override
      public void renderSlot(GuiGraphicsExtractor g, float x, float y, int index, Click click, int color) {
         if (index > 2) {
            return;
         }
         TerminalSolvers.Config c = TerminalSolvers.c();
         int col = switch (index) {
            case 0 -> TerminalSolvers.argb(c.firstColor, c.firstAlpha);
            case 1 -> TerminalSolvers.argb(c.secondColor, c.secondAlpha);
            default -> TerminalSolvers.argb(c.thirdColor, c.thirdAlpha);
         };
         TerminalSolvers.drawSlot(g, x, y, col, 16, 16);
         if (c.showNumbers) {
            TerminalSolvers.drawCenteredText(g, String.valueOf(this.counts.getOrDefault(click.slot(), 0)), x, y);
         }
      }

      @Override
      public void reset() {
         super.reset();
         this.counts.clear();
      }
   }

   public static final class Red extends Term {
      Red() {
         super("Red Green", "^Correct all the panes!$", 45, 5, 3);
      }

      @Override
      protected boolean update(Map<Integer, ItemStack> items, String title, int slot, ItemStack item) {
         for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            if (e.getValue().is(Items.STAINED_GLASS_PANE.red())) {
               this.solution.add(new Click(e.getKey()));
            }
         }
         return true;
      }
   }

   public static final class Rubix extends Term {
      public static final Item[] ORDER = {Items.STAINED_GLASS_PANE.red(), Items.STAINED_GLASS_PANE.orange(), Items.STAINED_GLASS_PANE.yellow(),
         Items.STAINED_GLASS_PANE.green(), Items.STAINED_GLASS_PANE.blue()};
      private static final int[] SLOTS = {12, 13, 14, 21, 22, 23, 30, 31, 32};

      Rubix() {
         super("Rubix", "^Change all to same color!$", 45, 3, 3);
      }

      public static int index(ItemStack st) {
         for (int i = 0; i < ORDER.length; i++) {
            if (st != null && st.is(ORDER[i])) {
               return i;
            }
         }
         return -1;
      }

      @Override
      protected boolean update(Map<Integer, ItemStack> items, String title, int slot, ItemStack item) {
         int[] cost = new int[5];
         for (int t = 0; t < 5; t++) {
            for (int s : SLOTS) {
               int idx = index(items.get(s));
               if (idx >= 0) {
                  int d = Math.abs(t - idx);
                  cost[t] += d > 2 ? 5 - d : d;
               }
            }
         }
         int origin = 0;
         for (int i = 1; i < 5; i++) {
            if (cost[i] < cost[origin]) {
               origin = i;
            }
         }
         for (int s : SLOTS) {
            int idx = index(items.get(s));
            if (idx >= 0 && idx != origin) {
               int diff = origin - idx;
               if (diff > 2) {
                  diff -= 5;
               }
               if (diff < -2) {
                  diff += 5;
               }
               this.solution.add(new Click(s, diff));
            }
         }
         return true;
      }

      @Override
      protected int remaining() {
         int n = 0;
         for (Click c : this.solution) {
            n += Math.abs(c.btn());
         }
         return n;
      }

      @Override
      public Click clickFor(int slot) {
         for (Click c : this.solution) {
            if (c.slot() == slot) {
               // Positive: left click steps forward; negative: right click steps back.
               return new Click(slot, c.btn() > 0 ? 0 : 1);
            }
         }
         return null;
      }

      @Override
      public void predict(Click click) {
         for (int i = 0; i < this.solution.size(); i++) {
            Click c = this.solution.get(i);
            if (c.slot() == click.slot()) {
               int next = c.btn() + (click.btn() == 0 ? -1 : 1);
               if (next == 0) {
                  this.solution.remove(i);
               } else {
                  this.solution.set(i, new Click(c.slot(), next));
               }
               return;
            }
         }
      }

      @Override
      public void renderSlot(GuiGraphicsExtractor g, float x, float y, int index, Click click, int color) {
         TerminalSolvers.Config c = TerminalSolvers.c();
         int col = click.btn() > 0 ? TerminalSolvers.argb(c.rubixPositive, c.rubixPositiveAlpha) : TerminalSolvers.argb(c.rubixNegative, c.rubixNegativeAlpha);
         TerminalSolvers.drawSlot(g, x, y, col, 16, 16);
         TerminalSolvers.drawCenteredText(g, String.valueOf(click.btn()), x, y);
      }
   }

   public static final class StartsWith extends Term {
      private final Set<Integer> solved = new HashSet<>();
      private final Set<Integer> clicked = new HashSet<>();

      StartsWith() {
         super("Starts With", "^What starts with: '(\\w)'\\?$", 45, 7, 3);
      }

      @Override
      protected boolean update(Map<Integer, ItemStack> items, String title, int slot, ItemStack item) {
         Matcher m = this.title.matcher(title);
         if (!m.matches()) {
            return false;
         }
         String letter = m.group(1).toLowerCase(Locale.ROOT);
         if (this.clicked.remove(slot)) {
            this.solved.add(slot);
         }
         for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            ItemStack st = e.getValue();
            if (st.isEmpty() || this.solved.contains(e.getKey()) || !st.getHoverName().getString().toLowerCase(Locale.ROOT).startsWith(letter)) {
               continue;
            }
            if (!st.hasFoil() || naturalFoil(st)) {
               this.solution.add(new Click(e.getKey()));
            }
         }
         return true;
      }

      @Override
      public void onSlotClick(int slot) {
         this.clicked.add(slot);
      }

      @Override
      public Click clickFor(int slot) {
         return this.solved.contains(slot) ? null : super.clickFor(slot);
      }

      @Override
      public void reset() {
         super.reset();
         this.solved.clear();
         this.clicked.clear();
      }
   }
}
