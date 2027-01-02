package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** F7/M7 helpers: wither dragon timers + priority, relics, melody alert, blessing display. */
public final class F7Helpers {
   private F7Helpers() {
   }

   static void ping() {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F)));
   }

   /** Saved HUD positions and options. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos dragons = new HudPos(0.45F, 0.20F);
      public HudPos blessings = new HudPos(0.01F, 0.30F);
      /** Dragon priority, first = highest. Letters: R O G B P. */
      public String priority = "ROBPG";
      public boolean melodyParty = true;
      public String melodyMessage = "Melody!";

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("f7helpers", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("f7helpers", this);
      }
   }

   // ---------------------------------------------------------------- dragons
   enum Drag {
      RED('R', "Red", "§c", 0xFFFF5555, 27, 59, new AABB(14.5, 13, 45.5, 39.5, 28, 70.5)),
      ORANGE('O', "Orange", "§6", 0xFFFFAA00, 85, 56, new AABB(72, 8, 47, 102, 28, 77)),
      GREEN('G', "Green", "§a", 0xFF55FF55, 27, 94, new AABB(7, 8, 80, 37, 28, 110)),
      BLUE('B', "Blue", "§b", 0xFF55FFFF, 84, 94, new AABB(71.5, 13, 82.5, 96.5, 26, 107.5)),
      PURPLE('P', "Purple", "§5", 0xFFAA00AA, 56, 125, new AABB(45.5, 13, 113.5, 68.5, 23, 136.5));

      final char letter;
      final String name, color;
      final int argb, x, z;
      /** Where it has to die to count (values from Odin). */
      final AABB area;

      Drag(char letter, String name, String color, int argb, int x, int z, AABB area) {
         this.letter = letter;
         this.name = name;
         this.color = color;
         this.argb = argb;
         this.x = x;
         this.z = z;
         this.area = area;
      }
   }

   /** Wither Dragons: spawn timers for each dragon in P5, which one to go for, and the area it has to die in. */
   public static final class Dragons extends Feature {
      public static final Dragons INSTANCE = new Dragons();
      /** dragon -> time (ms) it spawns. */
      final Map<Drag, Long> spawning = new LinkedHashMap<>();
      private final DragonAreas areas = new DragonAreas();
      private Object level;

      private Dragons() {
         super("witherdragons", "Wither Dragons", "M7 P5: spawn timers for each dragon, alerts which dragon to go for by your priority (R O G B P), and boxes the area each one has to be killed in", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "🐉";
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s
            .toggle("killbox", "Kill area box", true)
            .toggle("tracer", "Line to the spawning dragon", true)
            .slider("width", "Line width", 1, 8, 0.5, 3, v -> String.format(java.util.Locale.ROOT, "%.1f", v)));
      }

      @Override
      public void init() {
         PacketHooks.register(p -> {
            if (!(p instanceof ClientboundLevelParticlesPacket pk) || !this.isEnabled()) return false;
            //#if MC >= 26.3
            //$$ var type = pk.particle().getType();
            //$$ double px = pk.x(), py = pk.y(), pz = pk.z();
            //#else
            var type = pk.getParticle().getType();
            double px = pk.getX(), py = pk.getY(), pz = pk.getZ();
            //#endif
            if (type != ParticleTypes.FLAME || !F7.inBoss()) return false;
            if (py < 13 || py > 23) return false;
            for (Drag d : Drag.values()) {
               if (Math.abs(px - d.x) < 6 && Math.abs(pz - d.z) < 6) {
                  long now = System.currentTimeMillis();
                  synchronized (this.spawning) {
                     Long at = this.spawning.get(d);
                     if (at == null || at < now) {
                        this.spawning.put(d, now + 5000L);
                        Minecraft.getInstance().execute(() -> {
                           this.areas.spawning(d, now + 5000L);
                           this.announce();
                        });
                     }
                  }
               }
            }
            return false;
         });
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level != this.level || !this.isEnabled()) {
               this.level = mc.level;
               this.areas.clear();
            }
            if (mc.level == null || this.areas.active().isEmpty()) return;
            Map<Integer, Vec3> alive = new HashMap<>();
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof EnderDragon dragon && !dragon.isDeadOrDying()) alive.put(dragon.getId(), dragon.position());
            }
            this.areas.update(alive, System.currentTimeMillis());
         });
         SafeEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || this.areas.active().isEmpty() || F7.phase() != 5) return;
            float width = (float)Opts.n(this.id, "width", 3);
            if (Opts.b(this.id, "killbox", true)) {
               for (Drag d : this.areas.active()) WorldBoxes.outline(ctx, d.area, d.argb, width, true);
            }
            Drag next = Opts.b(this.id, "tracer", true) ? this.areas.next(Cfg.get().priority.toUpperCase(), System.currentTimeMillis()) : null;
            if (next != null) {
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               Vec3 eye = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.5));
               WorldBoxes.line(ctx, eye, new Vec3(next.x + 0.5, 14.5, next.z + 0.5), next.argb, width, true);
            }
         });
         TextHud.register("Wither Dragons", "witherdragons", () -> Cfg.get().dragons, new HudPos(0.45F, 0.20F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 90, preview -> {
            List<String> out = new ArrayList<>();
            if (preview) {
               out.add("§c Red§f: 3.2s");
               out.add("§5 Purple§f: 4.7s");
               return out;
            }
            long now = System.currentTimeMillis();
            synchronized (this.spawning) {
               this.spawning.values().removeIf(t -> t < now - 500L);
               for (Map.Entry<Drag, Long> e : this.spawning.entrySet()) {
                  long left = Math.max(0, e.getValue() - now);
                  out.add(e.getKey().color + " " + e.getKey().name + "§f: " + String.format(java.util.Locale.ROOT, "%.1fs", left / 1000.0));
               }
            }
            return out;
         });
      }

      private void announce() {
         // wait a tick-ish so simultaneous dragons are both known, then pick by priority
         Drag best = null;
         int bestRank = 99;
         String pri = Cfg.get().priority.toUpperCase();
         synchronized (this.spawning) {
            for (Drag d : this.spawning.keySet()) {
               int r = pri.indexOf(d.letter);
               if (r < 0) r = 50;
               if (r < bestRank) {
                  bestRank = r;
                  best = d;
               }
            }
         }
         if (best != null) {
            HudMessage.show(best.color + "§l" + best.name.toUpperCase() + " DRAGON §fspawning!", 2500L);
            ping();
         }
      }
   }

   // ---------------------------------------------------------------- relics
   enum Relic {
      GREEN("Green", 0xFF55FF55, new Vec3(20.5, 6.5, 94.5), new Vec3(49, 7, 44)),
      RED("Red", 0xFFFF5555, new Vec3(22.5, 6.5, 59.5), new Vec3(51, 7, 42)),
      PURPLE("Purple", 0xFFAA00AA, new Vec3(56.5, 8.5, 132.5), new Vec3(54, 7, 41)),
      ORANGE("Orange", 0xFFFFAA00, new Vec3(90.5, 6.5, 56.5), new Vec3(57, 7, 42)),
      BLUE("Blue", 0xFF55FFFF, new Vec3(91.5, 6.5, 94.5), new Vec3(59, 7, 44));

      final String name;
      final int color;
      final Vec3 spawn, cauldron;

      Relic(String name, int color, Vec3 spawn, Vec3 cauldron) {
         this.name = name;
         this.color = color;
         this.spawn = spawn;
         this.cauldron = cauldron;
      }
   }

   /** Relics: shows relic spots in M7 P5 and points to the right cauldron while you hold one, with a place timer. */
   public static final class Relics extends Feature {
      public static final Relics INSTANCE = new Relics();
      private static final Pattern PICKED = Pattern.compile("^\\w{1,16} picked the Corrupted (\\w+) Relic!$");
      private Relic held;
      /** Relics someone already took: their spots are no longer marked. */
      private final java.util.Set<Relic> taken = java.util.EnumSet.noneOf(Relic.class);
      private Object level;
      private long pickedAt;

      private Relics() {
         super("relics", "Relics Helper", "M7 P5: marks relic spots, draws a line to the right cauldron while you hold a relic and times your place", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "✦";
      }

      private static boolean active() {
         return F7.phase() == 5; // only Master Mode has a phase 5
      }

      @Override
      public void init() {
         ChatBus.listen((msg, overlay) -> {
            Matcher m = overlay ? null : PICKED.matcher(Skyblock.strip(msg.getString()).trim());
            if (m != null && m.find()) {
               for (Relic r : Relic.values()) if (r.name.equals(m.group(1))) this.taken.add(r);
            }
         });
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level != this.level) {
               this.level = mc.level;
               this.taken.clear();
            }
            if (!this.isEnabled() || mc.player == null || !active()) {
               this.held = null;
               return;
            }
            Relic now = null;
            ItemStack st = mc.player.getMainHandItem();
            String name = st.isEmpty() ? "" : Skyblock.strip(st.getHoverName().getString());
            for (int i = 0; i < 9 && now == null; i++) {
               String n = Skyblock.strip(mc.player.getInventory().getItem(i).getHoverName().getString());
               if (n.contains("Corrupted") && n.contains("Relic")) name = n;
               for (Relic r : Relic.values()) if (name.contains("Corrupted " + r.name + " Relic")) now = r;
            }
            if (now != null && this.held == null) this.pickedAt = System.currentTimeMillis();
            if (now == null && this.held != null) {
               Chat.mod("§f" + this.held.name + " relic placed in §a" + String.format(java.util.Locale.ROOT, "%.2fs", (System.currentTimeMillis() - this.pickedAt) / 1000.0));
            }
            this.held = now;
         });
         SafeEvents.COLLECT_SUBMITS.register(ctx -> {
            if (!this.isEnabled() || !active()) return;
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player == null) return;
               if (this.held == null) {
                  for (Relic r : Relic.values()) {
                     if (this.taken.contains(r)) continue;
                     WorldBoxes.outline(ctx, new AABB(r.spawn.subtract(0.5, 0.5, 0.5), r.spawn.add(0.5, 1.5, 0.5)), r.color, 2.0F, true);
                  }
               } else {
                  Vec3 c = this.held.cauldron;
                  AABB box = new AABB(c.x, c.y, c.z, c.x + 1, c.y + 1, c.z + 1);
                  WorldBoxes.outline(ctx, box, this.held.color, 3.0F, true);
                  float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                  WorldBoxes.line(ctx, mc.player.getEyePosition(pt), box.getCenter(), this.held.color, 2.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   // ---------------------------------------------------------------- melody
   /** Melody Alert: tells your party when you open Melody, and shows a big alert when a teammate has it. */
   public static final class Melody extends Feature {
      public static final Melody INSTANCE = new Melody();
      private boolean open;

      private Melody() {
         super("melodyalert", "Melody Alert", "Sends a party message when you get the Melody terminal and alerts you when a teammate does", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "♪";
      }

      @Override
      public void init() {
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            boolean now = this.isEnabled() && mc.gui.screen() != null && mc.gui.screen().getTitle().getString().contains("Click the button on time!");
            if (now && !this.open && Cfg.get().melodyParty && Dungeon.inDungeon()) Chat.command("pc " + Cfg.get().melodyMessage);
            this.open = now;
         });
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled() || !Dungeon.inDungeon()) return;
            String s = Skyblock.strip(msg.getString());
            if (!s.startsWith("Party >")) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && s.contains(mc.player.getGameProfile().name() + ":")) return;
            if (s.toLowerCase().contains("melody")) {
               HudMessage.show("§d§lMELODY! §f" + s.substring(7).split(":")[0].trim(), 2500L);
               ping();
            }
         });
      }
   }

   // ---------------------------------------------------------------- blessings
   /** Blessing Display: totals the dungeon blessings your team has found. */
   public static final class Blessings extends Feature {
      public static final Blessings INSTANCE = new Blessings();
      private static final Pattern P = Pattern.compile("Blessing of (Power|Life|Wisdom|Stone|Time) ([IVX]+)");
      private final Map<String, Integer> totals = new LinkedHashMap<>();
      private String level;

      private Blessings() {
         super("blessings", "Blessing Display", "Shows the total Power, Life, Wisdom, Stone and Time blessings found this run", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "✚";
      }

      static int roman(String r) {
         int n = 0, prev = 0;
         for (int i = r.length() - 1; i >= 0; i--) {
            int v = switch (r.charAt(i)) {
               case 'I' -> 1;
               case 'V' -> 5;
               case 'X' -> 10;
               default -> 0;
            };
            n += v < prev ? -v : v;
            prev = Math.max(prev, v);
         }
         return n;
      }

      @Override
      public void init() {
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled()) return;
            String s = Skyblock.strip(msg.getString());
            if (!s.contains("DUNGEON BUFF!")) return;
            Matcher m = P.matcher(s);
            if (m.find()) this.totals.merge(m.group(1), roman(m.group(2)), Integer::sum);
         });
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            String lvl = mc.level == null ? null : mc.level.toString() + System.identityHashCode(mc.level);
            if (lvl == null || !lvl.equals(this.level)) this.totals.clear();
            this.level = lvl;
         });
         TextHud.register("Blessings", "blessings", () -> Cfg.get().blessings, new HudPos(0.01F, 0.30F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 90, preview -> {
            List<String> out = new ArrayList<>();
            if (preview) return List.of("§6Blessings", "§cPower §f5", "§aLife §f3", "§bWisdom §f2");
            if (!Dungeon.inDungeon() || this.totals.isEmpty()) return out;
            out.add("§6Blessings");
            String[][] cols = {{"Power", "§c"}, {"Life", "§a"}, {"Wisdom", "§b"}, {"Stone", "§7"}, {"Time", "§e"}};
            for (String[] c : cols) {
               Integer v = this.totals.get(c[0]);
               if (v != null) out.add(c[1] + c[0] + " §f" + v);
            }
            return out;
         });
      }
   }
}
