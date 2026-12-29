package com.vibeaddons.features.slayerbosses;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Sven Packmaster V (Packmaster Soul): works out which of the four Alpha Chiefs the boss is hiding in.
 * The boss wolf turns invisible and rides along inside its host, so the host is the chief it sits in.
 * The contact and hold rule is based on Packwatch (MIT, see THIRD_PARTY_NOTICES.txt).
 */
final class SvenPack {
   private static final Pattern CHIEF = Pattern.compile("(?i)\\b(Warrior|Ranger|Howling|Explosive) Wolf\\b");
   private static final Pattern HP = Pattern.compile("(?i)([\\d,.]+)([kmb]?)\\s*/\\s*([\\d,.]+)([kmb]?)");
   private static final double RANGE = 48.0;
   private static final double CONTACT = 0.75;
   private static final double CONTACT_GAP = 0.30;
   private static final double START = 3.5;
   private static final double KEEP = 6.0;
   private static final int HIDE_TICKS = 3;
   private static final int SHOW_TICKS = 5;

   private Object level;
   private Wolf boss;
   private double hp = 1.0;
   private final Map<Integer, String> chiefs = new HashMap<>();
   private boolean hidden;
   private int changing;
   private int target = -1;

   void reset() {
      this.level = null;
      this.boss = null;
      this.hp = 1.0;
      this.chiefs.clear();
      this.hidden = false;
      this.changing = 0;
      this.target = -1;
   }

   /** The chief to kill right now, or null. */
   Entity target(Minecraft mc) {
      Entity e = this.target < 0 || mc.level == null ? null : mc.level.getEntity(this.target);
      return e != null && e.isAlive() ? e : null;
   }

   /** "Warrior", "Ranger", "Howling" or "Explosive". */
   String targetName() {
      return this.chiefs.getOrDefault(this.target, "Chief");
   }

   void tick(Minecraft mc) {
      if (this.level != mc.level || this.boss != null && (!this.boss.isAlive() || this.boss.isRemoved())) {
         this.reset();
         this.level = mc.level;
      }
      if (mc.player.tickCount % 4 == 0) this.scan(mc);
      if (this.boss == null) return;

      // The boss can flicker for a tick or two on its way in and out.
      if (this.boss.isInvisible() == this.hidden) this.changing = 0;
      else if (++this.changing >= (this.hidden ? SHOW_TICKS : HIDE_TICKS)) {
         this.hidden = !this.hidden;
         this.changing = 0;
         this.target = -1;
      }
      // Under a third of its health it stops hiding in chiefs.
      if (!this.hidden || this.hp <= 1.0 / 3.0) {
         this.target = -1;
         return;
      }
      int near = -1;
      double nearD = Double.MAX_VALUE;
      double secondD = Double.MAX_VALUE;
      double heldD = Double.MAX_VALUE;
      for (Iterator<Integer> it = this.chiefs.keySet().iterator(); it.hasNext();) {
         int id = it.next();
         Entity c = mc.level.getEntity(id);
         if (c == null || !c.isAlive()) {
            it.remove();
            continue;
         }
         double d = c.distanceTo(this.boss);
         if (id == this.target) heldD = d;
         if (d < nearD) {
            secondD = nearD;
            nearD = d;
            near = id;
         } else if (d < secondD) secondD = d;
      }
      this.target = choose(this.target, heldD, near, nearD, secondD);
   }

   /** Clear contact wins, then the chief picked before while it stays close, then the nearest one. -1 = none. */
   static int choose(int held, double heldD, int near, double nearD, double secondD) {
      if (near >= 0 && nearD <= CONTACT && secondD - nearD >= CONTACT_GAP) return near;
      if (held >= 0 && heldD <= KEEP) return held;
      return near >= 0 && nearD <= START ? near : -1;
   }

   static String chiefName(String tag) {
      Matcher m = CHIEF.matcher(tag);
      return m.find() ? m.group(1) : null;
   }

