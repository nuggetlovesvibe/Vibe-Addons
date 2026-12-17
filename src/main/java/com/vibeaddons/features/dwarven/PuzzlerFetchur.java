package com.vibeaddons.features.dwarven;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Skyblock;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Puzzler: marks the block his arrows lead to. Fetchur: says which item he wants today. */
public final class PuzzlerFetchur extends Feature {
   public static final PuzzlerFetchur INSTANCE = new PuzzlerFetchur();
   private static final Map<String, String> FETCHUR = new LinkedHashMap<>();

   static {
      FETCHUR.put("yellow and see through", "20x Yellow Stained Glass");
      FETCHUR.put("circular and sometimes moves", "1x Compass");
      FETCHUR.put("expensive minerals", "20x Mithril");
      FETCHUR.put("useful during celebrations", "1x Firework Rocket");
      FETCHUR.put("hot and gives energy", "1x Cheap Coffee or Decent Coffee");
      FETCHUR.put("tall and can be opened", "1x any Wooden Door");
      FETCHUR.put("brown and vibe", "3x Rabbit's Foot");
      FETCHUR.put("explosive but more than usual", "1x Superboom TNT");
      FETCHUR.put("wearable and grows", "1x Pumpkin");
      FETCHUR.put("shiny and makes sparks", "1x Flint and Steel");
      FETCHUR.put("red and soft", "50x Red Wool");
      FETCHUR.put("round and green, or purple", "16x Ender Pearl");
   }

   private BlockTarget target;

   private record BlockTarget(int x, int y, int z, long until) {}

   private PuzzlerFetchur() {
      super("puzzlerfetchur", "Puzzler & Fetchur", "Shows the Puzzler's answer block and tells you which item Fetchur wants", Category.MINING, true);
   }

   @Override
   public String icon() {
      return "?";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Puzzler & Fetchur", parent) {
         @Override
         protected void buildRows() {
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         }

         @Override
         protected void save() {
         }
      };
   }

   @Override
   public void init() {
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.onChat(Skyblock.strip(message.getString()).trim());
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         BlockTarget t = this.target;
         if (t == null || !this.isEnabled()) return;
         if (System.currentTimeMillis() > t.until()) {
            this.target = null;
            return;
         }
         try {
            AABB box = new AABB(t.x(), t.y(), t.z(), t.x() + 1, t.y() + 1, t.z() + 1);
            WorldBoxes.filled(ctx, box, 0x5055FF55, true);
            WorldBoxes.outline(ctx, box, 0xFF55FF55, 2.0F, true);
            WorldBoxes.text(ctx, new Vec3(t.x() + 0.5, t.y() + 1.5, t.z() + 0.5), "§aPuzzler", 1.0F, true);
         } catch (Throwable ignored) {
         }
      });
   }

   void onChat(String s) {
      if (s.startsWith("[NPC] Puzzler: ")) {
         String arrows = s.substring(15);
         if (arrows.chars().noneMatch(ch -> "▲▼◀▶".indexOf(ch) >= 0)) return;
         int x = 181, z = 135;
         for (char ch : arrows.toCharArray()) {
            switch (ch) {
               case '▲' -> z++;
               case '▼' -> z--;
               case '◀' -> x++;
               case '▶' -> x--;
               default -> {
               }
            }
         }
         this.target = new BlockTarget(x, 195, z, System.currentTimeMillis() + 60_000L);
         Chat.mod("§aPuzzler answer: §f" + x + ", 195, " + z + " §7(marked green)");
      } else if (s.startsWith("[NPC] Fetchur: ")) {
         String hint = s.substring(15).toLowerCase(java.util.Locale.ROOT);
         for (Map.Entry<String, String> e : FETCHUR.entrySet()) {
            if (hint.contains(e.getKey())) {
               Chat.mod("§eFetchur wants: §f" + e.getValue());
               return;
            }
         }
      }
   }
}
