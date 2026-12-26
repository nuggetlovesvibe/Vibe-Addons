package com.vibeaddons.features.dungeons;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * Teleport Maze logic: a 3x3 grid of cells with teleport pads in them. After every teleport you look towards the pad that
 * leads on, so the pads closest to where you were made to look are the likely ones, and used pads are wrong.
 * Method from NoammAddons (https://github.com/Noamm9/NoammAddons, CC0).
 */
final class TeleportMaze {
   /** A room with at least this many pads is the maze, whatever the room data calls it. */
   static final int MIN_PADS = 12;
   private static final int CELL = 8;
   private static final int MIDDLE = 4;
   private static final double NEAR = 3.0;

   static final class Pad {
      final BlockPos pos;
      int cell;
      double angle;
      boolean bad;

      Pad(BlockPos pos) {
         this.pos = pos;
      }

      double distance(double x, double z) {
         return Math.abs(x - (this.pos.getX() + 0.5)) + Math.abs(z - (this.pos.getZ() + 0.5));
      }
   }

   private List<Pad> pads = List.of();
   private int minX;
   private int minZ;
   /** The pad last stepped on: with ping you have already run past it when the teleport arrives. */
   private Pad stepped;

   List<Pad> pads() {
      return this.pads;
   }

   void clear() {
      this.pads = List.of();
      this.stepped = null;
   }

   /** Takes the pads found in the world. Pads already known keep what was learned about them, so this can run repeatedly. */
   void update(List<BlockPos> found) {
      boolean same = found.size() == this.pads.size();
      List<Pad> next = new ArrayList<>();
      int x0 = Integer.MAX_VALUE;
      int z0 = Integer.MAX_VALUE;
      for (BlockPos p : found) {
         Pad known = null;
         for (Pad o : this.pads) {
            if (o.pos.equals(p)) {
               known = o;
               break;
            }
         }
         same &= known != null;
         next.add(known != null ? known : new Pad(p));
         x0 = Math.min(x0, p.getX());
         z0 = Math.min(z0, p.getZ());
      }
      if (same) {
         return;
      }
      this.minX = x0;
      this.minZ = z0;
      for (Pad p : next) {
         p.cell = Math.clamp((p.pos.getX() - x0) / CELL, 0, 2) * 3 + Math.clamp((p.pos.getZ() - z0) / CELL, 0, 2);
      }
      this.pads = next;
      if (!next.contains(this.stepped)) {
         this.stepped = null;
      }
   }

   int cell(double x, double z) {
      // World coordinates are negative in the dungeon, so this has to round down, not towards zero.
      int dx = (int)Math.floor(x) - this.minX;
      int dz = (int)Math.floor(z) - this.minZ;
      if (this.pads.isEmpty() || dx < -1 || dx > 3 * CELL || dz < -1 || dz > 3 * CELL) {
         return -1;
      }
      return Math.clamp(Math.floorDiv(dx, CELL), 0, 2) * 3 + Math.clamp(Math.floorDiv(dz, CELL), 0, 2);
   }

   private Pad near(double x, double z) {
      int cell = this.cell(x, z);
      Pad best = null;
      for (Pad p : this.pads) {
         if (p.cell == cell && p.distance(x, z) <= NEAR && (best == null || p.distance(x, z) < best.distance(x, z))) {
            best = p;
         }
      }
      return best;
   }

   /** Every tick, with where you are. */
   void walk(double x, double z) {
      for (Pad p : this.pads) {
         if (p.distance(x, z) <= 1.3) {
            this.stepped = p;
            return;
         }
      }
   }

   private boolean startOrEnd(Pad pad) {
      if (pad.cell == MIDDLE) {
         return true;
      }
      int n = 0;
      for (Pad p : this.pads) {
         if (p.cell == pad.cell) {
            n++;
         }
      }
      return n == 1;
   }

   /** The server moved you from (fromX, fromZ) to (x, z), looking along yaw. */
   void teleport(double fromX, double fromZ, double x, double z, float yaw) {
      Pad to = this.near(x, z);
      if (to == null) {
         return;
      }
      Pad from = this.stepped != null ? this.stepped : this.near(fromX, fromZ);
      // Being set back inside the same cell isn't a maze teleport.
      if (from == null || from.cell == to.cell) {
         return;
      }
      this.stepped = null;
      if (this.startOrEnd(to)) {
         return;
      }
      from.bad = true;
      to.bad = true;
      double rad = Math.toRadians(yaw);
      double lx = -Math.sin(rad);
      double lz = Math.cos(rad);
      for (Pad p : this.pads) {
         if (p.bad || this.startOrEnd(p)) {
            continue;
         }
         double dx = p.pos.getX() + 0.5 - x;
         double dz = p.pos.getZ() + 0.5 - z;
         double dist = Math.sqrt(dx * dx + dz * dz);
         if (dist > 1.0E-4) {
            p.angle += Math.toDegrees(Math.acos(Math.clamp((lx * dx + lz * dz) / dist, -1.0, 1.0)));
         }
      }
   }

   /** The pad to take from the cell at x/z, or null outside the maze and in the middle. */
   Pad next(double x, double z) {
      int cell = this.cell(x, z);
      if (cell < 0 || cell == MIDDLE) {
         return null;
      }
      Pad best = null;
      for (Pad p : this.pads) {
         if (p.cell == cell && !p.bad && (best == null || p.angle < best.angle
            || p.angle == best.angle && p.distance(x, z) < best.distance(x, z))) {
            best = p;
         }
      }
      return best;
   }
}
