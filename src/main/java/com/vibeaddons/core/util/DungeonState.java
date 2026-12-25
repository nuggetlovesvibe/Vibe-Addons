package com.vibeaddons.core.util;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which dungeon run this world is, remembered for as long as the world lasts. Hypixel's sidebar doesn't always carry the
 * "The Catacombs (M7)" line (boss fights swap lines in and out), so once seen it stays true until something says otherwise:
 * a new world, or the sidebar / tab list naming another place. No game classes in here, so it can be tested.
 */
final class DungeonState {
   private static final Pattern FLOOR = Pattern.compile("\\((?:([FM])(\\d)|E)\\)");
   private static final Pattern TAB_AREA = Pattern.compile("^(?:area|dungeon):(.+)$");
   private static final Pattern ELAPSED = Pattern.compile("elapsed:(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?");
   private static final Pattern ENTERED = Pattern.compile("entered (MM )?The Catacombs, Floor ([IV]+)!");
   private static final Pattern BOSS = Pattern.compile("^\\[BOSS] ([A-Za-z ]+):");
   private static final Pattern RELIC = Pattern.compile("^\\w{1,16} picked the Corrupted \\w+ Relic!$");
   private static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V", "VI", "VII");
   /** Sightings before a missing location line is ignored (the last server's sidebar can linger for a moment). */
   private static final int SURE = 3;
   /** Reads in a row naming another place before the run is given up. */
   private static final int GONE = 3;
   private static final long ENTERED_MS = 60_000L;

   private boolean in;
   private int floor = -1;
   private boolean master;
   private int seen;
   private int elsewhere;
   private long runStart;
   private int enteredFloor = -1;
   private boolean enteredMaster;
   private long enteredAt;

   boolean in() {
      return this.in;
   }

   int floor() {
      return this.in ? this.floor : -1;
   }

   boolean master() {
      return this.in && this.master;
   }

   /** When the run began (ms), from the sidebar's "Time Elapsed", or 0 if unknown. */
   long runStart() {
      return this.in ? this.runStart : 0L;
   }

   /** A new world. The "entered The Catacombs" message comes just before it, so that is kept. */
   void newWorld() {
      this.in = false;
      this.floor = -1;
      this.master = false;
      this.seen = 0;
      this.elsewhere = 0;
      this.runStart = 0L;
   }

   /** Lines without colour codes. skyblock: the sidebar's title says SKYBLOCK (true when there is no sidebar). */
   void read(List<String> sidebar, List<String> tab, boolean skyblock, long now) {
      boolean here = false;
      boolean other = !skyblock;
      for (String raw : sidebar) {
         String l = letters(raw);
         String low = l.toLowerCase(Locale.ROOT);
         if (low.contains("thecatacombs")) {
            here = true;
            Matcher m = FLOOR.matcher(l);
            if (m.find()) {
               this.floor = m.group(2) == null ? 0 : m.group(2).charAt(0) - '0';
               this.master = "M".equals(m.group(1));
            }
         } else if (raw.indexOf('⏣') >= 0 || raw.indexOf('ф') >= 0) {
            other = true;
         }
         Matcher t = ELAPSED.matcher(low);
         if (this.runStart == 0L && t.find()) {
            long s = num(t.group(1)) * 3600L + num(t.group(2)) * 60L + num(t.group(3));
            if (s > 0) {
               this.runStart = now - s * 1000L;
            }
         }
      }
      if (!here) {
         for (String raw : tab) {
            Matcher m = TAB_AREA.matcher(letters(raw).toLowerCase(Locale.ROOT));
            if (m.find()) {
               if (m.group(1).contains("catacombs")) {
                  here = true;
               } else {
                  other = true;
               }
            }
         }
      }
      if (here) {
         this.in = true;
         this.seen++;
         this.elsewhere = 0;
         if (this.floor < 0 && this.enteredFloor > 0 && now - this.enteredAt < ENTERED_MS) {
            this.floor = this.enteredFloor;
            this.master = this.enteredMaster;
         }
      } else if (this.in && (this.seen < SURE || other && ++this.elsewhere >= GONE)) {
         this.newWorld();
      } else if (!other) {
         this.elsewhere = 0;
      }
   }

   /** A chat message without colour codes: boss lines name the floor even when the sidebar doesn't. */
   void chat(String msg, long now) {
      Matcher e = ENTERED.matcher(msg);
      if (e.find()) {
         this.enteredFloor = ROMAN.indexOf(e.group(2)) + 1;
         this.enteredMaster = e.group(1) != null;
         this.enteredAt = now;
         return;
      }
      String line = msg.trim();
      if (RELIC.matcher(line).find()) {
         this.sure(7, true);
         return;
      }
      Matcher b = BOSS.matcher(line);
      if (b.find()) {
         int f = switch (b.group(1)) {
            case "Bonzo" -> 1;
            case "Scarf" -> 2;
            case "The Professor" -> 3;
            case "Thorn" -> 4;
            case "Livid" -> 5;
            case "Sadan" -> 6;
            case "Maxor", "Storm", "Goldor", "Necron", "Wither King" -> 7;
            default -> -1;
         };
         if (f > 0) {
            this.sure(f, b.group(1).equals("Wither King"));
         }
      }
   }

   private void sure(int f, boolean masterMode) {
      this.in = true;
      this.seen = SURE;
      this.elsewhere = 0;
      if (this.floor < 0) {
         this.floor = f;
         this.master = this.enteredFloor == f && this.enteredMaster;
      }
      this.master |= masterMode;
   }

   private static int num(String s) {
      return s == null ? 0 : Integer.parseInt(s);
   }

   /** Letters, digits, brackets and colons only: Hypixel splits sidebar lines with emoji/odd glyphs mid-word. */
   private static String letters(String raw) {
      StringBuilder b = new StringBuilder(raw.length());
      for (int i = 0; i < raw.length(); i++) {
         char c = raw.charAt(i);
         if (c < 128 && (Character.isLetterOrDigit(c) || c == '(' || c == ')' || c == ':')) {
            b.append(c);
         }
      }
      return b.toString();
   }
}
