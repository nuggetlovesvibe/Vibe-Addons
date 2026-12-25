package com.vibeaddons.features.experiments;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;

/**
 * Experimentation Table solvers: Chronomatron (remembers the flashed order), Ultrasequencer (remembers the numbered
 * order) and Superpairs (remembers every revealed item and marks pairs).
 */
public final class ExperimentSolver extends Feature {
   public static final ExperimentSolver INSTANCE = new ExperimentSolver();
   private enum Game { NONE, CHRONO, ULTRA, PAIRS }

   // Solving mechanism adapted from FishModDungeons' ExperimentSolver (Redfish247, CC0-1.0).
   private Game game = Game.NONE;
   private String lastTitle = "";
   private boolean remember = true;
   /** Last seen item per slot, to react only to slots that changed. */
   private final Map<Integer, ItemStack> prev = new HashMap<>();
   /** Chronomatron: the pattern as colours ("red", "lime"...), kept across rounds (each round adds one). */
   private final List<String> chrono = new ArrayList<>();
   /** Chronomatron: how many notes of this round you have clicked. */
   private int chronoPos;
   /** Chronomatron: how many notes of the pattern have been replayed so far this round. */
   private int chronoReplayed;
   /** Chronomatron: slot currently flashing (glinting terracotta), -1 when none. */
   private int chronoShowing = -1;
   /** Chronomatron: colour of each board slot this tick. */
   private final Map<Integer, String> chronoBoard = new HashMap<>();
   /** Chronomatron: slots still glinting from your last click when the replay started; ignored until they stop. */
   private final java.util.Set<Integer> chronoStale = new java.util.HashSet<>();
   /** Ultrasequencer: (number, slot), sorted by number when the clock appears. */
   private final List<int[]> ultra = new ArrayList<>();
   private final Map<Integer, ItemStack> pairsSeen = new LinkedHashMap<>();
   private int lastRevealed = -1;
   private final Map<Integer, Integer> pairColor = new HashMap<>();
   private int rounds;
   private int announced;

   private static final int FIRST = 0x6000FF00;
   private static final int FIRST_EDGE = 0xFF00FF00;
   private static final int SECOND = 0x50FFAA00;
   private static final int SECOND_EDGE = 0xFFFFAA00;
   private static final int MATCHED = 0xA055FF55;
   private static final int MATCH = 0xA0AA55FF;
   private static final int SINGLE = 0xA0FFFF55;
   private static final int POWERUP = 0xA055FFFF;

   private ExperimentSolver() {
      super("experimentsolver", "Experiment Solvers", "Solves Chronomatron, Ultrasequencer and Superpairs at the Experimentation Table", Category.MISC, false);
   }

   public static final class Config {
      private static Config instance;
      public boolean chronomatron = true;
      /** Also mark the slot after the next one (orange). Off: only the slot to click now. */
      public boolean showNext = false;
      public boolean ultrasequencer = true;
      public boolean ultraNumbers = true;
      public boolean superpairs = true;
      public boolean pairsShowItems = true;
      public boolean pairsHighlightMatches = true;
      public boolean pairsHighlightPowerups = true;
      public boolean pairsNames = true;
      public boolean pairsPanel = true;
      public boolean blockWrongClicks = true;
      public int overrideKey = 341;
      public boolean maxClicksMessage = true;
      public int chronoMaxRound = 12;
      public int ultraMaxRound = 9;

      public static Config get() {
         if (instance == null) instance = JsonConfig.load("experimentsolver", Config.class, Config::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("experimentsolver", this);
      }
   }

   private static Config c() {
      return Config.get();
   }

