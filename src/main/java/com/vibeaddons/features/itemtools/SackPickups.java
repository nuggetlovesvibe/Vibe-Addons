package com.vibeaddons.features.itemtools;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Spots items that went to a sack the moment they are picked up. Hypixel only says so in a chat message every few
 * seconds, but an item that was picked up off the ground and never reached the inventory must have gone to a sack.
 * What was shown early is taken off that message when it comes, so nothing counts twice.
 */
final class SackPickups {
   /** Ticks the inventory gets to show the item before it counts as sacked. */
   static final int WAIT = 4;
   /** Hypixel's message covers at most the last 30 seconds. */
   static final long CREDIT_MS = 35_000L;

   record Pickup(String key, String name, int amount) {
   }

   private static final class Pending {
      final String key;
      final String name;
      final long tick;
      int left;

      Pending(String key, String name, int left, long tick) {
         this.key = key;
         this.name = name;
         this.left = left;
         this.tick = tick;
      }
   }

   private record Credit(long[] left, long at) {
   }

   private final List<Pending> taken = new ArrayList<>();
   private final List<Pending> gained = new ArrayList<>();
   private final Map<String, List<Credit>> credits = new HashMap<>();

   /** An item on the ground flew to the player. */
   void taken(String key, String name, int amount, long tick) {
      int left = use(this.gained, key, amount);
      if (left > 0) {
         this.taken.add(new Pending(key, name, left, tick));
      }
   }

   /** The inventory got more of an item. */
   void gained(String key, long amount, long tick) {
      int left = use(this.taken, key, (int)Math.min(Integer.MAX_VALUE, amount));
      if (left > 0) {
         this.gained.add(new Pending(key, null, left, tick));
      }
   }

   /** Items that never reached the inventory. Call once a tick, after {@link #gained}. */
   List<Pickup> sacked(long tick, long now) {
      this.gained.removeIf(p -> tick - p.tick >= WAIT);
      if (this.taken.isEmpty()) {
         return List.of();
      }
      List<Pickup> out = new ArrayList<>();
      for (Iterator<Pending> it = this.taken.iterator(); it.hasNext();) {
         Pending p = it.next();
         if (tick - p.tick >= WAIT) {
            it.remove();
            out.add(new Pickup(p.key, p.name, p.left));
            this.credits.computeIfAbsent(p.key, k -> new ArrayList<>()).add(new Credit(new long[]{p.left}, now));
         }
      }
      return out;
   }

   /** How much of an amount from Hypixel's message hasn't been shown yet. */
   long unseen(String key, long amount, long now) {
      List<Credit> list = this.credits.get(key);
      if (list == null) {
         return amount;
      }
      for (Iterator<Credit> it = list.iterator(); it.hasNext() && amount > 0;) {
         Credit c = it.next();
         if (now - c.at > CREDIT_MS) {
            it.remove();
            continue;
         }
         long used = Math.min(amount, c.left[0]);
         amount -= used;
         c.left[0] -= used;
         if (c.left[0] == 0) {
            it.remove();
         }
      }
      if (list.isEmpty()) {
         this.credits.remove(key);
      }
      return amount;
   }

   /** Forgets what is on its way, e.g. on a new island. Amounts already shown still count against the next message. */
   void clear() {
      this.taken.clear();
      this.gained.clear();
   }

   /** Takes up to this amount from the waiting entries of an item and returns what is left of it. */
   private static int use(List<Pending> from, String key, int amount) {
      for (Iterator<Pending> it = from.iterator(); it.hasNext() && amount > 0;) {
         Pending p = it.next();
         if (p.key.equals(key)) {
            int used = Math.min(amount, p.left);
            amount -= used;
            p.left -= used;
            if (p.left == 0) {
               it.remove();
            }
         }
      }
      return amount;
   }
}
