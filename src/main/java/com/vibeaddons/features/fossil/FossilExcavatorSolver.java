package com.vibeaddons.features.fossil;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * Fossil Excavator Solver: highlights the best tile to dig next, shows the chance it hits a fossil, and lists the
 * fossil types still possible. Ported from SkyHanni (LGPL-2.1).
 */
public final class FossilExcavatorSolver extends Feature {
   public static final FossilExcavatorSolver INSTANCE = new FossilExcavatorSolver();
   private static final Pattern CHARGES = Pattern.compile("Chisel Charges Remaining: (\\d+)");
   private static final Pattern PROGRESS = Pattern.compile("Fossil Excavation Progress: ([\\d.]+%)");

   private List<String> lastNames = List.of();
   private String percentage;
   private int maxCharges;
   private int charges;
   private FossilSolver.Result result;
   /** Slot of the shown hint, cleared once clicked until the board updates. */
   private int hint = -1;

   private FossilExcavatorSolver() {
      // id kept from the old heuristic solver so its on/off state carries over
      super("fossilsolver", "Fossil Excavator Solver", "Fossil Excavator: highlights the best tile to dig next, its chance to hit a fossil, and the fossils still possible", Category.MINING, false);
   }

   public static final class Config {
      private static Config instance;
      public boolean showPercentage = true;
      public boolean showPanel = true;

      public static Config get() {
         if (instance == null) instance = JsonConfig.load("fossilsolver", Config.class, Config::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("fossilsolver", this);
      }
   }

   /** Slot of the solver's current hint on the dig board, or -1. */
   public int hintSlot() {
      return this.isEnabled() ? this.hint : -1;
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Fossil Excavator Solver", parent) {
         @Override
         protected void buildRows() {
            Config c = Config.get();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Toggle("Show chance on the tile", () -> c.showPercentage, v -> c.showPercentage = v));
            this.rows.add(new Toggle("Show info panel", () -> c.showPanel, v -> c.showPanel = v));
         }

         @Override
         protected void save() {
            Config.get().save();
         }
      };
   }

   private void clear() {
      this.lastNames = List.of();
      this.percentage = null;
      this.maxCharges = 0;
      this.charges = 0;
      this.result = null;
      this.hint = -1;
   }

   private boolean onBoard(Screen s) {
      return this.isEnabled() && Excavator.isExcavator(s) && !Excavator.inStartMenu(s);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ContainerHooks.CLOSE.add(this::clear);
      ContainerHooks.SLOT_INPUTS.add((screen, slot, button, input) -> {
         if (slot == this.hint && this.onBoard(screen)) {
            this.hint = -1;
         }
         return false;
      });
      ContainerHooks.SLOT_PRE.add((screen, g, slot) -> {
         if (this.hint < 0 || slot.index != this.hint || !Excavator.top(slot) || !this.onBoard(screen)) return;
         g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x9055FF55);
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (this.hint < 0 || slot.index != this.hint || !Excavator.top(slot) || !this.onBoard(screen)) return;
         if (!Config.get().showPercentage || this.result == null) return;
         String t = String.format(Locale.ROOT, "%.1f%%", this.result.chance() * 100);
         var font = Minecraft.getInstance().font;
         g.pose().pushMatrix();
         g.pose().translate(slot.x + 17, slot.y + 12);
         g.pose().scale(0.5F, 0.5F);
         g.text(font, t, -font.width(t), 0, 0xFF00AA00, true);
         g.pose().popMatrix();
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> acs) {
            ScreenEvents.afterExtract(screen).register((sc, g, mx, my, pt) -> {
               try {
                  this.drawPanel(acs, g);
               } catch (Throwable ignored) {
               }
            });
         }
      });
   }

   private void tick(Minecraft mc) {
      Screen s = mc.gui.screen();
      if (!this.onBoard(s)) {
         return;
      }
      AbstractContainerScreen<?> cs = (AbstractContainerScreen<?>) s;
      List<String> names = new ArrayList<>();
      for (Slot slot : cs.getMenu().slots) {
         if (Excavator.top(slot)) names.add(Excavator.name(slot.getItem()));
      }
      if (names.equals(this.lastNames)) {
         return;
      }
      this.lastNames = names;
      Set<Integer> fossil = new HashSet<>();
      Set<Integer> dirt = new HashSet<>();
      boolean chargesFound = false;
      for (Slot slot : cs.getMenu().slots) {
         if (!Excavator.top(slot) || slot.index >= FossilSolver.W * FossilSolver.H) continue;
         String n = Excavator.name(slot.getItem());
         boolean isFossil = n.equals("Fossil");
         if (n.equals("Dirt")) dirt.add(slot.index);
         else if (isFossil) fossil.add(slot.index);
         else continue;
         if (!chargesFound || isFossil && this.percentage == null) {
            for (String line : ItemData.lore(slot.getItem())) {
               String l = Skyblock.strip(line);
               Matcher m = CHARGES.matcher(l);
               if (!chargesFound && m.find()) {
                  this.charges = Integer.parseInt(m.group(1));
                  if (this.maxCharges == 0) this.maxCharges = this.charges;
                  chargesFound = true;
               }
               Matcher p = PROGRESS.matcher(l);
               if (isFossil && this.percentage == null && p.find()) this.percentage = p.group(1);
            }
         }
      }
      if (fossil.isEmpty() && dirt.isEmpty()) {
         return; // board not loaded yet
      }
      this.result = FossilSolver.solve(fossil, dirt, this.percentage, this.maxCharges);
      this.hint = this.result.state() == FossilSolver.State.NEXT ? this.result.slot() : -1;
   }

   private void drawPanel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (!Config.get().showPanel || !this.onBoard(s) || this.result == null) return;
      List<String> lines = new ArrayList<>();
      lines.add("§e§lExcavator Solver");
      switch (this.result.state()) {
         case DONE -> lines.add("§aFossil found, get all the loot you can.");
         case IMPOSSIBLE -> lines.add("§cNo possible fossils on board.");
         default -> lines.add("§ePossible fossils remaining: §a" + this.result.placements());
      }
      lines.add("§eCharges remaining: §a" + this.charges);
      if (!this.result.types().isEmpty()) {
         lines.add("§ePossible fossil types:");
         for (FossilSolver.Type t : this.result.types()) lines.add("§7- " + t.displayName);
      }
      var font = Minecraft.getInstance().font;
      int w = 0;
      for (String l : lines) w = Math.max(w, font.width(l));
      int x = ContainerHooks.left(s) - w - 18, y = ContainerHooks.top(s);
      if (x < 2) x = ContainerHooks.left(s) + s.imageWidth + 6;
      int h = lines.size() * 10 + 8;
      g.fill(x, y, x + w + 12, y + h, 0xD0101018);
      g.fill(x, y, x + 2, y + h, 0xFF55FF55);
      for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + 7, y + 5 + i * 10, 0xFFFFFFFF, true);
   }
}
