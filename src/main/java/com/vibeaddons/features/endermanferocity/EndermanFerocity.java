package com.vibeaddons.features.endermanferocity;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SoundLog;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

/**
 * Ferocity Tracker: counts Ferocity procs (extra strikes) on any mob near you, with a per-boss count for your Voidgloom
 * Seraph, and shows your Fatal Tempo bonus.
 *
 * <p>Each Ferocity strike plays a zombie wooden door sound at the mob, so procs are counted from those sounds as the game
 * plays them (after any server-side remapping), within a radius of you. The sounds are configurable and
 * {@code /vibe ferodebug} logs nearby sounds so the right one can be picked in game.
 *
 * <p>Fatal Tempo: every hit gives +10% Ferocity per level for 3s, each hit expiring on its own, capped at +200%. A
 * Terminator shot counts as 3 hits. Hits are counted from your attacks and bow shots with a Fatal Tempo weapon held.
 */
public final class EndermanFerocity extends Feature {
   public static final EndermanFerocity INSTANCE = new EndermanFerocity();
   private static final Pattern OWNER_TAG = Pattern.compile("^(.{1,40}?)['’]s\\s+SLAYER BOSS", Pattern.CASE_INSENSITIVE);
   private static final long TEMPO_MS = 3000L;
   private static final int TEMPO_CAP = 200;
   static final List<String> DEFAULT_SOUNDS = List.of("minecraft:entity.zombie.break_wooden_door", "minecraft:entity.zombie.attack_wooden_door");
   private static Set<String> soundCache;
   private static long debugUntil;

   private final ArrayDeque<long[]> tempoHits = new ArrayDeque<>(); // {time, stacks}
   private final ArrayDeque<Long> recentProcs = new ArrayDeque<>();
   private int tempoLevel;
   private boolean prevAttackDown;

   private Entity boss;
   private long bossStart = -1L;
   private int bossProcs;
   private int bossHits;
   private int sessionProcs;
   private int bossesKilled;
   private long lastProc;

