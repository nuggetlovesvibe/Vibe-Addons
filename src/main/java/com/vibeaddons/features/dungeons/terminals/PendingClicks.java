package com.vibeaddons.features.dungeons.terminals;

import com.vibeaddons.features.dungeons.terminals.Term.Click;
import java.util.ArrayList;
import java.util.List;

/**
 * Terminal clicks the server hasn't answered yet. A click only counts as lost once the server has been running
 * normally for the whole timeout without answering it: time during which the server (or the connection) is frozen
 * doesn't count, so a lag spike doesn't bring already clicked slots back.
 */
public final class PendingClicks {
   /** No server tick for this long: it is frozen. */
   static final long STALL_MS = 250;
   /** No server tick for this long: the server doesn't send them at all, so only the clock is left. */
   static final long NO_TICKS_MS = 5000;
   /** However laggy it is, give up on a click after this long. */
   static final long GIVE_UP_MS = 5000;
   static final long MAX_TIMEOUT_MS = 1500;

   private static final class Entry {
      final Click click;
      final long sentAt;
      long waited;

      Entry(Click click, long sentAt) {
         this.click = click;
         this.sentAt = sentAt;
      }
   }

   private final List<Entry> entries = new ArrayList<>();
   private long lastTick;
   private long lastServerTicks = -1;
   private long lastServerTickAt = Long.MIN_VALUE / 2;
   private double answerMs;

   public void add(Click c, long now) {
      this.entries.add(new Entry(c, now));
   }

   public void clear() {
      this.entries.clear();
   }

   public boolean isEmpty() {
      return this.entries.isEmpty();
   }

   public List<Click> clicks() {
      List<Click> out = new ArrayList<>(this.entries.size());
      for (Entry e : this.entries) {
         out.add(e.click);
      }
      return out;
   }

   public List<Click> on(int slot) {
      List<Click> out = new ArrayList<>();
      for (Entry e : this.entries) {
         if (e.click.slot() == slot) {
            out.add(e.click);
         }
      }
      return out;
   }

   /** The server answered the oldest {@code count} clicks on this slot. */
   public void confirm(int slot, int count, long now) {
      for (int i = 0; i < this.entries.size() && count > 0; ) {
         Entry e = this.entries.get(i);
         if (e.click.slot() == slot) {
            this.entries.remove(i);
            count--;
            double ms = now - e.sentAt;
            this.answerMs = this.answerMs == 0 ? ms : this.answerMs * 0.7 + ms * 0.3;
         } else {
            i++;
         }
      }
   }

   /** Every client tick, with the number of server ticks seen so far. */
   public void tick(long now, long serverTicks) {
      long passed = Math.max(0, Math.min(100, now - this.lastTick));
      this.lastTick = now;
      if (this.lastServerTicks >= 0 && serverTicks != this.lastServerTicks) {
         this.lastServerTickAt = now;
      }
      this.lastServerTicks = serverTicks;
      long quiet = now - this.lastServerTickAt;
      boolean frozen = quiet > STALL_MS && quiet < NO_TICKS_MS;
      for (Entry e : this.entries) {
         e.waited = frozen ? 0 : e.waited + passed;
      }
   }

   /** Removes the lost clicks. When clicks only work in order, losing one loses all of them. */
   public boolean expire(long now, long timeout, boolean inOrder) {
      // A high ping needs a longer wait than the setting.
      long limit = Math.max(timeout, Math.min(MAX_TIMEOUT_MS, Math.round(this.answerMs * 2)));
      boolean lost = this.entries.removeIf(e -> e.waited >= limit || now - e.sentAt >= GIVE_UP_MS);
      if (lost && inOrder) {
         this.entries.clear();
      }
      return lost;
   }

   /**
    * Rubix: how many of the clicks (buttons, oldest first) turn colour {@code from} into {@code to}, out of
    * {@code colors}. A colour none of them leads to means the prediction was wrong: drop them all.
    */
   public static int rubixAnswered(int from, int to, List<Click> clicks, int colors) {
      if (from == to || from < 0 || to < 0) {
         return 0;
      }
      int at = from;
      for (int i = 0; i < clicks.size(); i++) {
         at = Math.floorMod(at + (clicks.get(i).btn() == 0 ? 1 : -1), colors);
         if (at == to) {
            return i + 1;
         }
      }
      return clicks.size();
   }
}
