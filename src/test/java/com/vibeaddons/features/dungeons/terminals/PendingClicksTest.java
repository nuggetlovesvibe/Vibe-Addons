package com.vibeaddons.features.dungeons.terminals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vibeaddons.features.dungeons.terminals.Term.Click;
import java.util.List;
import org.junit.jupiter.api.Test;

class PendingClicksTest {
   private final PendingClicks p = new PendingClicks();
   private long now = 100_000;
   private long server;

   /** Runs the clock; returns whether a click was given up on. */
   private boolean run(long ms, boolean serverAlive) {
      boolean lost = false;
      for (long t = 0; t < ms; t += 50) {
         this.now += 50;
         if (serverAlive) {
            this.server++;
         }
         this.p.tick(this.now, this.server);
         lost |= this.p.expire(this.now, 500, false);
      }
      return lost;
   }

   @Test
   void lostClickComesBackAfterTheTimeout() {
      this.run(1000, true);
      this.p.add(new Click(10), this.now);
      assertFalse(this.run(450, true));
      assertTrue(this.run(100, true));
      assertTrue(this.p.isEmpty());
   }

   @Test
   void lagSpikeKeepsTheClick() {
      this.run(1000, true);
      this.p.add(new Click(10), this.now);
      assertFalse(this.run(2000, false));
      assertFalse(this.run(300, true));
      this.p.confirm(10, 1, this.now);
      assertTrue(this.p.isEmpty());
   }

   @Test
   void givesUpEventually() {
      this.run(1000, true);
      this.p.add(new Click(10), this.now);
      assertTrue(this.run(6000, false));
   }

   @Test
   void serverWithoutTicksUsesTheClock() {
      this.run(1000, false);
      this.p.add(new Click(10), this.now);
      assertTrue(this.run(600, false));
   }

   @Test
   void highPingWaitsLonger() {
      this.run(1000, true);
      this.p.add(new Click(10), this.now);
      this.run(400, true);
      this.p.confirm(10, 1, this.now);
      this.p.add(new Click(11), this.now);
      assertFalse(this.run(700, true));
      assertTrue(this.run(200, true));
   }

   @Test
   void orderedClicksAreLostTogether() {
      this.p.add(new Click(10), 0);
      this.p.add(new Click(11), 4000);
      assertTrue(this.p.expire(5000, 500, true));
      assertTrue(this.p.isEmpty());
   }

   @Test
   void rubixCountsAnsweredClicks() {
      List<Click> left = List.of(new Click(12, 0), new Click(12, 0));
      assertEquals(1, PendingClicks.rubixAnswered(4, 0, left, 5));
      assertEquals(2, PendingClicks.rubixAnswered(4, 1, left, 5));
      assertEquals(0, PendingClicks.rubixAnswered(4, 4, left, 5));
      assertEquals(2, PendingClicks.rubixAnswered(4, 3, left, 5));
      assertEquals(1, PendingClicks.rubixAnswered(0, 4, List.of(new Click(12, 1)), 5));
   }
}
