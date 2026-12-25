package com.vibeaddons.features.itemtools;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads and writes times like "1d 2h 3m 4s". Plain Java, so it can be tested without the game. */
final class Durations {
   private static final Pattern PART = Pattern.compile("(\\d+)\\s*(d|h|m|s)(?:ay|our|inute|econd|in|ec)?s?\\b");

   private Durations() {
   }

   /** Milliseconds in the text ("1d 2h", "3 hours", "20m 5s"), or -1 when there is no time in it. */
   static long parse(String text) {
      Matcher m = PART.matcher(text.toLowerCase(java.util.Locale.ROOT));
      long ms = 0;
      boolean any = false;
      while (m.find()) {
         any = true;
         long n = Long.parseLong(m.group(1));
         ms += n * switch (m.group(2)) {
            case "d" -> 86_400_000L;
            case "h" -> 3_600_000L;
            case "m" -> 60_000L;
            default -> 1000L;
         };
      }
      return any ? ms : -1;
   }

   /** The two largest units: "1d 4h", "3h 20m", "5m 10s", "8s". */
   static String shortText(long ms) {
      long s = Math.max(0, ms / 1000);
      if (s >= 86400) {
         return s / 86400 + "d " + s % 86400 / 3600 + "h";
      }
      if (s >= 3600) {
         return s / 3600 + "h " + s % 3600 / 60 + "m";
      }
      return s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
   }
}