   @Override
   public String icon() {
      return "\u270e";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Experiment Solvers", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Header("Chronomatron"));
            this.rows.add(new Toggle("Solve Chronomatron", () -> c.chronomatron, v -> c.chronomatron = v));
            this.rows.add(new Toggle("Also show the one after (orange)", () -> c.showNext, v -> c.showNext = v));
            this.rows.add(new Header("Ultrasequencer"));
            this.rows.add(new Toggle("Solve Ultrasequencer", () -> c.ultrasequencer, v -> c.ultrasequencer = v));
            this.rows.add(new Toggle("Show numbers on slots", () -> c.ultraNumbers, v -> c.ultraNumbers = v));
            this.rows.add(new Header("Superpairs"));
            this.rows.add(new Toggle("Solve Superpairs", () -> c.superpairs, v -> c.superpairs = v));
            this.rows.add(new Toggle("Show hidden items", () -> c.pairsShowItems, v -> c.pairsShowItems = v));
            this.rows.add(new Toggle("Show item names", () -> c.pairsNames, v -> c.pairsNames = v));
            this.rows.add(new Toggle("Show Collected / Found panel", () -> c.pairsPanel, v -> c.pairsPanel = v));
            this.rows.add(new Toggle("Colour pairs by state", () -> c.pairsHighlightMatches, v -> c.pairsHighlightMatches = v));
            this.rows.add(new Toggle("Highlight power-ups (aqua)", () -> c.pairsHighlightPowerups, v -> c.pairsHighlightPowerups = v));
            this.rows.add(new Header("General"));
            this.rows.add(new Toggle("Block wrong clicks", () -> c.blockWrongClicks, v -> c.blockWrongClicks = v));
            this.rows.add(new KeyCapture("  Hold to allow any click", () -> c.overrideKey, v -> c.overrideKey = v));
            this.rows.add(new Toggle("Message at max clicks", () -> c.maxClicksMessage, v -> c.maxClicksMessage = v));
            this.rows.add(new Slider("  Chronomatron max round", 1, 20, 1, () -> c.chronoMaxRound, v -> c.chronoMaxRound = (int) v, v -> String.valueOf((int) v)));
            this.rows.add(new Slider("  Ultrasequencer max round", 1, 20, 1, () -> c.ultraMaxRound, v -> c.ultraMaxRound = (int) v, v -> String.valueOf((int) v)));
         }

