package com.vibeaddons.features.slayerbosses;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One module per slayer boss (Revenant, Tarantula, Sven, Voidgloom, Riftstalker), with the boss-specific features of
 * SkyHanni's slayer section rebuilt for Vibe Addons. Blaze lives in its own BlazeSlayer module.
 * Based on SkyHanni (LGPL-2.1, see THIRD_PARTY_NOTICES.txt).
 */
public final class SlayerBosses {
   private SlayerBosses() {
   }

   static String strip(String s) {
      return Skyblock.strip(s == null ? "" : s).trim();
   }

   public static String tag(Entity e) {
      try {
         if (e instanceof Display.TextDisplay t && t.textRenderState() != null) return com.vibeaddons.core.util.PlainText.tag(t).trim();
         if (e.hasCustomName()) return com.vibeaddons.core.util.PlainText.name(e).trim();
      } catch (Throwable ignored) {
      }
      return null;
   }

   private static List<Entity> spawnedBy = List.of();
   private static long spawnedByTick = -1L;
   private static Object spawnedByLevel;

   private static final Pattern OWNER_TAG = Pattern.compile("^(.{1,40}?)['’]s\\s+SLAYER BOSS", Pattern.CASE_INSENSITIVE);

   /** Owner in a "<Name>'s SLAYER BOSS" tag (current Hypixel) or "Spawned by: <Name>" (older), or null. */
   public static String owner(String tag) {
      if (tag.regionMatches(true, 0, "spawned by", 0, 10)) return tag.substring(10).replaceFirst("^:?\\s*", "");
      Matcher m = OWNER_TAG.matcher(tag);
      return m.find() ? m.group(1) : null;
   }

   /** Whether an owner text (possibly with a rank in front) is this player. */
   public static boolean isName(String owner, String player) {
      String o = owner.trim();
      return o.equalsIgnoreCase(player) || o.toLowerCase(Locale.ROOT).endsWith(" " + player.toLowerCase(Locale.ROOT));
   }

