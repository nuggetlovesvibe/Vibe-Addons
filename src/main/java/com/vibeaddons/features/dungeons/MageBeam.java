package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.PacketHooks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.phys.Vec3;

/**
 * Mage Beam: replaces the firework-particle Mage beam with a clean line in your colour, and can hide the sheep the beam
 * spawns. Beam grouping from NoammAddons' MageBeam (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class MageBeam extends Feature {
   public static final MageBeam INSTANCE = new MageBeam();
   /** Average distance between two particles of one beam. */
   private static final double SPACING = 0.5;

   private static final class Beam {
      final List<Vec3> points = new ArrayList<>();
      long lastTick;
      final long born;

      Beam(Vec3 p, long tick) {
         this.points.add(p);
         this.lastTick = tick;
         this.born = tick;
      }

      Vec3 first() {
         return this.points.get(0);
      }

      Vec3 last() {
         return this.points.get(this.points.size() - 1);
      }

      boolean inLine(Vec3 p) {
         if (this.points.size() < 2) {
            return p.distanceToSqr(this.last()) < 4.0;
         }
         Vec3 dir = this.last().subtract(this.first()).normalize();
         boolean onLine = Math.abs(dir.dot(p.subtract(this.last()).normalize())) > 0.99;
         return onLine && p.distanceToSqr(this.last()) < SPACING * SPACING * 4;
      }
   }

   private final List<Beam> beams = new ArrayList<>();
   private final Set<Integer> hiddenSheep = new HashSet<>();
   /** Every point of the live beams, to drop Hypixel's duplicate copy of each beam. */
   private final Set<Vec3> seen = new HashSet<>();
   private long tick;

   private MageBeam() {
      super("magebeam", "Mage Beam", "Draws the Mage beam as a clean coloured line and hides its particles and sheep", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⚡";
   }

   @Override
   public int iconColor() {
      return 0xFF74C0FC;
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
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         this.tick++;
         if (mc.level == null || mc.player == null || !this.isEnabled()) {
            this.beams.clear();
            this.hiddenSheep.clear();
            this.seen.clear();
            return;
         }
         long life = c().duration;
         if (this.beams.removeIf(b -> this.tick - b.lastTick > life)) {
            this.seen.clear();
            for (Beam b : this.beams) {
               this.seen.addAll(b.points);
            }
         }
         this.hiddenSheep.removeIf(id -> mc.level.getEntity(id) == null);
         if (c().hideSheep && Dungeon.inDungeon()) {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof Sheep && e.tickCount < 5 && e.distanceToSqr(mc.player) < 9.0) {
                  this.hiddenSheep.add(e.getId());
               }
            }
         }
      });
      PacketHooks.register(this::onPacket);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   /**
    * The beam is read straight from the particle packets, before Render Optimiser, the particle setting or any other mod
    * can drop the particles, so it works with particles turned off. Returns true to drop the packet.
    */
   private boolean onPacket(Packet<?> packet) {
      if (!this.isEnabled()) {
         return false;
      }
      if (packet instanceof ClientboundLevelParticlesPacket p) {
         //#if MC >= 26.3
         //$$ var type = p.particle().getType();
         //$$ Vec3 at = new Vec3(p.x(), p.y(), p.z());
         //#else
         var type = p.getParticle().getType();
         Vec3 at = new Vec3(p.getX(), p.getY(), p.getZ());
         //#endif
         if (type != ParticleTypes.FIREWORK || !Dungeon.inDungeon()) {
            return false;
         }
         Config c = c();
         if (c.drawBeam) {
            this.addPoint(at);
         }
         return c.hideParticles;
      }
      if (packet instanceof ClientboundAddEntityPacket a && a.getType() == EntityTypes.SHEEP && c().hideSheep) {
         Minecraft mc = Minecraft.getInstance();
         // The beam sheep spawns right on the Mage: drop it before it ever appears.
         return mc.player != null && mc.player.distanceToSqr(a.getX(), a.getY(), a.getZ()) < 9.0 && Dungeon.inDungeon();
      }
      return false;
   }

   public static boolean hideEntity(Entity e) {
      return INSTANCE.isEnabled() && !INSTANCE.hiddenSheep.isEmpty() && INSTANCE.hiddenSheep.contains(e.getId());
   }

   private void addPoint(Vec3 p) {
      if (!this.seen.add(p)) {
         return; // Hypixel sends each beam twice
      }
      // Spammed beams arrive interleaved: give the point to whichever live beam it continues, not just the newest.
      Beam best = null;
      double bestDist = Double.MAX_VALUE;
      for (Beam b : this.beams) {
         if (this.tick - b.lastTick > 1 || !b.inLine(p)) {
            continue;
         }
         double d = p.distanceToSqr(b.last());
         if (d < bestDist) {
            bestDist = d;
            best = b;
         }
      }
      if (best != null) {
         best.points.add(p);
         best.lastTick = this.tick;
      } else {
         this.beams.add(new Beam(p, this.tick));
      }
   }

   private void render(LevelRenderContext ctx) {
      if (!this.isEnabled() || this.beams.isEmpty()) {
         return;
      }
      Config c = c();
      float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
      int i = 0;
      for (Iterator<Beam> it = this.beams.iterator(); it.hasNext(); i++) {
         Beam b = it.next();
         if (b.points.size() < 4) {
            continue;
         }
         float alpha = 1.0F;
         if (c.fade) {
            alpha = 1.0F - Math.min(1.0F, (this.tick - b.lastTick + pt) / Math.max(1.0F, c.duration));
         }
         int rgb = Palette.rgb(c.color, i * 0.15F);
         WorldBoxes.line(ctx, b.first(), b.last(), Math.round(alpha * 255.0F) << 24 | rgb, c.lineWidth, c.throughWalls);
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.beams.clear();
      this.seen.clear();
      this.hiddenSheep.clear();
   }

   public static final class Config {
      private static Config instance;
      public boolean drawBeam = true;
      public int color = 17;
      public float lineWidth = 3.0F;
      public int duration = 40;
      public boolean fade = true;
      public boolean throughWalls = false;
      public boolean hideParticles = true;
      public boolean hideSheep = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("magebeam", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("magebeam", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Mage Beam", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Beam"));
         this.rows.add(new Toggle("Draw custom beam", () -> c.drawBeam, v -> c.drawBeam = v));
         this.rows.add(new ColorPicker("Beam color", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Line width", 1.0, 8.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format(java.util.Locale.ROOT, "%.1f", v)));
         this.rows.add(new Slider("Duration", 5.0, 100.0, 5.0, () -> c.duration, v -> c.duration = (int)Math.round(v), v -> Math.round(v) + " ticks"));
         this.rows.add(new Toggle("Fade out", () -> c.fade, v -> c.fade = v));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Header("Hide"));
         this.rows.add(new Toggle("Hide beam particles", () -> c.hideParticles, v -> c.hideParticles = v));
         this.rows.add(new Toggle("Hide beam sheep", () -> c.hideSheep, v -> c.hideSheep = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
