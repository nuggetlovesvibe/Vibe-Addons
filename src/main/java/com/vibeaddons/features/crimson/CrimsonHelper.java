package com.vibeaddons.features.crimson;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.TabLines;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.List;

/** Crimson Isle Reputation + daily faction quest helper, from the tab list and sidebar. */
public final class CrimsonHelper extends Feature {
   public static final CrimsonHelper INSTANCE = new CrimsonHelper();

   private CrimsonHelper() {
      super("crimsonquests", "Reputation & Quest Helper", "Crimson Isle: shows your faction reputation and today's faction quests (done ones ticked) on screen", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "♨";
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.01F, 0.35F);

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("crimsonquests", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("crimsonquests", this);
      }
   }

   static boolean onIsle() {
      String tab = TabLines.find("Area:");
      return tab != null && tab.contains("Crimson Isle");
   }

   @Override
   public void init() {
      TextHud.register("Reputation & Quests", "crimsonquests", () -> Cfg.get().pos, new HudPos(0.01F, 0.35F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 150, preview -> {
         List<String> out = new ArrayList<>();
         if (onIsle()) {
            for (String l : Area.sidebarLines()) {
               if (Skyblock.strip(l).contains("Reputation")) out.add(l.trim());
            }
            for (String l : TabLines.lines()) {
               String p = Skyblock.strip(l);
               if (p.contains("Reputation") && !out.contains(l.trim())) out.add(l.trim());
            }
            out.addAll(TabLines.widget("Faction Quests"));
         }
         if (out.isEmpty() && preview) return List.of("§cMage Reputation: §e3,250", "§6Faction Quests:", "§a✔ §fKill 10 Smolders", "§c✖ §fFish up a Lava Horse");
         return out;
      });
   }
}