   /** Owner tags near you. Searched once per tick for all the boss modules. */
   private static List<Entity> spawnedBy(Minecraft mc, double range) {
      long now = com.vibeaddons.core.util.Ticks.now();
      if (spawnedByTick != now || spawnedByLevel != mc.level) {
         spawnedByTick = now;
         spawnedByLevel = mc.level;
         spawnedBy = mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(SPAWNED_BY_RANGE), x -> {
            if (!(x instanceof ArmorStand || x instanceof Display.TextDisplay)) return false;
            String t = tag(x);
            return t != null && owner(t) != null;
         });
      }
      if (range >= SPAWNED_BY_RANGE) return spawnedBy;
      AABB near = mc.player.getBoundingBox().inflate(range);
      List<Entity> out = new ArrayList<>();
      for (Entity e : spawnedBy) {
         if (e.getBoundingBox().intersects(near)) out.add(e);
      }
      return out;
   }

   private static final double SPAWNED_BY_RANGE = 48.0;

   static void ping() {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.0F)));
   }

   /** Name tags near the "Spawned by: you" tag. */
   static List<Entity> bossTags(Minecraft mc, Entity spawnedBy) {
      return mc.level.getEntities(spawnedBy, spawnedBy.getBoundingBox().inflate(1.5, 4.0, 1.5).expandTowards(0, 1.0, 0), x -> tag(x) != null);
   }

   /** The living mob just under a name tag. */
   public static LivingEntity below(Minecraft mc, Entity tag, double depth) {
      AABB area = new AABB(tag.getX() - 1.0, tag.getY() - depth, tag.getZ() - 1.0, tag.getX() + 1.0, tag.getY() + 0.5, tag.getZ() + 1.0);
      LivingEntity best = null;
      double bestD = Double.MAX_VALUE;
      for (Entity e : mc.level.getEntities(tag, area, x -> x instanceof LivingEntity && !(x instanceof ArmorStand) && !(x instanceof Player) && x.isAlive())) {
         double d = e.distanceToSqr(tag);
         if (d < bestD) {
            bestD = d;
            best = (LivingEntity) e;
         }
      }
      return best;
   }

   /** Saved options for all slayer modules. */
   public static final class Cfg {
      private static Cfg instance;
      public boolean revHighlight = true, revLine = false, revBoom = true;
      public int revColor = 10;
      public boolean taraHighlight = true, taraInvincible = true, taraLine = false, taraEggSacs = true, taraPhase = true;
      public int taraColor = 16, taraInvColor = 7, taraEggColor = 12;
      public boolean svenHighlight = true, svenLine = false, svenFrenzyHud = true, svenFrenzyAlert = true, svenMuteRepellent = false, svenTarget = true, svenTargetLine = true;
      public int svenColor = 15, svenFrenzyStacks = 5, svenTargetColor = 14;
      public HudPos svenFrenzyPos = new HudPos(0.45F, 0.30F);
      public boolean voidHighlight = true, voidLine = false, voidBeacon = true, voidBeaconWarn = true, voidBeaconLine = true, voidSkulls = true, voidSkullLine = false, voidPhase = true;
      public int voidColor = 17, voidBeaconColor = 12, voidSkullColor = 16;
      public HudPos voidPhasePos = new HudPos(0.45F, 0.34F);
      public boolean vampHighlight = true, vampLine = false, vampSteakAlert = true, vampTwinclaws = true, vampIchor = true, vampSpring = true;
      public int vampColor = 4, vampSteakColor = 14, vampIchorColor = 12, vampSpringColor = 16, vampTwinDelay = 0;
      public float lineWidth = 2.0F;
      public HudPos healthPos = new HudPos(0.40F, 0.12F);

      public static Cfg get() {
         if (instance == null) instance = JsonConfig.load("slayerbosses", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("slayerbosses", this);
      }
   }

   /** Shared base: finds your own boss of this slayer and draws its box and line. */
   abstract static class Boss extends Feature {
      final String[] names;
      LivingEntity boss;
      Entity bossName;
      final List<Entity> nearbyTags = new ArrayList<>();

      Boss(String id, String name, String desc, String... bossNames) {
         super(id, name, desc, Category.SLAYERS, false);
         this.names = bossNames;
      }

      abstract boolean highlight();

      abstract boolean line();

      abstract int color();

      abstract void rows(VibeScreen s, List<VibeScreen.Row> rows, Cfg c);

      void tick(Minecraft mc) {
      }

      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
      }

      @Override
      protected void onToggle(boolean enabled) {
         this.boss = null;
         this.bossName = null;
      }

      @Override
      public void init() {
         Cfg.get();
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.level == null) {
               this.boss = null;
               return;
            }
            if (mc.player.tickCount % 4 == 0) this.scan(mc);
            try {
               this.tick(mc);
            } catch (Throwable ignored) {
            }
         });
         SafeEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || mc.player == null || mc.level == null) return;
            try {
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               if (this.boss != null && this.boss.isAlive()) {
                  AABB box = box(this.boss, pt);
                  if (this.highlight()) WorldBoxes.outline(ctx, box, Palette.argb(this.color()), Cfg.get().lineWidth, true);
                  if (this.line()) drawLine(ctx, mc, pt, box.getCenter(), Palette.argb(this.color()));
               }
               this.render(ctx, mc, pt);
            } catch (Throwable ignored) {
            }
         });
      }

      private void scan(Minecraft mc) {
         String me = mc.player.getGameProfile().name();
         this.nearbyTags.clear();
         LivingEntity found = null;
         Entity foundName = null;
         for (Entity e : spawnedBy(mc, 40.0)) {
            String t = tag(e);
            String owner = t == null ? null : owner(t);
            if (owner == null || !isName(owner, me)) continue;
            for (Entity n : bossTags(mc, e)) {
               String nt = tag(n);
               for (String b : this.names) {
                  if (nt.contains(b)) {
                     foundName = n;
                     found = below(mc, n, 3.5);
                  }
               }
            }
            if (found != null) {
               this.nearbyTags.addAll(bossTags(mc, e));
               break;
            }
         }
         this.boss = found;
         this.bossName = foundName;
      }

      String bossTag() {
         return this.bossName == null ? "" : tag(this.bossName);
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         Boss self = this;
         return new VibeScreen(this.name, parent) {
            @Override
            protected void buildRows() {
               this.rows.add(new Toggle("Enabled", self::isEnabled, self::setEnabled));
               self.rows(this, this.rows, Cfg.get());
               this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> Cfg.get().lineWidth, v -> Cfg.get().lineWidth = (float) v, v -> String.format(Locale.ROOT, "%.1f", v)));
            }

            @Override
            protected void save() {
               Cfg.get().save();
            }
         };
      }
   }

   static AABB box(Entity e, float pt) {
      Vec3 p = e.getPosition(pt);
      return e.getBoundingBox().move(p.subtract(e.position()));
   }

   static void drawLine(LevelRenderContext ctx, Minecraft mc, float pt, Vec3 to, int argb) {
      Vec3 eye = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.5));
      WorldBoxes.line(ctx, eye, to, argb, Cfg.get().lineWidth, true);
   }

   static boolean carries(ArmorStand s, net.minecraft.world.item.Item item) {
      for (EquipmentSlot slot : EquipmentSlot.values()) {
         try {
            if (s.getItemBySlot(slot).is(item)) return true;
         } catch (Throwable ignored) {
         }
      }
      return false;
   }

   static boolean headIs(ArmorStand s, net.minecraft.world.item.Item item) {
      return s.getItemBySlot(EquipmentSlot.HEAD).is(item);
   }

   // ---------------------------------------------------------------- Revenant

   /** Revenant Horror: boss highlight, line, and the T5 "BOOM" (TNT explosion) warning. */
   public static final class Revenant extends Boss {
      public static final Revenant INSTANCE = new Revenant();
      private long lastBoom;

      private Revenant() {
         super("revenantslayer", "Revenant Slayer", "Revenant Horror: highlight and line to your boss, BOOM warning before the T5 explosion", "Revenant Horror", "Atoned Horror");
      }

      @Override
      public String icon() {
         return "☠";
      }

      boolean highlight() {
         return Cfg.get().revHighlight;
      }

      boolean line() {
         return Cfg.get().revLine;
      }

      int color() {
         return Cfg.get().revColor;
      }

      @Override
      void tick(Minecraft mc) {
         if (this.boss == null || !Cfg.get().revBoom) return;
         for (Entity t : this.nearbyTags) {
            if (tag(t).contains("Boom!") && System.currentTimeMillis() - this.lastBoom > 4000L) {
               this.lastBoom = System.currentTimeMillis();
               HudMessage.show("§f§lBOOM! §cGet away from the boss", 2000L);
               ping();
            }
         }
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         if (this.boss != null && Cfg.get().revBoom && System.currentTimeMillis() - this.lastBoom < 3000L) {
            WorldBoxes.text(ctx, box(this.boss, pt).getCenter().add(0, 2.2, 0), "§f§lBOOM!", 1.5F, true);
         }
      }

      @Override
      void rows(VibeScreen s, List<VibeScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.revHighlight, v -> c.revHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.revColor, v -> c.revColor = v));
         r.add(s.new Toggle("Line to boss", () -> c.revLine, v -> c.revLine = v));
         r.add(s.new Toggle("Boom display", () -> c.revBoom, v -> c.revBoom = v));
      }
   }

   // ---------------------------------------------------------------- Tarantula

   /** Tarantula Broodfather: highlight (other color while invincible), line, egg sac highlight and phase display. */
   public static final class Tarantula extends Boss {
      public static final Tarantula INSTANCE = new Tarantula();
      private static final Pattern EGG_TIMER = Pattern.compile("\\d+s \\d+/\\d+");
      private long invincibleUntil;
      private final List<Entity> eggSacs = new ArrayList<>();

      private Tarantula() {
         super("tarantulaslayer", "Tarantula Slayer", "Tarantula Broodfather: highlight (changes when invincible), line, egg sac highlight and T5 phase", "Tarantula Broodfather", "Conjoined Brood");
      }

      @Override
      public String icon() {
         return "✺";
      }

      boolean highlight() {
         return Cfg.get().taraHighlight;
      }

      boolean line() {
         return Cfg.get().taraLine;
      }

      int color() {
         Cfg c = Cfg.get();
         return c.taraInvincible && this.invincible() ? c.taraInvColor : c.taraColor;
      }

      boolean invincible() {
         return System.currentTimeMillis() < this.invincibleUntil;
      }

      @Override
      public void init() {
         super.init();
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled()) return;
            if (strip(msg.getString()).startsWith("You need to kill the Broodfather's hatchlings")) this.invincibleUntil = System.currentTimeMillis() + 6000L;
         });
      }

      @Override
      void tick(Minecraft mc) {
         this.eggSacs.clear();
         if (!Cfg.get().taraEggSacs || this.boss == null || mc.player.tickCount % 4 != 0) return;
         for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(30), x -> x instanceof ArmorStand || x instanceof Display.TextDisplay)) {
            String t = tag(e);
            if (t != null && (t.equalsIgnoreCase("SHOOT ME!") || EGG_TIMER.matcher(t).matches())) this.eggSacs.add(e);
         }
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         for (Entity e : this.eggSacs) {
            Vec3 p = e.getPosition(pt);
            AABB box = new AABB(p.x - 0.5, p.y - 1.5, p.z - 0.5, p.x + 0.5, p.y - 0.5, p.z + 0.5);
            WorldBoxes.filled(ctx, box, 0x50000000 | Palette.rgb(c.taraEggColor), true);
            WorldBoxes.outline(ctx, box, Palette.argb(c.taraEggColor), c.lineWidth, true);
         }
         if (this.boss != null && c.taraPhase) {
            String text = this.invincible() ? "§e§lKill hatchlings!" : this.bossTag().contains("V") && this.bossTag().contains("Conjoined") ? "§cPhase 2" : "§aDamage phase";
            WorldBoxes.text(ctx, box(this.boss, pt).getCenter().add(0, 2.0, 0), text, 1.2F, true);
         }
      }

      @Override
      void rows(VibeScreen s, List<VibeScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.taraHighlight, v -> c.taraHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.taraColor, v -> c.taraColor = v));
         r.add(s.new Toggle("Mark when invincible", () -> c.taraInvincible, v -> c.taraInvincible = v));
         r.add(s.new ColorPicker("Invincible color", () -> c.taraInvColor, v -> c.taraInvColor = v));
         r.add(s.new Toggle("Phase display", () -> c.taraPhase, v -> c.taraPhase = v));
         r.add(s.new Toggle("Line to boss", () -> c.taraLine, v -> c.taraLine = v));
         r.add(s.new Toggle("Highlight egg sacs", () -> c.taraEggSacs, v -> c.taraEggSacs = v));
         r.add(s.new ColorPicker("Egg sac color", () -> c.taraEggColor, v -> c.taraEggColor = v));
      }
   }

   // ---------------------------------------------------------------- Sven

   /** Sven Packmaster: highlight, line, Bloodfrenzy stacks display + alert, mute Wolf Repellent. */
   public static final class Sven extends Boss {
      public static final Sven INSTANCE = new Sven();
      private static final Pattern TIMER = Pattern.compile(".*?(?:(\\d+) )?\\d+:\\d+");
      private int frenzy = -1;
      private boolean alerted;
      private final SvenPack pack = new SvenPack();

      private Sven() {
         super("svenslayer", "Sven Slayer", "Sven Packmaster: highlight, line, the wolf to kill in T5, Bloodfrenzy stacks display and alert, mute Wolf Repellent", "Sven Packmaster", "Packmaster Soul", "Sven Alpha");
      }

      @Override
      public String icon() {
         return "♞";
      }

      boolean highlight() {
         return Cfg.get().svenHighlight && !this.hiding();
      }

      boolean line() {
         return Cfg.get().svenLine && !this.hiding();
      }

      /** While the wolf to kill is marked, the boss inside it isn't. */
      private boolean hiding() {
         return Cfg.get().svenTarget && this.pack.target(Minecraft.getInstance()) != null;
      }

      @Override
      protected void onToggle(boolean enabled) {
         super.onToggle(enabled);
         this.pack.reset();
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         Entity wolf = c.svenTarget ? this.pack.target(mc) : null;
         if (wolf == null) return;
         AABB box = box(wolf, pt);
         int argb = Palette.argb(c.svenTargetColor);
         WorldBoxes.filled(ctx, box, 0x50000000 | Palette.rgb(c.svenTargetColor), true);
         WorldBoxes.outline(ctx, box, argb, c.lineWidth, true);
         WorldBoxes.text(ctx, new Vec3(box.getCenter().x, box.maxY + 1.2, box.getCenter().z), "§c§lKILL §f" + this.pack.targetName(), 1.5F, true);
         if (c.svenTargetLine) drawLine(ctx, mc, pt, box.getCenter(), argb);
      }

      int color() {
         return Cfg.get().svenColor;
      }

      @Override
      public void init() {
         super.init();
         TextHud.register("Bloodfrenzy", "svenfrenzy", () -> Cfg.get().svenFrenzyPos, new HudPos(0.45F, 0.30F), () -> this.isEnabled() && Cfg.get().svenFrenzyHud,
            () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
               int s = preview ? 3 : this.frenzy;
               return s < 0 || (!preview && this.boss == null) ? List.of() : List.of("§cBloodfrenzy: §4" + s);
            });
         PacketHooks.register(packet -> {
            if (!this.isEnabled() || !Cfg.get().svenMuteRepellent || !(packet instanceof ClientboundSoundPacket p)) return false;
            String id = p.getSound().value().location().getPath();
            float pitch = p.getPitch();
            return id.equals("item.trident.riptide_1") && Math.abs(pitch - 1.7936507F) < 0.01F
               || id.equals("entity.generic.extinguish_fire") && Math.abs(pitch - 1.5873016F) < 0.01F;
         });
      }

      @Override
      void tick(Minecraft mc) {
         if (Cfg.get().svenTarget) this.pack.tick(mc);
         else this.pack.reset();
         if (this.boss == null) {
            this.frenzy = -1;
            this.alerted = false;
            return;
         }
         int stacks = -1;
         for (Entity t : this.nearbyTags) {
            Matcher m = TIMER.matcher(tag(t));
            if (m.matches()) stacks = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
         }
         this.frenzy = stacks;
         Cfg c = Cfg.get();
         if (c.svenFrenzyAlert && stacks >= c.svenFrenzyStacks && !this.alerted) {
            this.alerted = true;
            HudMessage.show("§c§lRIGHT CLICK! §7(" + stacks + " Bloodfrenzy)", 2000L);
            ping();
         } else if (stacks < c.svenFrenzyStacks) this.alerted = false;
      }

      @Override
      void rows(VibeScreen s, List<VibeScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.svenHighlight, v -> c.svenHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.svenColor, v -> c.svenColor = v));
         r.add(s.new Toggle("Line to boss", () -> c.svenLine, v -> c.svenLine = v));
         r.add(s.new Toggle("Highlight wolf to kill (T5)", () -> c.svenTarget, v -> c.svenTarget = v));
         r.add(s.new ColorPicker("Wolf to kill color", () -> c.svenTargetColor, v -> c.svenTargetColor = v));
         r.add(s.new Toggle("Line to wolf to kill", () -> c.svenTargetLine, v -> c.svenTargetLine = v));
         r.add(s.new Toggle("Bloodfrenzy display", () -> c.svenFrenzyHud, v -> c.svenFrenzyHud = v));
         r.add(s.new Toggle("Bloodfrenzy alert", () -> c.svenFrenzyAlert, v -> c.svenFrenzyAlert = v));
         r.add(s.new Slider("Alert stacks", 1.0, 20.0, 1.0, () -> c.svenFrenzyStacks, v -> c.svenFrenzyStacks = (int) Math.round(v), v -> String.valueOf(Math.round(v))));
         r.add(s.new Toggle("Mute Wolf Repellent", () -> c.svenMuteRepellent, v -> c.svenMuteRepellent = v));
      }
   }

   // ---------------------------------------------------------------- Voidgloom

   /** Voidgloom Seraph: highlight, line, Yang Glyph (beacon) highlight/warning/line, Nukekubi skulls, phase display. */
   public static final class Voidgloom extends Boss {
      public static final Voidgloom INSTANCE = new Voidgloom();
      private static final Pattern HITS = Pattern.compile("(\\d+) Hits?");
      private final List<Entity> flying = new ArrayList<>();
      private final List<Entity> skulls = new ArrayList<>();
      private final List<BlockPos> beacons = new ArrayList<>();
      private final java.util.Map<BlockPos, Long> beaconSince = new java.util.HashMap<>();
      private String phase = "";
      private boolean warned;
      private long lastBossSeen;

      private Voidgloom() {
         super("voidgloomslayer", "Voidgloom Slayer", "Voidgloom Seraph: highlight, line, beacon highlight/warning/line, Nukekubi skulls and phase (hits / laser / damage)", "Voidgloom Seraph");
      }

      @Override
      public String icon() {
         return "◈";
      }

      boolean highlight() {
         return Cfg.get().voidHighlight;
      }

      boolean line() {
         return Cfg.get().voidLine;
      }

      int color() {
         return Cfg.get().voidColor;
      }

      @Override
      public void init() {
         super.init();
         TextHud.register("Voidgloom Phase", "voidphase", () -> Cfg.get().voidPhasePos, new HudPos(0.45F, 0.34F), () -> this.isEnabled() && Cfg.get().voidPhase,
            () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
               String p = preview ? "§d42 Hits" : this.phase;
               return p.isEmpty() || (!preview && this.boss == null) ? List.of() : List.of("§5Voidgloom: " + p);
            });
      }

      @Override
      void tick(Minecraft mc) {
         this.flying.clear();
         this.skulls.clear();
         long nowMs = System.currentTimeMillis();
         if (this.boss != null) this.lastBossSeen = nowMs;
         boolean fight = nowMs - this.lastBossSeen < 20000L;
         if (!fight) {
            this.beacons.clear();
            this.beaconSince.clear();
            this.phase = "";
            this.warned = false;
            return;
         }
         if (this.boss != null) {
            String ph = "\u00a7aDamage";
            for (Entity t : this.nearbyTags) {
               Matcher m = HITS.matcher(tag(t));
               if (m.find()) ph = "\u00a7d" + m.group(1) + " Hits";
            }
            if (this.boss.getVehicle() != null) ph = "\u00a7cLaser";
            this.phase = ph;
         }
         Entity centre = this.boss != null ? this.boss : mc.player;
         for (Entity e : mc.level.getEntities(mc.player, centre.getBoundingBox().inflate(24), x -> x instanceof ArmorStand)) {
            ArmorStand s = (ArmorStand) e;
            if (carries(s, Items.BEACON)) this.flying.add(s);
            else if (this.boss != null && headIs(s, Items.PLAYER_HEAD) && s.isInvisible() && !s.hasCustomName() && e.distanceTo(this.boss) < 12) this.skulls.add(s);
         }
         if (mc.player.tickCount % 4 == 0) {
            java.util.Set<BlockPos> now = new java.util.LinkedHashSet<>();
            for (Entity c0 : this.boss != null ? List.of(this.boss, (Entity) mc.player) : List.of((Entity) mc.player)) {
               BlockPos c = c0.blockPosition();
               for (BlockPos p : BlockPos.betweenClosed(c.offset(-16, -6, -16), c.offset(16, 6, 16))) {
                  if (mc.level.getBlockState(p).is(Blocks.BEACON)) now.add(p.immutable());
               }
            }
            this.beaconSince.keySet().retainAll(now);
            for (BlockPos p : now) this.beaconSince.putIfAbsent(p, nowMs);
            this.beacons.clear();
            this.beacons.addAll(now);
         }
         boolean any = !this.flying.isEmpty() || !this.beacons.isEmpty();
         if (any && Cfg.get().voidBeaconWarn && !this.warned) {
            this.warned = true;
            HudMessage.show("§4§lBEACON! §fBreak it", 2000L);
            ping();
         } else if (!any) this.warned = false;
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         int bc = Palette.argb(c.voidBeaconColor);
         if (c.voidBeacon) {
            for (Entity e : this.flying) {
               AABB b = box(e, pt);
               AABB head = new AABB(b.getCenter().x - 0.3, b.maxY - 0.3, b.getCenter().z - 0.3, b.getCenter().x + 0.3, b.maxY + 0.3, b.getCenter().z + 0.3);
               WorldBoxes.outline(ctx, head, bc, c.lineWidth, true);
               if (c.voidBeaconLine) drawLine(ctx, mc, pt, head.getCenter(), bc);
            }
            for (BlockPos p : this.beacons) {
               AABB b = new AABB(p);
               WorldBoxes.filled(ctx, b, 0x60000000 | Palette.rgb(c.voidBeaconColor), true);
               WorldBoxes.outline(ctx, b, bc, c.lineWidth, true);
               long since = this.beaconSince.getOrDefault(p, System.currentTimeMillis());
               double left = Math.max(0, 5.0 - (System.currentTimeMillis() - since) / 1000.0);
               WorldBoxes.text(ctx, b.getCenter().add(0, 1, 0), "§4Beacon §b" + String.format(Locale.ROOT, "%.1fs", left), 1.5F, true);
               if (c.voidBeaconLine) drawLine(ctx, mc, pt, b.getCenter(), bc);
            }
         }
         if (c.voidSkulls) {
            int sc = Palette.argb(c.voidSkullColor);
            for (Entity e : this.skulls) {
               AABB b = box(e, pt);
               AABB head = new AABB(b.getCenter().x - 0.35, b.maxY - 0.5, b.getCenter().z - 0.35, b.getCenter().x + 0.35, b.maxY + 0.2, b.getCenter().z + 0.35);
               WorldBoxes.outline(ctx, head, sc, c.lineWidth, true);
               if (c.voidSkullLine) drawLine(ctx, mc, pt, head.getCenter(), sc);
            }
         }
      }

      @Override
      void rows(VibeScreen s, List<VibeScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.voidHighlight, v -> c.voidHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.voidColor, v -> c.voidColor = v));
         r.add(s.new Toggle("Line to boss", () -> c.voidLine, v -> c.voidLine = v));
         r.add(s.new Toggle("Phase display", () -> c.voidPhase, v -> c.voidPhase = v));
         r.add(s.new Header("Yang Glyph (Beacon)"));
         r.add(s.new Toggle("Highlight beacon", () -> c.voidBeacon, v -> c.voidBeacon = v));
         r.add(s.new ColorPicker("Beacon color", () -> c.voidBeaconColor, v -> c.voidBeaconColor = v));
         r.add(s.new Toggle("Beacon warning", () -> c.voidBeaconWarn, v -> c.voidBeaconWarn = v));
         r.add(s.new Toggle("Line to beacon", () -> c.voidBeaconLine, v -> c.voidBeaconLine = v));
         r.add(s.new Header("Nukekubi Skulls"));
         r.add(s.new Toggle("Highlight skulls", () -> c.voidSkulls, v -> c.voidSkulls = v));
         r.add(s.new ColorPicker("Skull color", () -> c.voidSkullColor, v -> c.voidSkullColor = v));
         r.add(s.new Toggle("Line to skulls", () -> c.voidSkullLine, v -> c.voidSkullLine = v));
      }
   }

   // ---------------------------------------------------------------- Vampire

   /** Riftstalker Bloodfiend: highlight (steak color), line, steak alert, Twinclaws title, Blood Ichor and Killer Spring. */
   public static final class Vampire extends Boss {
      public static final Vampire INSTANCE = new Vampire();
      private boolean steakSent;
      private long twinAt;
      private final List<Entity> heads = new ArrayList<>();

      private Vampire() {
         super("vampireslayer", "Vampire Slayer", "Riftstalker Bloodfiend: highlight (turns color when steakable), line, steak alert, Twinclaws title, Ichor and Spring highlight", "Bloodfiend");
      }

      @Override
      public String icon() {
         return "♰";
      }

      boolean highlight() {
         return Cfg.get().vampHighlight;
      }

      boolean line() {
         return Cfg.get().vampLine;
      }

      boolean steakable() {
         return this.bossTag().contains("҉");
      }

      int color() {
         return this.steakable() ? Cfg.get().vampSteakColor : Cfg.get().vampColor;
      }

      @Override
      void tick(Minecraft mc) {
         Cfg c = Cfg.get();
         this.heads.clear();
         if (this.boss == null) {
            this.steakSent = false;
            return;
         }
         if (this.steakable()) {
            if (!this.steakSent && c.vampSteakAlert) {
               this.steakSent = true;
               HudMessage.show("§c§lSTEAK! §fUse your Steak Stake", 2000L);
               ping();
            }
         } else this.steakSent = false;
         boolean twin = false;
         for (Entity t : this.nearbyTags) if (tag(t).contains("TWINCLAWS")) twin = true;
         if (twin && c.vampTwinclaws && this.twinAt == 0L) {
            this.twinAt = System.currentTimeMillis() + c.vampTwinDelay;
         } else if (!twin) this.twinAt = 0L;
         if (this.twinAt > 0L && System.currentTimeMillis() >= this.twinAt) {
            this.twinAt = -1L;
            HudMessage.show("§6§lTWINCLAWS", 1500L);
            ping();
         }
         if (c.vampIchor || c.vampSpring) {
            for (Entity e : mc.level.getEntities(this.boss, this.boss.getBoundingBox().inflate(20), x -> x instanceof ArmorStand s && headIs(s, Items.PLAYER_HEAD) && !s.hasCustomName())) this.heads.add(e);
         }
      }

      @Override
      void render(LevelRenderContext ctx, Minecraft mc, float pt) {
         Cfg c = Cfg.get();
         for (Entity e : this.heads) {
            AABB b = box(e, pt);
            boolean spring = e.getBbHeight() < 1.0F; // Killer Springs are small stands, Ichors full size
            if (spring ? !c.vampSpring : !c.vampIchor) continue;
            int col = Palette.argb(spring ? c.vampSpringColor : c.vampIchorColor);
            WorldBoxes.outline(ctx, b.inflate(0.2), col, c.lineWidth, true);
            WorldBoxes.text(ctx, b.getCenter().add(0, 1.2, 0), spring ? "§4Spring" : "§4Ichor", 1.0F, true);
         }
      }

      @Override
      void rows(VibeScreen s, List<VibeScreen.Row> r, Cfg c) {
         r.add(s.new Toggle("Highlight boss", () -> c.vampHighlight, v -> c.vampHighlight = v));
         r.add(s.new ColorPicker("Highlight color", () -> c.vampColor, v -> c.vampColor = v));
         r.add(s.new ColorPicker("Can use steak color", () -> c.vampSteakColor, v -> c.vampSteakColor = v));
         r.add(s.new Toggle("Steak alert", () -> c.vampSteakAlert, v -> c.vampSteakAlert = v));
         r.add(s.new Toggle("Twinclaws title", () -> c.vampTwinclaws, v -> c.vampTwinclaws = v));
         r.add(s.new Slider("Twinclaws delay", 0.0, 1000.0, 50.0, () -> c.vampTwinDelay, v -> c.vampTwinDelay = (int) Math.round(v), v -> Math.round(v) + " ms"));
         r.add(s.new Toggle("Line to boss", () -> c.vampLine, v -> c.vampLine = v));
         r.add(s.new Toggle("Highlight Blood Ichor", () -> c.vampIchor, v -> c.vampIchor = v));
         r.add(s.new ColorPicker("Ichor color", () -> c.vampIchorColor, v -> c.vampIchorColor = v));
         r.add(s.new Toggle("Highlight Killer Spring", () -> c.vampSpring, v -> c.vampSpring = v));
         r.add(s.new ColorPicker("Spring color", () -> c.vampSpringColor, v -> c.vampSpringColor = v));
      }
   }

   // ---------------------------------------------------------------- Boss health HUD

   /** Boss Health HUD: your slayer boss's name tag lines (name, health, timer, hits) as a movable HUD element. */
   public static final class HealthHud extends Feature {
      public static final HealthHud INSTANCE = new HealthHud();
      private final List<String> lines = new ArrayList<>();
      private long seen;

      private HealthHud() {
         super("slayerhealthhud", "Boss Health HUD", "Shows your slayer boss's name tag (name, health, timer) as a movable HUD element", Category.SLAYERS, false);
      }

      @Override
      public String icon() {
         return "❤";
      }

      @Override
      public void init() {
         Cfg.get();
         SafeEvents.END_CLIENT_TICK.register(mc -> {
            if (!this.isEnabled() || mc.player == null || mc.level == null || mc.player.tickCount % 2 != 0) return;
            try {
               this.scan(mc);
            } catch (Throwable ignored) {
            }
         });
         TextHud.register("Boss Health", "slayerhealthhud", () -> Cfg.get().healthPos, new HudPos(0.40F, 0.12F), this::isEnabled, () -> Cfg.get().save(),
            () -> true, () -> 60, preview -> {
               if (preview && this.lines.isEmpty()) return List.of("§c☠ §bVoidgloom Seraph IV §a15.2M§c❤", "§c03:41", "§d42 Hits");
               if (System.currentTimeMillis() - this.seen > 1500L) return List.of();
               return new ArrayList<>(this.lines);
            });
      }

      private void scan(Minecraft mc) {
         String me = mc.player.getGameProfile().name();
         for (Entity e : spawnedBy(mc, 48.0)) {
            String t = tag(e);
            if (t == null) continue;
            String owner = owner(t);
            if (owner == null) continue;
            boolean ours = isName(owner, me);
            for (String m : new ArrayList<>(com.vibeaddons.core.util.PartyTracker.MEMBERS)) {
               if (m != null && !m.isBlank() && isName(owner, m)) ours = true;
            }
            if (!ours) continue;
            List<Entity> tags = new ArrayList<>(bossTags(mc, e));
            // Sven T5's Alpha Chiefs can carry the owner tag too.
            if (tags.stream().anyMatch(x -> SvenPack.chiefName(tag(x)) != null) && tags.stream().noneMatch(x -> tag(x).contains("Packmaster Soul"))) continue;
            LivingEntity mob = below(mc, e, 5.0);
            if (mob != null && mob.hasCustomName() && !tags.contains(mob)) tags.add(mob);
            tags.remove(e);
            tags.sort((a, b) -> Double.compare(b.getY(), a.getY()));
            List<String> out = new ArrayList<>();
            for (Entity n : tags) {
               String f = formatted(n);
               if (f != null && !strip(f).isEmpty()) out.add(f);
            }
            if (out.isEmpty()) continue;
            this.lines.clear();
            this.lines.addAll(out);
            this.seen = System.currentTimeMillis();
            return;
         }
      }

      private static String formatted(Entity e) {
         try {
            if (e instanceof Display.TextDisplay t && t.textRenderState() != null) return com.vibeaddons.core.util.ItemData.formatted(t.textRenderState().text());
            if (e.hasCustomName()) return com.vibeaddons.core.util.ItemData.formatted(e.getCustomName());
         } catch (Throwable ignored) {
         }
         return null;
      }
   }
}
