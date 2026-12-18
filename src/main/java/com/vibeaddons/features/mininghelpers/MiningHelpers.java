package com.vibeaddons.features.mininghelpers;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.TabLines;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Fossil Excavator solver, Ghost + Creeper highlight, Mining Event display. */
public final class MiningHelpers {
   private MiningHelpers() {
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos events = new HudPos(0.01F, 0.55F);

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("miningHelpers", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("miningHelpers", this);
      }
   }

   /** Ghost + Creeper Highlight in the Dwarven Mines. */
   public static final class Ghosts extends Feature {
      public static final Ghosts INSTANCE = new Ghosts();

      private Ghosts() {
         super("ghosthighlight", "Ghost & Creeper Highlight", "Dwarven Mines: outlines Ghosts (invisible, in the Mist) in blue and Creepers in green, through walls", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "👻";
      }

      @Override
      public void init() {
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            if (!this.isEnabled() || !Skyblock.inSkyblock()) return;
            String a = Skyblock.area();
            String tab = TabLines.find("Area:");
            if (!(tab != null && tab.contains("Dwarven Mines") || a.contains("Mist") || a.contains("Gunpowder"))) return;
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.level == null || mc.player == null) return;
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               for (Creeper c : mc.level.getEntitiesOfClass(Creeper.class, mc.player.getBoundingBox().inflate(48.0), Creeper::isAlive)) {
                  boolean ghost = c.isInvisible() || c.isPowered();
                  int col = ghost ? 0xFF55AAFF : 0xFF55FF55;
                  AABB box = c.getBoundingBox().move(c.getPosition(pt).subtract(c.position()));
                  WorldBoxes.outline(ctx, box, col, 2.0F, true);
                  if (ghost) WorldBoxes.text(ctx, c.getPosition(pt).add(0, c.getBbHeight() + 0.5, 0), "Ghost", col & 0xFFFFFF, 1.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Mining Event Display: the active and next mining events from the tab list. */
   public static final class Events extends Feature {
      public static final Events INSTANCE = new Events();

      private Events() {
         super("miningevents", "Mining Event Display", "Shows the live Dwarven Mines / Crystal Hollows event (2x Powder, Gone with the Wind, Goblin Raid...) from the sidebar, with its time left, kills and zone", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "★";
      }

      @Override
      public void init() {
         TextHud.register("Mining Events", "miningevents", () -> Cfg.get().events, new HudPos(0.01F, 0.55F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 140, preview -> {
            List<String> out = sidebarEvent();
            if (out.isEmpty()) out.addAll(TabLines.widget("Event:"));
            if (out.isEmpty()) out.addAll(TabLines.widget("Events:"));
            if (out.isEmpty()) {
               for (String l : TabLines.lines()) {
                  String p = Skyblock.strip(l);
                  if (p.contains("Event:") || p.contains("Ends In:") || p.contains("Starts In:")) out.add(l.trim());
               }
            }
            if (out.isEmpty() && preview) return List.of("§6Event: §b2x Powder", "§7Ends In: §e12m 30s");
            return out;
         });
      }

      private static final java.util.regex.Pattern NON_ASCII = java.util.regex.Pattern.compile("[^\\x21-\\x7E]");

      /** Event block of the sidebar: the "Event:" line plus the info lines Hypixel puts under it (time left, zone, kills...). */
      private static List<String> sidebarEvent() {
         List<String> out = new ArrayList<>();
         try {
            List<String> lines = com.vibeaddons.features.tunnelmaps.Area.sidebarLines();
            for (int i = 0; i < lines.size(); i++) {
               if (!squash(lines.get(i)).startsWith("event:")) continue;
               out.add(lines.get(i).trim());
               for (int j = i + 1; j < lines.size() && out.size() < 6; j++) {
                  String sq = squash(lines.get(j));
                  if (sq.isEmpty() || !isEventInfo(sq)) break;
                  out.add(lines.get(j).trim());
               }
               break;
            }
         } catch (Throwable ignored) {
         }
         return out;
      }

      private static boolean isEventInfo(String sq) {
         return sq.startsWith("remaining") || sq.startsWith("endsin") || sq.startsWith("startsin") || sq.startsWith("zone")
               || sq.startsWith("your") || sq.startsWith("kills") || sq.startsWith("goblins") || sq.startsWith("progress")
               || sq.startsWith("rank") || sq.startsWith("participants") || sq.startsWith("time") || Character.isDigit(sq.charAt(0));
      }

      /** Lowercase, colour codes and every non-ASCII filler glyph / space removed (Hypixel splits sidebar words with hidden glyphs). */
      private static String squash(String line) {
         return NON_ASCII.matcher(Skyblock.strip(line)).replaceAll("").toLowerCase(java.util.Locale.ROOT);
      }
   }
}
