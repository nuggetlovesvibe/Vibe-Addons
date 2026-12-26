package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Mimic detection, Terracotta timer, Spring Boots, Fire Freeze timer, Farming HUD, Jacob's contest, sea creature alerts. */
public final class MoreHelpers {
   private MoreHelpers() {
   }

   static String f1(double v) {
      return String.format(Locale.ROOT, "%.1f", v);
   }

   /** Saved HUD positions and options. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos spring = new HudPos(0.50F, 0.60F);
      public HudPos fireFreeze = new HudPos(0.45F, 0.30F);
      public HudPos farming = new HudPos(0.01F, 0.35F);
      public HudPos jacob = new HudPos(0.01F, 0.55F);
      public boolean mimicParty = true;
      public boolean seaCreatureParty = false;

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("morehelpers", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("morehelpers", this);
      }
   }

   // ---------------------------------------------------------------- mimic
   /** Mimic Detection: tells you (and your party) when the Mimic dies. */
   public static final class Mimic extends Feature {
      public static final Mimic INSTANCE = new Mimic();
      private final Set<Entity> seen = new HashSet<>();
      /** Set when we saw the Mimic die this run; read by Score Calculator, so it is tracked for that too. */
      static boolean killed;
      private Object level;

      private Mimic() {
         super("mimicdetect", "Mimic Detection", "Alerts when the Mimic is killed (and tells your party) for the +2 score", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "☗";
      }

      /** "CHARM You charmed a Mimic and captured ...": counts as a kill for the score. */
      public static boolean isCharm(String line) {
         String s = line.toLowerCase(Locale.ROOT);
         return s.startsWith("charm you charmed a mimic and captured ");
      }

      public static boolean killedThisRun() {
         return killed;
      }

      private void announce(String title, String party) {
         killed = true;
         if (!this.isEnabled()) return;
         HudMessage.show(title, 2500L);
         if (Cfg.get().mimicParty) Chat.command("pc " + party);
      }

      private boolean wanted() {
         return this.isEnabled() || com.vibeaddons.features.quoi.ScoreCalculator.INSTANCE.isEnabled();
      }

      @Override
      public void init() {
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.wanted() || killed || !Dungeon.inClear() || Dungeon.floor() < 6) return;
            if (isCharm(Skyblock.strip(msg.getString()).trim())) this.announce("§c§lMIMIC CHARMED!", "Mimic Killed! (charmed)");
         });
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level != this.level || !this.wanted() || mc.level == null || mc.player == null || !Dungeon.inDungeon() || Dungeon.floor() < 6) {
               this.level = mc.level;
               this.seen.clear();
               killed = false;
               return;
            }
            if (killed || Dungeon.inBoss()) return;
            if (mc.player.tickCount % 2 == 0) {
               for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(48), x -> x instanceof Zombie z && z.isBaby())) {
                  this.seen.add(e);
               }
            }
            // Dead is not the same as gone: walking away also removes the entity.
            for (java.util.Iterator<Entity> it = this.seen.iterator(); it.hasNext();) {
               Entity e = it.next();
               if (e instanceof Zombie z && z.isDeadOrDying()) {
                  this.announce("§c§lMIMIC KILLED!", "Mimic Killed!");
                  this.seen.clear();
                  break;
               }
               if (e.isRemoved()) it.remove();
            }
         });
      }
   }

   // ---------------------------------------------------------------- terracotta
   /** Terracotta Timer: F6/M6 Sadan, shows when each terracotta respawns. */
   public static final class Terracotta extends Feature {
      public static final Terracotta INSTANCE = new Terracotta();
      final Map<BlockPos, Long> pots = new ConcurrentHashMap<>();

      private Terracotta() {
         super("terracottatimer", "Terracotta Timer", "F6/M6: countdown over each spot until its terracotta respawns", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "⚱";
      }

      @Override
      public void init() {
         BiConsumer<BlockPos, BlockState> hook = (pos, st) -> {
            if (!this.isEnabled() || Dungeon.floor() != 6 || !Dungeon.inBoss()) return;
            if (st.getBlock() instanceof FlowerPotBlock) this.pots.put(pos, System.currentTimeMillis() + (Dungeon.master() ? 12000L : 15000L));
         };
         F7.BLOCKS.add(hook);
         SafeEvents.COLLECT_SUBMITS.register(ctx -> {
            if (!this.isEnabled() || this.pots.isEmpty()) return;
            long now = System.currentTimeMillis();
            this.pots.values().removeIf(t -> t < now);
            try {
               for (Map.Entry<BlockPos, Long> e : this.pots.entrySet()) {
                  double s = (e.getValue() - now) / 1000.0;
                  String c = s < 3 ? "§c" : s < 7 ? "§e" : "§a";
                  WorldBoxes.text(ctx, Vec3.atCenterOf(e.getKey()).add(0, 1, 0), c + f1(s) + "s", 1.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   // ---------------------------------------------------------------- spring boots
   /** Spring Boots Display: how charged your Spring Boots jump is while sneaking. */
   public static final class SpringBoots extends Feature {
      public static final SpringBoots INSTANCE = new SpringBoots();
      private int ticks;

      private SpringBoots() {
         super("springboots", "Spring Boots Display", "Shows how charged your Spring Boots jump is while you sneak", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "⇮";
      }

      @Override
      public void init() {
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (!this.isEnabled() || mc.player == null) {
               this.ticks = 0;
               return;
            }
            ItemStack boots = mc.player.getItemBySlot(EquipmentSlot.FEET);
            boolean spring = "SPRING_BOOTS".equals(ItemData.id(boots));
            this.ticks = spring && mc.player.isShiftKeyDown() ? this.ticks + 1 : 0;
         });
         TextHud.register("Spring Boots", "springboots", () -> Cfg.get().spring, new HudPos(0.50F, 0.60F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 80, preview -> {
            int t = preview ? 24 : this.ticks;
            if (t <= 0) return List.of();
            // charges in steps every 4 ticks, full after ~2.4s
            int pct = Math.min(100, t * 100 / 48);
            int bars = pct / 10;
            String c = pct >= 100 ? "§a" : pct >= 50 ? "§e" : "§c";
            return List.of("§fSpring: " + c + "|".repeat(bars) + "§8" + "|".repeat(10 - bars) + " " + c + pct + "%");
         });
      }
   }

   // ---------------------------------------------------------------- fire freeze
   /** Fire Freeze Timer: F3/M3 Professor, tells you when to use the Fire Freeze Staff. */
   public static final class FireFreeze extends Feature {
      public static final FireFreeze INSTANCE = new FireFreeze();
      private long useAt = -1;
      private boolean told;

      private FireFreeze() {
         super("firefreeze", "Fire Freeze Timer", "F3/M3: counts down to the moment to use Fire Freeze on the Professor's guardians", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "❄";
      }

      @Override
      public void init() {
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled() || Dungeon.floor() != 3) return;
            String s = Skyblock.strip(msg.getString());
            if (s.startsWith("[BOSS] The Professor: Oh? You found my Guardians' one weakness?")) {
               this.useAt = System.currentTimeMillis() + 5000L;
               this.told = false;
            }
         });
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (this.useAt < 0) return;
            long now = System.currentTimeMillis();
            if (!this.told && now >= this.useAt) {
               this.told = true;
               HudMessage.show("§b§lFIRE FREEZE NOW!", 2000L);
               F7Helpers.ping();
            }
            if (now > this.useAt + 3000L) this.useAt = -1;
         });
         TextHud.register("Fire Freeze", "firefreeze", () -> Cfg.get().fireFreeze, new HudPos(0.45F, 0.30F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 80, preview -> {
            if (preview) return List.of("§bFire Freeze in §f3.2s");
            if (this.useAt < 0) return List.of();
            long left = this.useAt - System.currentTimeMillis();
            return List.of(left > 0 ? "§bFire Freeze in §f" + f1(left / 1000.0) + "s" : "§a§lFIRE FREEZE NOW!");
         });
      }
   }

   // ---------------------------------------------------------------- farming
   /** Farming HUD: crops per second, speed, yaw/pitch and the tool's counter. */
   public static final class FarmingHud extends Feature {
      public static final FarmingHud INSTANCE = new FarmingHud();
      private static final Pattern COUNTER = Pattern.compile("(?:Counter|Cultivating):?\\s*([0-9,]+)");
      private long lastCount = -1;
      private final long[] gains = new long[10];
      private int idx;
      private long total = -1;

      private FarmingHud() {
         super("farminghud", "Farming HUD", "Crops per second, speed, yaw/pitch and tool counter while farming", Category.FARMING, false);
      }

      @Override
      public String icon() {
         return "✿";
      }

      private static long counter(ItemStack s) {
         for (String l : ItemData.lore(s)) {
            Matcher m = COUNTER.matcher(Skyblock.strip(l));
            if (m.find()) return Long.parseLong(m.group(1).replace(",", ""));
         }
         return -1;
      }

      @Override
      public void init() {
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.player.tickCount % 20 != 0) return;
            long c = counter(mc.player.getMainHandItem());
            this.gains[this.idx++ % this.gains.length] = c >= 0 && this.lastCount >= 0 && c >= this.lastCount ? c - this.lastCount : 0;
            this.lastCount = c;
            this.total = c;
         });
         TextHud.register("Farming HUD", "farminghud", () -> Cfg.get().farming, new HudPos(0.01F, 0.35F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 110, preview -> {
            Minecraft mc = Minecraft.getInstance();
            if (preview) return List.of("§eFarming", "§fCrops/s: §a42.0", "§fSpeed: §b327", "§fYaw/Pitch: §7-90.0 / 3.0", "§fCounter: §e1,234,567");
            if (mc.player == null || this.total < 0) return List.of();
            long sum = 0;
            for (long g : this.gains) sum += g;
            double speed = mc.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) * 1000;
            List<String> out = new ArrayList<>();
            out.add("§eFarming");
            out.add("§fCrops/s: §a" + f1(sum / (double) this.gains.length));
            out.add("§fSpeed: §b" + Math.round(speed));
            out.add("§fYaw/Pitch: §7" + f1(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot())) + " / " + f1(mc.player.getXRot()));
            out.add("§fCounter: §e" + String.format(Locale.ROOT, "%,d", this.total));
            return out;
         });
      }
   }

   // ---------------------------------------------------------------- jacob
   /** Jacob's Contest Display: shows the running contest from the sidebar. */
   public static final class Jacob extends Feature {
      public static final Jacob INSTANCE = new Jacob();
      private volatile List<String> lines = List.of();

      private Jacob() {
         super("jacobcontest", "Jacob's Contest Display", "Shows your current Jacob's contest crop, score and medal bracket on screen", Category.FARMING, false);
      }

      @Override
      public String icon() {
         return "🏆";
      }

      @Override
      public void init() {
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.player.tickCount % 10 != 0) return;
            List<String> side = Area.sidebarLines();
            List<String> out = new ArrayList<>();
            for (int i = 0; i < side.size(); i++) {
               if (Skyblock.strip(side.get(i)).contains("Jacob's Contest")) {
                  out.add("§e§lJacob's Contest");
                  for (int j = i + 1; j < Math.min(side.size(), i + 4); j++) {
                     String l = side.get(j).trim();
                     if (Skyblock.strip(l).isBlank()) break;
                     out.add(l);
                  }
                  break;
               }
            }
            this.lines = out;
         });
         TextHud.register("Jacob's Contest", "jacobcontest", () -> Cfg.get().jacob, new HudPos(0.01F, 0.55F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 120, preview -> preview ? List.of("§e§lJacob's Contest", "§eWheat §a12m 30s", "§6GOLD §fwith §e48,213") : this.lines);
      }
   }

   // ---------------------------------------------------------------- sea creatures
   /** Sea Creature Alerts: big alert (and optional party message) for rare sea creatures. */
   public static final class SeaCreatures extends Feature {
      public static final SeaCreatures INSTANCE = new SeaCreatures();
      private static final String[][] RARE = {
         {"The Water Hydra has come to test your strength.", "Water Hydra"},
         {"The Sea Emperor arises from the depths.", "Sea Emperor"},
         {"The Loch Emperor arises from the depths.", "Loch Emperor"},
         {"Hide no longer, a Great White Shark has tracked your scent", "Great White Shark"},
         {"You hear a massive rumble beneath your feet", "Thunder"},
         {"You have angered a legendary creature... Lord Jawbus has arrived.", "Lord Jawbus"},
         {"WOAH! A Plhlegblast appeared.", "Plhlegblast"},
         {"The Phantom Fisher has come to test your strength.", "Phantom Fisher"},
         {"Grim Reaper", "Grim Reaper"},
         {"What is this creature!?", "Yeti"},
         {"A Reindrake forms from the depths.", "Reindrake"},
         {"The Ragnarok has arrived", "Ragnarok"},
         {"A Fiery Scuttler", "Fiery Scuttler"},
         {"An Abyssal Miner breaks out of the water!", "Abyssal Miner"},
      };

      private SeaCreatures() {
         super("seacreaturealerts", "Sea Creature Alerts", "Big alert and sound for rare sea creatures and double hooks, optional party message", Category.FISHING, false);
      }

      @Override
      public String icon() {
         return "🐙";
      }

      @Override
      public void init() {
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled()) return;
            String s = Skyblock.strip(msg.getString());
            if (s.contains(":")) return; // player chat
            if (s.startsWith("It's a Double Hook!")) {
               HudMessage.show("§b§lDOUBLE HOOK!", 1500L);
               return;
            }
            for (String[] r : RARE) {
               if (s.contains(r[0])) {
                  HudMessage.show("§6§l" + r[1].toUpperCase(Locale.ROOT) + "!", 3000L);
                  F7Helpers.ping();
                  if (Cfg.get().seaCreatureParty) Chat.command("pc " + r[1] + " spawned!");
                  return;
               }
            }
         });
      }
   }
}
