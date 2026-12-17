package com.vibeaddons.features.diana;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.PacketHooks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Diana: marks burrows from their particles and, after using the Ancestral Spade, draws the direction its particle
 * trail points in, so the next burrow is somewhere along that line.
 */
public final class DianaGuesser extends Feature {
   public static final DianaGuesser INSTANCE = new DianaGuesser();
   private final List<Vec3> trail = new ArrayList<>();
   private long trailAt;
   private volatile Vec3 lineFrom;
   private volatile Vec3 lineDir;
   /** burrow block -> last time particles were seen there */
   private final Map<BlockPos, Long> burrows = new HashMap<>();
   private final Map<BlockPos, Integer> hits = new HashMap<>();

   private DianaGuesser() {
      super("dianaguesser", "Diana Burrow Guesser", "Marks Diana burrows and shows the direction the Ancestral Spade points to", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⛏";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public void init() {
      PacketHooks.register(this::onPacket);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled()) return;
         try {
            long now = System.currentTimeMillis();
            synchronized (this.burrows) {
               this.burrows.values().removeIf(t -> now - t > 8000L);
               for (BlockPos b : this.burrows.keySet()) {
                  AABB box = new AABB(b);
                  WorldBoxes.filled(ctx, box, 0x50FFAA00, true);
                  WorldBoxes.outline(ctx, box, 0xFFFFAA00, 2.0F, true);
                  WorldBoxes.text(ctx, Vec3.atCenterOf(b).add(0, 1.2, 0), "§6Burrow", 1.0F, true);
               }
            }
            Vec3 f = this.lineFrom, d = this.lineDir;
            if (f != null && d != null && now - this.trailAt < 60_000L) {
               if (Opts.b("dianaguesser", "line", true)) WorldBoxes.line(ctx, f, f.add(d.scale(Opts.n("dianaguesser", "len", 150))), 0xFF55FFFF, 2.0F, true);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private boolean onPacket(Packet<?> packet) {
      if (!this.isEnabled() || !(packet instanceof ClientboundLevelParticlesPacket p)) return false;
      //#if MC >= 26.3
      //$$ var type = p.particle().getType();
      //$$ Vec3 at = new Vec3(p.x(), p.y(), p.z());
      //#else
      var type = p.getParticle().getType();
      Vec3 at = new Vec3(p.getX(), p.getY(), p.getZ());
      //#endif
      long now = System.currentTimeMillis();
      if (type == ParticleTypes.DRIPPING_LAVA) {
         // spade trail: a short line of lava drips leaving the player
         synchronized (this.trail) {
            if (now - this.trailAt > 2000L) this.trail.clear();
            this.trailAt = now;
            this.trail.add(at);
            if (this.trail.size() >= 4) {
               Vec3 a = this.trail.get(0), b = this.trail.get(this.trail.size() - 1);
               Vec3 d = b.subtract(a);
               if (d.lengthSqr() > 0.25) {
                  this.lineFrom = a;
                  this.lineDir = d.normalize();
               }
            }
         }
      } else if (type == ParticleTypes.ENCHANTED_HIT || type == ParticleTypes.CRIT || type == ParticleTypes.ANGRY_VILLAGER) {
         BlockPos b = BlockPos.containing(at.x, at.y - 0.6, at.z);
         synchronized (this.burrows) {
            int n = this.hits.merge(b, 1, Integer::sum);
            if (this.hits.size() > 512) this.hits.clear();
            if (n >= 3) this.burrows.put(b, now);
         }
      }
      return false;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("line", "Spade direction line", true).slider("len", "Line length", 20, 300, 10, 150, v -> Math.round(v) + " blocks"));
   }
}