         @Override
         protected void save() {
            c().save();
         }
      };
   }

   private boolean on(Game g) {
      Config c = c();
      return switch (g) {
         case CHRONO -> c.chronomatron;
         case ULTRA -> c.ultrasequencer;
         case PAIRS -> c.superpairs;
         default -> false;
      };
   }

   private static String id(ItemStack s) {
      return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
   }

   private static boolean top(Slot slot) {
      return slot.container != Minecraft.getInstance().player.getInventory();
   }

   private static boolean isTerracotta(ItemStack s) { return id(s).endsWith("terracotta"); }
   private static boolean isGlass(ItemStack s) { return id(s).endsWith("stained_glass"); }
   private static boolean isPane(ItemStack s) { return id(s).endsWith("stained_glass_pane"); }

   private static boolean isStatus(ItemStack st) {
      return st.is(Items.CLOCK) || st.is(Items.BOOKSHELF) || st.is(Items.CAULDRON)
         || (st.is(Items.GLOWSTONE) && !st.getHoverName().getString().equals("Enchanted Book"));
   }

   private static boolean isDye(ItemStack st) {
      return st.getItem() instanceof DyeItem || st.is(Items.INK_SAC) || st.is(Items.BONE_MEAL) || st.is(Items.LAPIS_LAZULI) || st.is(Items.COCOA_BEANS);
   }

   /** Ultrasequencer note: a dye named with its number. */
   private static boolean isNumbered(ItemStack st) {
      return !st.isEmpty() && (com.vibeaddons.core.util.Skyblock.strip(st.getHoverName().getString()).trim().matches("\\d+"));
   }

   private static boolean isPowerup(ItemStack st) {
      ItemLore lore = st.get(DataComponents.LORE);
      if (lore == null) return false;
      for (var l : lore.lines()) if (l.getString().toLowerCase().contains("powerup")) return true;
      return false;
   }

   private static boolean same(ItemStack a, ItemStack b) {
      return a.getItem() == b.getItem() && a.getHoverName().getString().equals(b.getHoverName().getString()) && a.getCount() == b.getCount()
         && java.util.Objects.equals(a.get(DataComponents.PROFILE), b.get(DataComponents.PROFILE));
   }

   private boolean active() {
      return this.isEnabled() && this.game != Game.NONE && this.on(this.game);
   }

   @Override
   public void init() {
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ContainerHooks.CLICKS.add((screen, e) -> {
         if (!this.active() || this.remember) return false;
         Slot h = ContainerHooks.hovered(screen);
         if (h == null || !top(h) || h.index >= 45) return false;
         if (this.game == Game.PAIRS) return false;
         Boolean right = this.isRight(h.index);
         if (right != null && !right && c().blockWrongClicks && !overrideHeld()) return true;
         this.onSlotClicked(h.index);
         return false;
      });
      net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> acs) {
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((sc, g, mx, my, pt) -> this.drawPanel(acs, g));
         }
      });
      ContainerHooks.SLOT_PRE.add((screen, g, slot) -> {
         if (!this.active() || !top(slot)) return;
         if (this.game != Game.PAIRS) {
            return; // Chronomatron / Ultrasequencer are drawn over the item in SLOT_POST

         }
         if (isGlass(slot.getItem()) || isPane(slot.getItem())) return;
         int fill = this.pairFill(slot.index);
         if (fill != 0) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, fill);
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.active() || !top(slot)) return;
         Config c = c();
         if (this.game == Game.PAIRS) {
            // hidden cards show the remembered item on a filled slot coloured by its pair state
            ItemStack seen = this.pairsSeen.get(slot.index);
            boolean hidden = isGlass(slot.getItem()) || isPane(slot.getItem());
            if (!hidden) return; // revealed cards are filled behind the item in SLOT_PRE
            int fill = this.pairFill(slot.index);
            if (seen != null && c.pairsShowItems) {
               g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xF0101018);
               if (fill != 0) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, fill);
               g.item(seen, slot.x, slot.y);
               if (c.pairsNames) {
                  String n = com.vibeaddons.core.util.Skyblock.strip(seen.getHoverName().getString()).trim();
                  if (n.length() > 12) n = n.substring(0, 12);
                  g.pose().pushMatrix();
                  g.pose().translate(slot.x + 1, slot.y + 12);
                  g.pose().scale(0.5f, 0.5f);
                  g.text(Minecraft.getInstance().font, n, 0, 0, 0xFFFFFFFF, true);
                  g.pose().popMatrix();
               }
            } else if (fill != 0) {
               g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, fill);
            }
            return;
         }
         // Chronomatron / Ultrasequencer: strong fill + border over the slot to click next (and the one after)
         int col = this.colorFor(slot.index);
         if (col != 0) {
            int edge = col == FIRST ? FIRST_EDGE : SECOND_EDGE;
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, col);
            g.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y, edge);
            g.fill(slot.x - 1, slot.y + 16, slot.x + 17, slot.y + 17, edge);
            g.fill(slot.x - 1, slot.y, slot.x, slot.y + 16, edge);
            g.fill(slot.x + 16, slot.y, slot.x + 17, slot.y + 16, edge);
         }
         if (this.game == Game.ULTRA && !this.remember && c.ultraNumbers) {
            for (int[] u : this.ultra) {
               if (u[1] == slot.index) g.text(Minecraft.getInstance().font, String.valueOf(u[0]), slot.x + 1, slot.y + 1, 0xFFFFFFFF, true);
            }
         }
      });
   }

   /** Superpairs fill: green = pair completed, purple = both found but not completed, yellow = only one found. */
   private int pairFill(int idx) {
      int pc = this.pairColor.getOrDefault(idx, 0);
      if (pc != 0) return pc;
      return c().pairsHighlightMatches && this.pairsSeen.containsKey(idx) ? SINGLE : 0;
   }

   /** Popout beside the Superpairs menu: collected pairs and single items found so far. */
   private void drawPanel(AbstractContainerScreen<?> s, net.minecraft.client.gui.GuiGraphicsExtractor g) {
      if (!this.active() || this.game != Game.PAIRS || !c().pairsPanel) return;
      Map<String, Integer> collected = new LinkedHashMap<>();
      Map<String, Integer> singles = new LinkedHashMap<>();
      for (Map.Entry<Integer, ItemStack> e : this.pairsSeen.entrySet()) {
         String n = com.vibeaddons.core.util.Skyblock.strip(e.getValue().getHoverName().getString()).trim();
         int pc = this.pairColor.getOrDefault(e.getKey(), 0);
         if (pc == MATCHED) collected.merge(n, 1, Integer::sum);
         else if (pc != MATCH) singles.merge(n, 1, Integer::sum);
      }
      var font = Minecraft.getInstance().font;
      List<String> lines = new ArrayList<>();
      lines.add("\u00a7a\u00a7lCollected");
      if (collected.isEmpty()) lines.add("\u00a78  none yet");
      collected.forEach((n, k) -> lines.add("\u00a77  " + n + (k > 2 ? " \u00a78x" + k / 2 : "")));
      lines.add("");
      lines.add("\u00a7e\u00a7lFound (singular)");
      if (singles.isEmpty()) lines.add("\u00a78  none yet");
      singles.forEach((n, k) -> lines.add("\u00a77  " + n + (k > 1 ? " \u00a78x" + k : "")));
      int w = 0;
      for (String l : lines) w = Math.max(w, font.width(l));
      int x = ContainerHooks.left(s) + s.imageWidth + 6, y = ContainerHooks.top(s);
      if (x + w + 12 > s.width) x = Math.max(2, ContainerHooks.left(s) - w - 18);
      int h = lines.size() * 10 + 8;
      g.fill(x, y, x + w + 12, y + h, 0xD0101018);
      g.fill(x, y, x + 2, y + h, 0xFFAA55FF);
      for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + 7, y + 5 + i * 10, 0xFFFFFFFF, true);
   }

   /** null = no solution known, else whether this slot is the next correct one. */
   private Boolean isRight(int idx) {
      if (this.game == Game.CHRONO) return this.chronoPos >= this.chrono.size() ? null : this.chrono.get(this.chronoPos).equals(this.chronoBoard.get(idx));
      if (this.game == Game.ULTRA) return this.ultra.isEmpty() ? null : this.ultra.get(0)[1] == idx;
      return null;
   }

   private void onSlotClicked(int idx) {
      if (this.game == Game.CHRONO && this.chronoPos < this.chrono.size() && this.chrono.get(this.chronoPos).equals(this.chronoBoard.get(idx))) this.chronoPos++;
      if (this.game == Game.ULTRA && !this.ultra.isEmpty() && this.ultra.get(0)[1] == idx) this.ultra.remove(0);
   }

   private static boolean overrideHeld() {
      int k = c().overrideKey;
      return k > 0 && com.vibeaddons.core.util.Compat.keyDown(k);
   }

   private void roundDone() {
      this.rounds++;
      int max = this.game == Game.CHRONO ? c().chronoMaxRound : c().ultraMaxRound;
      if (!c().maxClicksMessage || this.rounds < max || this.announced >= max) return;
      this.announced = max;
      String name = this.game == Game.CHRONO ? "Chronomatron" : "Ultrasequencer";
      var p = Minecraft.getInstance().player;
      if (p != null) p.sendSystemMessage(Component.literal("\u00a7d[Vibe Addons] \u00a7a" + name + ": max clicks reached (round " + this.rounds + "), you can leave now!"));
      Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.0f));
   }

   private void reset() {
      this.remember = true;
      this.prev.clear();
      this.chrono.clear();
      this.chronoPos = 0;
      this.chronoReplayed = 0;
      this.chronoShowing = -1;
      this.chronoBoard.clear();
      this.chronoStale.clear();
      this.ultra.clear();
      this.pairsSeen.clear();
      this.lastRevealed = -1;
      this.pairColor.clear();
      this.rounds = 0;
      this.announced = 0;
   }

   private void tick(Minecraft mc) {
      AbstractContainerScreen<?> screen = mc.gui.screen() instanceof AbstractContainerScreen<?> s ? s : null;
      String title = screen == null ? "" : com.vibeaddons.core.util.Skyblock.strip(screen.getTitle().getString());
      if (!title.equals(this.lastTitle)) {
         this.lastTitle = title;
         this.reset();
         if (title.startsWith("Chronomatron (")) this.game = Game.CHRONO;
         else if (title.startsWith("Ultrasequencer (")) this.game = Game.ULTRA;
         else if (title.startsWith("Superpairs (")) this.game = Game.PAIRS;
         else this.game = Game.NONE;
      }
      if (screen == null || !this.active()) return;
      if (this.game == Game.CHRONO) {
         this.chronoTick(screen);
         return;
      }
      for (Slot slot : screen.getMenu().slots) {
         if (!top(slot)) continue;
         ItemStack st = slot.getItem();
         ItemStack old = this.prev.get(slot.index);
         if (old != null && ItemStack.matches(old, st)) continue;
         this.prev.put(slot.index, st.copy());
         this.onUpdate(screen, slot, st);
      }
   }

   private void onUpdate(AbstractContainerScreen<?> screen, Slot slot, ItemStack st) {
      if (!this.remember && st.is(Items.GLOWSTONE)) this.remember = true;
      if (this.remember && st.is(Items.CLOCK)) {
         this.remember = false;
         if (this.game != Game.PAIRS) this.roundDone();
      }
      switch (this.game) {
         case ULTRA -> {
            if (st.is(Items.CLOCK)) {
               this.ultra.sort((x, y) -> Integer.compare(x[0], y[0]));
            } else if (this.remember && (st.is(Items.GLOWSTONE) || isNumbered(st))) {
               // the numbers can arrive after the glowstone: rebuild on every change while they are shown
               this.ultra.clear();
               for (Slot s : screen.getMenu().slots) {
                  if (top(s) && s.index < 45 && isNumbered(s.getItem())) this.ultra.add(new int[] {s.getItem().getCount(), s.index});
               }
            }
         }
         case PAIRS -> {
            if (isStatus(st)) return;
            if (isPowerup(st)) {
               if (c().pairsHighlightPowerups) this.pairColor.put(slot.index, POWERUP);
               return;
            }
            if (isGlass(st) || isPane(st) || st.isEmpty()) return;
            ItemStack last = this.pairsSeen.get(this.lastRevealed);
            boolean hl = c().pairsHighlightMatches;
            if (this.lastRevealed != slot.index && last != null && same(st, last) && hl) {
               this.pairColor.put(slot.index, MATCHED);
               this.pairColor.put(this.lastRevealed, MATCHED);
            }
            for (Map.Entry<Integer, ItemStack> e : this.pairsSeen.entrySet()) {
               if (hl && !this.pairColor.containsKey(slot.index) && e.getKey() != slot.index && same(st, e.getValue())) {
                  this.pairColor.put(slot.index, MATCH);
                  this.pairColor.put(e.getKey(), MATCH);
               }
            }
            this.pairsSeen.put(slot.index, st.copy());
            this.lastRevealed = slot.index;
         }
         default -> {
         }
      }
   }

   /** "red" for red_stained_glass / red_terracotta, null for anything that isn't a board colour. */
   private static String colour(ItemStack st) {
      if (st.isEmpty()) return null;
      String p = id(st);
      if (p.endsWith("_stained_glass")) return p.substring(0, p.length() - "_stained_glass".length());
      if (p.endsWith("_terracotta") && !p.endsWith("glazed_terracotta")) return p.substring(0, p.length() - "_terracotta".length());
      return null;
   }

   /**
    * Chronomatron. A note flashes as its colour turning into glinting terracotta. Every round replays the whole pattern
    * and adds one note at the end, so the pattern is kept between rounds: replayed flashes are counted, and the first
    * flash past the end of what we know is the new note. Status item (slot 49): glowstone "Remember the pattern!" while
    * it plays, clock "Timer: ..." while you click.
    */
   private void chronoTick(AbstractContainerScreen<?> screen) {
      ItemStack status = ItemStack.EMPTY;
      this.chronoBoard.clear();
      for (Slot slot : screen.getMenu().slots) {
         if (!top(slot)) continue;
         if (slot.index == 49) status = slot.getItem();
         else if (slot.index >= 9 && slot.index < 45) {
            String c = colour(slot.getItem());
            if (c != null) this.chronoBoard.put(slot.index, c);
         }
      }
      String sName = Skyblock.strip(status.getHoverName().getString());
      boolean timer = status.is(Items.CLOCK) || sName.startsWith("Timer");
      boolean replay = status.is(Items.GLOWSTONE) || sName.contains("Remember");
      if (replay && !this.remember) {
         // next round: the game replays the pattern from the start
         this.remember = true;
         this.chronoReplayed = 0;
         this.chronoShowing = -1;
         this.chronoPos = 0;
         this.chronoStale.clear();
         for (Slot slot : screen.getMenu().slots) {
            if (top(slot) && this.chronoBoard.containsKey(slot.index) && slot.getItem().hasFoil()) this.chronoStale.add(slot.index);
         }
      }
      if (timer && this.remember) {
         this.remember = false;
         this.chronoPos = 0;
         this.roundDone();
         return;
      }
      if (!this.remember) return;
      if (this.chronoShowing >= 0) {
         Slot s = screen.getMenu().slots.get(this.chronoShowing);
         if (!s.getItem().hasFoil()) this.chronoShowing = -1;
         return;
      }
      for (Slot slot : screen.getMenu().slots) {
         if (!top(slot) || slot.index < 9 || slot.index >= 45) continue;
         ItemStack st = slot.getItem();
         String c = colour(st);
         if (c == null || !st.hasFoil()) {
            this.chronoStale.remove(slot.index);
            continue;
         }
         if (this.chronoStale.contains(slot.index)) continue;
         if (this.chrono.size() <= this.chronoReplayed) this.chrono.add(c);
         this.chronoReplayed++;
         this.chronoShowing = slot.index;
         break;
      }
   }

   /** The slot to mark for the pattern's note at {@code pos}: the first board slot of that colour, or -1. */
   private int chronoSlot(int pos) {
      if (pos < 0 || pos >= this.chrono.size()) return -1;
      String want = this.chrono.get(pos);
      int best = -1;
      for (Map.Entry<Integer, String> e : this.chronoBoard.entrySet()) {
         if (want.equals(e.getValue()) && (best < 0 || e.getKey() < best)) best = e.getKey();
      }
      return best;
   }

   private int colorFor(int idx) {
      boolean next2 = c().showNext;
      return switch (this.game) {
         case CHRONO -> this.remember ? 0
            : this.chronoSlot(this.chronoPos) == idx ? FIRST
            : next2 && this.chronoSlot(this.chronoPos + 1) == idx ? SECOND : 0;
         case ULTRA -> this.remember ? 0
            : !this.ultra.isEmpty() && this.ultra.get(0)[1] == idx ? FIRST
            : next2 && this.ultra.size() > 1 && this.ultra.get(1)[1] == idx ? SECOND : 0;
         case PAIRS -> this.pairColor.getOrDefault(idx, 0);
         default -> 0;
      };
   }
}
