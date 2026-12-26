package com.vibeaddons.features.croesus;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeFiles;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemtools.ItemStore;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Croesus's list of runs: which are unopened, and which already had a Kismet Feather used. */
final class CroesusRuns {
   enum State {
      OPENED, UNOPENED, UNOPENED_NO_KISMET
   }

   private static final Pattern UNOPENED = Pattern.compile("(?i)^No Chests? Opened.*");
   private static final Pattern OPENED = Pattern.compile("(?i)^(Opened Chests?:.*|No more Chests? to open.*)");
   private static final Pattern REROLLED = Pattern.compile("(?i).*already rerolled.*");
   private static final Pattern PAGE = Pattern.compile("Page (\\d+)");
   private static final int PER_PAGE = 28;
   private static final Gson GSON = new Gson();
   /** Per account and SkyBlock profile. */
   private static Map<String, RunLog> logs;
   /** The run last clicked in Croesus's list, or -1. */
   private static int clicked = -1;
   /** The world a run just ended in: chests opened there belong to the newest run. */
   private static WeakReference<Object> endedIn = new WeakReference<>(null);

   private CroesusRuns() {
   }

   static void init() {
      ChatBus.listen((message, overlay) -> {
         if (overlay || !ChestProfit.INSTANCE.isEnabled()) {
            return;
         }
         String l = Skyblock.strip(message.getString()).trim();
         Object level = Minecraft.getInstance().level;
         if ((l.equals("> EXTRA STATS <") || l.equals("KUUDRA DOWN!")) && level != null && endedIn.get() != level) {
            endedIn = new WeakReference<>(level);
            clicked = -1;
            log().finished();
            save();
         }
      });
   }

   /** Null when the lore isn't a run in Croesus's list, else whether its chests were opened. */
   static Boolean opened(List<String> lore) {
      Boolean out = null;
      for (String raw : lore) {
         String l = Skyblock.strip(raw).trim();
         if (OPENED.matcher(l).matches()) {
            return true;
         }
         if (UNOPENED.matcher(l).matches()) {
            out = false;
         }
      }
      return out;
   }

   /** Name plus floor line: all a run shows that never changes. */
   static String floor(String name, List<String> lore) {
      for (String raw : lore) {
         String l = Skyblock.strip(raw).trim();
         if (l.contains("Floor") || l.contains("Tier")) {
            return name + " " + l;
         }
      }
      return name;
   }

   /** Reads the open menu. Slot → state, empty when it isn't Croesus's list. */
   static Map<Integer, State> read(AbstractContainerScreen<?> s) {
      Map<Integer, State> out = new HashMap<>();
      Map<Integer, RunLog.Seen> seen = new HashMap<>();
      int page = 1;
      boolean more = false;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) {
            continue;
         }
         ItemStack st = slot.getItem();
         String name = Skyblock.strip(st.getHoverName().getString()).trim();
         List<String> lore = ItemData.lore(st);
         if (name.equals("Next Page")) {
            more = true;
            page = page(lore, page + 1) - 1;
         } else if (name.equals("Previous Page")) {
            page = page(lore, page - 1) + 1;
         }
         Boolean opened = opened(lore);
         if (opened != null) {
            out.put(slot.index, opened ? State.OPENED : State.UNOPENED_NO_KISMET);
            int cell = cell(slot.index);
            if (cell >= 0) {
               seen.put(cell, new RunLog.Seen(floor(name, lore), opened));
            }
         }
      }
      if (seen.isEmpty()) {
         return out;
      }
      int offset = (Math.max(1, page) - 1) * PER_PAGE;
      Map<Integer, RunLog.Seen> placed = new HashMap<>();
      seen.forEach((cell, run) -> placed.put(offset + cell, run));
      RunLog log = log();
      if (log.sync(placed, !more)) {
         save();
      }
      out.replaceAll((slot, state) -> {
         int cell = cell(slot);
         return state == State.UNOPENED_NO_KISMET && cell >= 0 && log.kismet(offset + cell) ? State.UNOPENED : state;
      });
      pageOffset = offset;
      return out;
   }

   private static int pageOffset;

   /** A run in the list was clicked: the chests opened next are its. */
   static void click(int slot) {
      int cell = cell(slot);
      clicked = cell < 0 ? -1 : pageOffset + cell;
   }

   /** An open reward chest: remembers the run's kismet if the reroll button says it is used up. */
   static void chest(AbstractContainerScreen<?> s) {
      Object level = Minecraft.getInstance().level;
      int run = level != null && endedIn.get() == level ? 0 : clicked;
      if (run < 0) {
         return;
      }
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) {
            continue;
         }
         for (String l : ItemData.lore(slot.getItem())) {
            if (REROLLED.matcher(Skyblock.strip(l)).matches()) {
               if (log().markKismet(run)) {
                  save();
               }
               return;
            }
         }
      }
   }

   /** Position in the menu's 7x4 grid of runs, or -1. */
   static int cell(int slot) {
      int row = slot / 9 - 1, col = slot % 9 - 1;
      return row < 0 || row > 3 || col < 0 || col > 6 ? -1 : row * 7 + col;
   }

   private static int page(List<String> lore, int fallback) {
      for (String l : lore) {
         Matcher m = PAGE.matcher(Skyblock.strip(l));
         if (m.find()) {
            return Integer.parseInt(m.group(1));
         }
      }
      return fallback;
   }

   private static Path file() {
      return FeatureConfig.dir().resolve("croesus_runs.json");
   }

   private static RunLog log() {
      if (logs == null) {
         try {
            if (Files.exists(file())) {
               logs = GSON.fromJson(Files.readString(file()), new TypeToken<HashMap<String, RunLog>>() { }.getType());
            }
         } catch (Exception ignored) {
         }
         if (logs == null) {
            logs = new HashMap<>();
         }
         logs.values().removeIf(l -> l == null || l.runs == null || l.runs.contains(null));
      }
      return logs.computeIfAbsent(ItemStore.profileKey(), k -> new RunLog());
   }

   private static void save() {
      try {
         Files.createDirectories(FeatureConfig.dir());
         SafeFiles.writeString(file(), GSON.toJson(logs));
      } catch (Exception ignored) {
      }
   }
}