   private EndermanFerocity() {
      super("endermanferocity", "Ferocity Tracker", "Counts Ferocity procs on every mob (per boss on Voidgloom) and shows your Fatal Tempo bonus", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "⫽";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Enderman Ferocity", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled()));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("enderman_ferocity"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || !this.visible()) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.isEnabled() && player == mc.player) {
            this.onHit(player.getMainHandItem());
            if (entity == this.boss) {
               this.bossHits++;
            }
         }
         return InteractionResult.PASS;
      });
      UseItemCallback.EVENT.register((player, level, hand) -> {
         Minecraft mc = Minecraft.getInstance();
         ItemStack s = player.getItemInHand(hand);
         if (this.isEnabled() && player == mc.player && s.getItem() instanceof BowItem) {
            this.onHit(s);
         }
         return InteractionResult.PASS;
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.prevAttackDown = false;
            return;
         }
         // Shortbows (Terminator etc.) shoot on left click too, which isn't an entity attack.
         boolean down = mc.options.keyAttack.isDown();
         if (down && !this.prevAttackDown && mc.gui.screen() == null && shortbow(mc.player.getMainHandItem())) {
            this.onHit(mc.player.getMainHandItem());
         }
         this.prevAttackDown = down;
         long now = System.currentTimeMillis();
         while (!this.tempoHits.isEmpty() && now - this.tempoHits.peekFirst()[0] > TEMPO_MS) {
            this.tempoHits.pollFirst();
         }
         while (!this.recentProcs.isEmpty() && now - this.recentProcs.peekFirst() > 1000L) {
            this.recentProcs.pollFirst();
         }
         int idle = c().resetAfter;
         if (idle > 0 && this.sessionProcs > 0 && !this.inFight() && now - this.lastProc > idle * 1000L) {
            this.sessionProcs = 0; // idle: start a fresh count
         }
         if (mc.player.tickCount % 5 == 0) {
            this.scanBoss(mc);
         }
      });
   }

   private static boolean shortbow(ItemStack s) {
      if (s == null || s.isEmpty() || !(s.getItem() instanceof BowItem)) {
         return false;
      }
      if (ItemData.id(s).equals("TERMINATOR")) {
         return true;
      }
      for (String line : ItemData.lore(s)) {
         if (Skyblock.strip(line).contains("Shortbow")) {
            return true;
         }
      }
      return false;
   }

   private static int tempoLevel(ItemStack s) {
      return ItemData.tag(s).getCompoundOrEmpty("enchantments").getIntOr("ultimate_fatal_tempo", 0);
   }

   private void onHit(ItemStack held) {
      int lvl = tempoLevel(held);
      if (lvl <= 0) {
         return;
      }
      this.tempoLevel = lvl;
      this.tempoHits.addLast(new long[]{System.currentTimeMillis(), ItemData.id(held).equals("TERMINATOR") ? 3 : 1});
   }

   /** Fatal Tempo Ferocity bonus right now, in percent. */
   int tempoPercent() {
      int stacks = 0;
      long now = System.currentTimeMillis();
      for (long[] h : this.tempoHits) {
         if (now - h[0] <= TEMPO_MS) {
            stacks += (int)h[1];
         }
      }
      return Math.min(TEMPO_CAP, stacks * this.tempoLevel * 10);
   }

   /** Seconds until the newest Fatal Tempo hit expires (when the bonus fully drops). */
   double tempoLeft() {
      if (this.tempoHits.isEmpty()) {
         return 0.0;
      }
      return Math.max(0.0, (TEMPO_MS - (System.currentTimeMillis() - this.tempoHits.peekLast()[0])) / 1000.0);
   }

   /** Toggles chat logging of nearby sounds for 30s, to find the ferocity sound in game. */
   public static void toggleDebug() {
      if (debugUntil > System.currentTimeMillis()) {
         debugUntil = 0L;
         Chat.mod("§7Ferocity debug §coff");
      } else {
         debugUntil = System.currentTimeMillis() + 30_000L;
         Chat.mod("§7Ferocity debug §aon §7for 30s: hit a mob. §aGreen §7= counted as a proc, §fwhite §7= other sounds within 8 blocks.");
      }
   }

   /** Called for every sound the client plays (from the sound manager mixin). */
   public static void onSound(SoundInstance sound) {
      if (sound == null || sound.isRelative()) {
         return;
      }
      Identifier id = sound.getIdentifier();
      if (id == null) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return;
      }
      String key = id.toString();
      double d2 = mc.player.distanceToSqr(sound.getX(), sound.getY(), sound.getZ());
      boolean on = INSTANCE.isEnabled();
      if (soundCache == null) {
         soundCache = new HashSet<>(c().sounds);
      }
      int r = c().radius;
      boolean proc = on && soundCache.contains(key) && d2 <= r * r;
      if (debugUntil > System.currentTimeMillis() && d2 <= 64.0 && !key.contains(".step") && !key.contains("ambient")) {
         Chat.mod((proc ? "§a" : "§f") + key + " §8" + String.format(Locale.ROOT, "%.1f", Math.sqrt(d2)) + "m");
      }
      if (proc) {
         INSTANCE.onProc(sound.getX(), sound.getY(), sound.getZ());
      }
   }

   private void onProc(double x, double y, double z) {
      long now = System.currentTimeMillis();
      if (this.boss != null && !this.boss.isRemoved() && this.boss.distanceToSqr(x, y, z) < 36.0) {
         this.bossProcs++;
      }
      this.sessionProcs++;
      this.recentProcs.addLast(now);
      this.lastProc = now;
   }

   private static String tagText(Entity e) {
      try {
         if (e instanceof ArmorStand s && s.hasCustomName()) {
            return Skyblock.strip(s.getName().getString());
         }
         if (e instanceof Display.TextDisplay t && t.textRenderState() != null) {
            return Skyblock.strip(t.textRenderState().text().getString());
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** Finds your own Voidgloom Seraph: an "<you>'s SLAYER BOSS" tag with a Voidgloom tag and an Enderman under it. */
   private void scanBoss(Minecraft mc) {
      if (this.boss != null && !this.boss.isRemoved() && this.boss.isAlive()) {
         return;
      }
      if (this.boss != null) {
         this.endFight(this.boss.isRemoved() || !this.boss.isAlive());
      }
      String self = mc.player.getName().getString();
      for (Entity e : mc.level.entitiesForRendering()) {
         String t = tagText(e);
         if (t == null) {
            continue;
         }
         Matcher m = OWNER_TAG.matcher(t);
         if (!m.find() || !m.group(1).toLowerCase(Locale.ROOT).contains(self.toLowerCase(Locale.ROOT))) {
            continue;
         }
         if (!voidgloomNear(mc, e)) {
            continue;
         }
         Entity mob = enderman(mc, e);
         if (mob != null) {
            this.boss = mob;
            this.bossStart = System.currentTimeMillis();
            this.bossProcs = 0;
            this.bossHits = 0;
            return;
         }
      }
   }

   private static boolean voidgloomNear(Minecraft mc, Entity tag) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e.distanceToSqr(tag) > 9.0) {
            continue;
         }
         String t = tagText(e);
         if (t != null && t.contains("Voidgloom Seraph")) {
            return true;
         }
      }
      return false;
   }

   private static Entity enderman(Minecraft mc, Entity tag) {
      Entity best = null;
      double bestD = 9.0;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof EnderMan) || e.isRemoved()) {
            continue;
         }
         double dx = e.getX() - tag.getX();
         double dz = e.getZ() - tag.getZ();
         double dy = tag.getY() - e.getY();
         if (dy < -1.0 || dy > 5.0) {
            continue;
         }
         double d = dx * dx + dz * dz;
         if (d < bestD) {
            bestD = d;
            best = e;
         }
      }
      return best;
   }

   private void endFight(boolean killed) {
      long secs = Math.max(1L, (System.currentTimeMillis() - this.bossStart) / 1000L);
      if (killed && c().chatSummary && this.bossProcs > 0) {
         this.bossesKilled++;
         Chat.mod("§5Voidgloom §7done: §c" + this.bossProcs + " §7ferocity procs in §f" + secs + "s §8(§7"
            + String.format(Locale.ROOT, "%.1f", this.bossProcs / (double)secs) + "/s"
            + (this.bossHits > 0 ? ", " + String.format(Locale.ROOT, "%.2f", this.bossProcs / (double)this.bossHits) + " per hit" : "") + "§8)");
      }
      this.boss = null;
      this.bossStart = -1L;
   }

   void reset() {
      this.sessionProcs = 0;
      this.bossesKilled = 0;
      this.bossProcs = 0;
      this.bossHits = 0;
      this.recentProcs.clear();
      this.tempoHits.clear();
   }

   private boolean inFight() {
      return this.boss != null;
   }

   private boolean visible() {
      if (!c().hideIdle) {
         return true;
      }
      long now = System.currentTimeMillis();
      return this.inFight() || this.tempoPercent() > 0 || now - this.lastProc < 5000L;
   }

   private String[] text(boolean preview) {
      Config c = c();
      boolean sample = preview && !this.inFight() && this.sessionProcs == 0;
      String top;
      if (sample) {
         top = "Fero procs: 47 (6/s)";
      } else if (this.inFight()) {
         top = "Fero procs: " + this.bossProcs + " (" + this.recentProcs.size() + "/s)";
      } else {
         top = "Fero procs: " + this.sessionProcs + " (" + this.recentProcs.size() + "/s)";
      }
      StringBuilder sub = new StringBuilder();
      if (c.showTempo) {
         int pct = sample ? 150 : this.tempoPercent();
         double left = sample ? 2.4 : this.tempoLeft();
         if (sample || this.tempoLevel > 0) {
            sub.append("Fatal Tempo +").append(pct).append("%");
            if (pct > 0) {
               sub.append(String.format(Locale.ROOT, " %.1fs", left));
            }
            if (pct >= TEMPO_CAP) {
               sub.append(" MAX");
            }
         }
      }
      if (c.showSession && (sample || this.inFight())) {
         sub.append(sub.isEmpty() ? "" : "  ").append("Session ").append(sample ? 812 : this.sessionProcs);
      }
      return new String[]{top, sub.toString()};
   }

   private int[] size(boolean preview) {
      String[] t = this.text(preview);
      return Bubble.size(c().bubble, t[0], t[1]);
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      String[] t = this.text(preview);
      Bubble.draw(g, c().bubble, "⫽", t[0], t[1], 1.0F);
   }

   public static final class Config {
      private static Config instance;
      public int radius = 12;
      public List<String> sounds = new ArrayList<>(DEFAULT_SOUNDS);
      public boolean showTempo = true;
      public boolean showSession = true;
      public boolean chatSummary = true;
      public boolean hideIdle = true;
      /** Seconds without a proc before the count resets; 0 = never. */
      public int resetAfter = 10;
      public Bubble.Style bubble = defaultStyle();
      public HudPos pos = new HudPos(0.02F, 0.55F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.titleColor = 12;
         s.subColor = 13;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("endermanferocity", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.bubble == null) instance.bubble = defaultStyle();
            if (instance.sounds == null || instance.sounds.isEmpty()) instance.sounds = new ArrayList<>(DEFAULT_SOUNDS);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("endermanferocity", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Ferocity Tracker", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Reset counts", () -> "Reset", () -> {
            INSTANCE.reset();
            return null;
         }));
         this.rows.add(new Header("Counting"));
         this.rows.add(new Slider("Count radius", 4.0, 40.0, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> Math.round(v) + " blocks"));
         this.rows.add(new Slider("Reset after idle", 0.0, 60.0, 1.0, () -> c.resetAfter, v -> c.resetAfter = (int)Math.round(v), v -> Math.round(v) == 0 ? "Never" : Math.round(v) + "s"));
         this.rows.add(new Toggle("Chat summary after boss", () -> c.chatSummary, v -> c.chatSummary = v));
         this.rows.add(new Header("Display"));
         this.rows.add(new Toggle("Show Fatal Tempo", () -> c.showTempo, v -> c.showTempo = v));
         this.rows.add(new Toggle("Show session total", () -> c.showSession, v -> c.showSession = v));
         this.rows.add(new Toggle("Hide when idle", () -> c.hideIdle, v -> c.hideIdle = v));
         this.rows.add(new ColorPicker("Procs colour", () -> c.bubble.titleColor, v -> c.bubble.titleColor = v));
         this.rows.add(new ColorPicker("Details colour", () -> c.bubble.subColor, v -> c.bubble.subColor = v));
         this.rows.add(new Toggle("Icon", () -> c.bubble.icon, v -> c.bubble.icon = v));
         this.rows.add(new Toggle("Accent bar", () -> c.bubble.accent, v -> c.bubble.accent = v));
         this.rows.add(new Slider("Opacity", 0.0, 100.0, 5.0, () -> c.bubble.opacity, v -> c.bubble.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.bubble.outline, v -> c.bubble.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.bubble.textShadow, v -> c.bubble.textShadow = v));
         this.rows.add(new Header("Ferocity sounds (on = counted)"));
         Set<String> listed = new HashSet<>();
         for (String id : new ArrayList<>(c.sounds)) {
            this.rows.add(this.sound(id));
            listed.add(id);
         }
         for (String id : DEFAULT_SOUNDS) {
            if (listed.add(id)) {
               this.rows.add(this.sound(id));
            }
         }
         this.rows.add(new Header("Heard in the last 30s"));
         this.rows.add(new Link("Refresh list", () -> "Refresh", () -> {
            this.rebuild();
            return null;
         }));
         int n = 0;
         for (SoundLog.Heard h : SoundLog.recent(30_000L, true)) {
            if (listed.contains(h.id()) || h.id().contains(".step")) {
               continue;
            }
            this.rows.add(this.sound(h.id()));
            if (++n >= 15) {
               break;
            }
         }
      }

      private Toggle sound(String id) {
         Config c = Config.get();
         String label = id.startsWith("minecraft:") ? id.substring(10) : id;
         return new Toggle(label, () -> c.sounds.contains(id), v -> {
            c.sounds.remove(id);
            if (v) {
               c.sounds.add(id);
            }
            soundCache = null;
         });
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         soundCache = null;
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
         soundCache = null;
      }
   }
}
