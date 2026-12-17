package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Teammate highlight, Trophy Fish tracker, Sack value. */
public final class PickedHelpers {
   private PickedHelpers() {
   }

   /** Saved options and counts. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos trophy = new HudPos(0.80F, 0.30F);
      /** fish name -> [bronze, silver, gold, diamond]. */
      public Map<String, int[]> trophies = new TreeMap<>();

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("pickedhelpers", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("pickedhelpers", this);
      }
   }

   /** Teammate Highlight: outlines dungeon teammates in their class colour, through walls. */
   public static final class Teammates extends Feature {
      public static final Teammates INSTANCE = new Teammates();

      private Teammates() {
         super("teammatehighlight", "Teammate Highlight", "Outlines your dungeon teammates in their class colour, with their class above them", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "☻";
      }

      @Override
      public void init() {
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            if (!this.isEnabled() || !Dungeon.inDungeon()) return;
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.level == null || mc.player == null) return;
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               for (Player p : mc.level.players()) {
                  if (p == mc.player) continue;
                  Dungeon.Teammate t = Dungeon.teammate(p.getGameProfile().name());
                  if (t == null || t.dead()) continue;
                  int col = Dungeon.classColor(t.clazz()) | 0xFF000000;
                  AABB box = p.getBoundingBox().move(p.getPosition(pt).subtract(p.position()));
                  WorldBoxes.outline(ctx, box, col, 2.0F, true);
                  WorldBoxes.text(ctx, p.getPosition(pt).add(0, p.getBbHeight() + 0.9, 0), t.clazz(), col & 0xFFFFFF, 1.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Trophy Fish Tracker: counts every trophy fish you catch, by tier. */
   public static final class TrophyFish extends Feature {
      public static final TrophyFish INSTANCE = new TrophyFish();
      private static final Pattern P = Pattern.compile("TROPHY FISH! You caught an? (.+?) (BRONZE|SILVER|GOLD|DIAMOND)\\.");
      private static final String[] TIERS = {"BRONZE", "SILVER", "GOLD", "DIAMOND"};

      private TrophyFish() {
         super("trophyfish", "Trophy Fish Tracker", "Counts the trophy fish you catch by tier (bronze, silver, gold, diamond)", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "🐟";
      }

      @Override
      public void init() {
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled()) return;
            Matcher m = P.matcher(Skyblock.strip(msg.getString()));
            if (!m.find()) return;
            int tier = List.of(TIERS).indexOf(m.group(2));
            Cfg.get().trophies.computeIfAbsent(m.group(1).trim(), k -> new int[4])[tier]++;
            Cfg.get().save();
         });
         TextHud.register("Trophy Fish", "trophyfish", () -> Cfg.get().trophy, new HudPos(0.80F, 0.30F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 140, preview -> {
            Map<String, int[]> map = Cfg.get().trophies;
            if (preview && map.isEmpty()) {
               map = new LinkedHashMap<>();
               map.put("Sulphur Skitter", new int[]{12, 4, 1, 0});
               map.put("Golden Fish", new int[]{3, 1, 0, 0});
            }
            if (map.isEmpty()) return List.of();
            List<String> out = new ArrayList<>();
            out.add("§6Trophy Fish §7(§8B §7S §6G §bD§7)");
            for (Map.Entry<String, int[]> e : map.entrySet()) {
               int[] c = e.getValue();
               out.add("§f" + e.getKey() + " §8" + c[0] + " §7" + c[1] + " §6" + c[2] + " §b" + c[3]);
            }
            return out;
         });
      }
   }

   /** Sack Value: shows what the items in an open sack are worth. */
   public static final class SackValue extends Feature {
      public static final SackValue INSTANCE = new SackValue();
      private static final Pattern STORED = Pattern.compile("Stored:\\s*([0-9,]+)");

      private SackValue() {
         super("sackvalue", "Sack Value", "Shows the total coin value of the items in an open sack (bazaar sell price)", Category.MISC, false);
      }

      @Override
      public String icon() {
         return "$";
      }

      static String coins(double v) {
         if (v >= 1e9) return String.format(Locale.ROOT, "%.2fb", v / 1e9);
         if (v >= 1e6) return String.format(Locale.ROOT, "%.2fm", v / 1e6);
         if (v >= 1e3) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
         return String.format(Locale.ROOT, "%.0f", v);
      }

      @Override
      public void init() {
         ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
               if (!this.isEnabled() || !cs.getTitle().getString().contains("Sack")) return;
               double total = 0;
               for (Slot slot : cs.getMenu().slots) {
                  if (slot.container instanceof net.minecraft.world.entity.player.Inventory) continue;
                  ItemStack st = slot.getItem();
                  if (st.isEmpty()) continue;
                  for (String l : ItemData.lore(st)) {
                     Matcher m = STORED.matcher(Skyblock.strip(l));
                     if (m.find()) {
                        long n = Long.parseLong(m.group(1).replace(",", ""));
                        total += n * ItemValue.unitPrice(ItemValue.priceKey(st), false);
                        break;
                     }
                  }
               }
               if (total <= 0) return;
               String t = "§6Sack value: §e" + coins(total) + " coins";
               int tw = Minecraft.getInstance().font.width(t) + 12;
               int x = (w - tw) / 2;
               Theme.panel(g, x, 4, tw, 16);
               g.text(Minecraft.getInstance().font, t, x + 6, 8, 0xFFFFFFFF, true);
            });
         });
      }
   }
}