   /** Health left from "12.5M/60M", 0 to 1, or -1 when the tag has none. */
   static double hpFraction(String tag) {
      Matcher m = HP.matcher(tag);
      if (!m.find()) return -1.0;
      try {
         double max = amount(m.group(3), m.group(4));
         return max <= 0 ? -1.0 : amount(m.group(1), m.group(2)) / max;
      } catch (NumberFormatException e) {
         return -1.0;
      }
   }

   private static double amount(String n, String unit) {
      double v = Double.parseDouble(n.replace(",", ""));
      return switch (unit.toLowerCase(Locale.ROOT)) {
         case "k" -> v * 1e3;
         case "m" -> v * 1e6;
         case "b" -> v * 1e9;
         default -> v;
      };
   }

   private void scan(Minecraft mc) {
      List<Wolf> wolves = new ArrayList<>();
      List<Entity> bossTags = new ArrayList<>();
      List<Entity> chiefTags = new ArrayList<>();
      List<Entity> mine = new ArrayList<>();
      List<Entity> others = new ArrayList<>();
      String me = mc.player.getGameProfile().name();
      for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(RANGE),
            x -> x instanceof Wolf || x instanceof ArmorStand || x instanceof Display.TextDisplay)) {
         if (e instanceof Wolf w) {
            if (w.isAlive()) wolves.add(w);
            continue;
         }
         String t = SlayerBosses.tag(e);
         if (t == null || t.isEmpty()) continue;
         String owner = SlayerBosses.owner(t);
         if (owner != null) (SlayerBosses.isName(owner, me) ? mine : others).add(e);
         else if (t.contains("Packmaster Soul")) bossTags.add(e);
         else if (chiefName(t) != null) chiefTags.add(e);
      }
      if (this.boss == null && !mine.isEmpty()) {
         // Your owner tag can sit on the chiefs instead of the boss, so take the boss closest to any tag of yours.
         double best = Double.MAX_VALUE;
         for (Entity t : bossTags) {
            if (ownerNear(t, others) && !ownerNear(t, mine)) continue;
            Wolf w = wolfUnder(t, wolves, null);
            if (w == null || w.isInvisible()) continue;
            for (Entity o : mine) {
               double d = o.distanceToSqr(t);
               if (d < best) {
                  best = d;
                  this.boss = w;
               }
            }
         }
      }
      if (this.boss == null) return;
      this.chiefs.remove(this.boss.getId());
      for (Entity t : bossTags) {
         if (wolfUnder(t, wolves, null) != this.boss) continue;
         double f = hpFraction(SlayerBosses.tag(t));
         if (f >= 0) this.hp = f;
      }
      for (Entity t : chiefTags) {
         if (ownerNear(t, others) && !ownerNear(t, mine)) continue;
         Wolf w = wolfUnder(t, wolves, this.boss);
         if (w != null && !w.isInvisible() && w.distanceTo(this.boss) <= 40.0) this.chiefs.put(w.getId(), chiefName(SlayerBosses.tag(t)));
      }
   }

   private static boolean ownerNear(Entity tag, List<Entity> owners) {
      for (Entity o : owners) {
         if (Math.abs(o.getX() - tag.getX()) <= 0.5 && Math.abs(o.getZ() - tag.getZ()) <= 0.5 && Math.abs(o.getY() - tag.getY()) <= 1.5) return true;
      }
      return false;
   }

   private static Wolf wolfUnder(Entity tag, List<Wolf> wolves, Wolf skip) {
      Wolf best = null;
      double bestD = 1.5 * 1.5;
      for (Wolf w : wolves) {
         double dy = tag.getY() - w.getY();
         if (w == skip || dy < -0.5 || dy > 4.0) continue;
         double dx = tag.getX() - w.getX();
         double dz = tag.getZ() - w.getZ();
         double d = dx * dx + dz * dz;
         if (d < bestD) {
            bestD = d;
            best = w;
         }
      }
      return best;
   }
}
