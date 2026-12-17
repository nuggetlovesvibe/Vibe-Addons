package com.vibeaddons.features.dwarven;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Metal Detector (Mines of Divan): reads "TREASURE: 12.3m" from the action bar at several spots and works out where
 * the chest is (least-squares trilateration). Walk and jump around a little to get a fix.
 */
public final class MetalDetector extends Feature {
   public static final MetalDetector INSTANCE = new MetalDetector();
   private static final Pattern DIST = Pattern.compile("TREASURE: ([0-9.]+)m");
   private final List<double[]> samples = new ArrayList<>();
   private volatile BlockPos guess;

   private MetalDetector() {
      super("metaldetector", "Metal Detector Solver", "Finds the Mines of Divan treasure chest from the Metal Detector's distance", Category.MINING, true);
   }

   @Override
   public String icon() {
      return "⌖";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD700;
   }

   @Override
   public void init() {
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay && this.isEnabled()) this.onBar(Skyblock.strip(message.getString()));
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && Skyblock.strip(message.getString()).contains("You found") && Skyblock.strip(message.getString()).contains("Metal Detector")) this.clear();
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         BlockPos g = this.guess;
         if (g == null || !this.isEnabled()) return;
         try {
            AABB box = new AABB(g);
            if (Opts.b("metaldetector", "fill", true)) WorldBoxes.filled(ctx, box, (Opts.color("metaldetector", "color", 0xFFFFD700) & 0xFFFFFF) | 0x60000000, true);
            WorldBoxes.outline(ctx, box, Opts.color("metaldetector", "color", 0xFFFFD700), 2.0F, true);
            WorldBoxes.text(ctx, Vec3.atCenterOf(g).add(0, 1.2, 0), "§6Treasure", 1.0F, true);
         } catch (Throwable ignored) {
         }
      });
   }

   private void clear() {
      synchronized (this.samples) {
         this.samples.clear();
      }
      this.guess = null;
   }

   private void onBar(String bar) {
      Matcher m = DIST.matcher(bar);
      var p = Minecraft.getInstance().player;
      if (!m.find() || p == null) return;
      double d = Double.parseDouble(m.group(1));
      double[] s = {p.getX(), p.getY() + 1.62, p.getZ(), d};
      synchronized (this.samples) {
         if (!this.samples.isEmpty()) {
            double[] last = this.samples.get(this.samples.size() - 1);
            double moved = Math.abs(last[0] - s[0]) + Math.abs(last[1] - s[1]) + Math.abs(last[2] - s[2]);
            if (moved < 0.5) return;
            // a big jump in distance means a new chest
            if (Math.abs(last[3] - d) > moved + 3) this.samples.clear();
         }
         this.samples.add(s);
         if (this.samples.size() > 30) this.samples.remove(0);
         if (this.samples.size() >= 4) this.guess = this.solve();
      }
   }

   /** Least squares on 2(xi-x0)·p = |xi|²-|x0|² - di² + d0². */
   private BlockPos solve() {
      double[] o = this.samples.get(0);
      double[][] a = new double[3][3];
      double[] b = new double[3];
      for (int i = 1; i < this.samples.size(); i++) {
         double[] s = this.samples.get(i);
         double[] r = {2 * (s[0] - o[0]), 2 * (s[1] - o[1]), 2 * (s[2] - o[2])};
         double rhs = s[0] * s[0] + s[1] * s[1] + s[2] * s[2] - o[0] * o[0] - o[1] * o[1] - o[2] * o[2] - s[3] * s[3] + o[3] * o[3];
         for (int j = 0; j < 3; j++) {
            for (int k = 0; k < 3; k++) a[j][k] += r[j] * r[k];
            b[j] += r[j] * rhs;
         }
      }
      double det = det(a);
      if (Math.abs(det) < 1e-3) return this.guess;
      double[] x = new double[3];
      for (int c = 0; c < 3; c++) {
         double[][] m = {a[0].clone(), a[1].clone(), a[2].clone()};
         for (int r = 0; r < 3; r++) m[r][c] = b[r];
         x[c] = det(m) / det;
      }
      return BlockPos.containing(x[0], x[1], x[2]);
   }

   private static double det(double[][] m) {
      return m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("fill", "Filled box", true).color("color", "Color", 0xFFFFD700));
   }
}
