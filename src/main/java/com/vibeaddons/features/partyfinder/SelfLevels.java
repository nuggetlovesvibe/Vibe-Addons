package com.vibeaddons.features.partyfinder;

import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.TabLines;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * Detects your own class and Catacombs level for the Party Finder modules. The game wins: the Dungeon Hub tab list and
 * Hypixel's Dungeoneering menu for the level; chat, menus and the dungeon tab list for the class. Your Hypixel API key,
 * if set, fills in what the game hasn't shown yet.
 */
final class SelfLevels {
   private static final Pattern CATACOMBS = Pattern.compile("^(?:The )?Catacombs (?:(\\d{1,2})|([IVXL]+))(?::.*| ✯)?$");
   /** The level came from the game this session, which is newer than the API's. */
   private static boolean fromGame;
   private static int ticks;

   private SelfLevels() {
   }

   private static boolean wanted() {
      return PartyFinderHelper.c().autoClass && (PartyFinderHelper.INSTANCE.isEnabled() || PartyFinderOverlay.INSTANCE.isEnabled());
   }

   static void tick(Minecraft mc) {
      if (++ticks % 20 != 0 || mc.player == null || !wanted() || !Skyblock.inSkyblock()) {
         return;
      }
      if (Dungeon.inDungeon()) {
         Dungeon.Teammate me = Dungeon.teammate(PartyQueue.self());
         if (me != null) {
            PartyQueue.setClass(me.clazz());
         }
         return;
      }
      for (String l : TabLines.widget("Dungeons:")) {
         game(catacombs(Skyblock.strip(l)));
      }
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) {
         return;
      }
      String title = s.getTitle().getString();
      if (title.startsWith("Dungeoneering")) {
         for (Slot slot : s.getMenu().slots) {
            if (!slot.getItem().isEmpty()) {
               game(catacombs(Skyblock.strip(slot.getItem().getHoverName().getString())));
            }
         }
      } else if (title.equals("Party Finder") || title.equals("Catacombs Gate")) {
         fromApi();
      }
   }

   private static void game(int level) {
      if (level > 0) {
         fromGame = true;
         setLevel(level);
      }
   }

   private static void fromApi() {
      HypixelStats.Result r = HypixelStats.peek(PartyQueue.self());
      if (r == null || r.stats() == null) {
         return;
      }
      if (!fromGame && r.stats().cata() >= 1) {
         setLevel((int)r.stats().cata());
      }
      String c = r.stats().selectedClass();
      if (PartyQueue.Saved.get().clazz.isEmpty() && !c.isEmpty()) {
         PartyQueue.setClass(c.substring(0, 1).toUpperCase(Locale.ROOT) + c.substring(1));
      }
   }

   /** Your entry in a Party Finder listing. It can be out of date, so it only counts while your class is unknown. */
   static void fromParty(FinderParty p) {
      if (PartyQueue.Saved.get().clazz.isEmpty()) {
         for (FinderParty.Member m : p.members()) {
            if (m.name().equalsIgnoreCase(PartyQueue.self())) {
               PartyQueue.setClass(m.clazz());
            }
         }
      }
   }

   private static void setLevel(int level) {
      PartyFinderHelper.Config c = PartyFinderHelper.c();
      if (c.catacombsLevel != level) {
         c.catacombsLevel = level;
         c.save();
      }
   }

   static void setAuto(boolean on) {
      PartyFinderHelper.c().autoClass = on;
      if (on) {
         fromGame = false;
         PartyQueue.setClass(PartyQueue.Saved.get().clazz);
      }
   }

   /** Settings row text, with what was detected. */
   static String label() {
      PartyFinderHelper.Config c = PartyFinderHelper.c();
      if (!c.autoClass) {
         return "Detect your class and Catacombs level";
      }
      String clazz = PartyQueue.Saved.get().clazz;
      return "Detect your class and level (" + (clazz.isEmpty() ? "class not seen yet" : clazz) + ", "
         + (c.catacombsLevel > 0 ? "Cata " + c.catacombsLevel : "Cata not seen yet") + ")";
   }

   /** The level in "Catacombs 37: 45%" or "The Catacombs XXXVII", 0 when the text is something else. */
   static int catacombs(String text) {
      Matcher m = CATACOMBS.matcher(text.trim());
      if (!m.matches()) {
         return 0;
      }
      if (m.group(1) != null) {
         return Integer.parseInt(m.group(1));
      }
      int sum = 0;
      int last = 0;
      for (int i = m.group(2).length() - 1; i >= 0; i--) {
         int v = switch (m.group(2).charAt(i)) {
            case 'L' -> 50;
            case 'X' -> 10;
            case 'V' -> 5;
            default -> 1;
         };
         sum += v < last ? -v : v;
         last = Math.max(last, v);
      }
      return sum;
   }
}
