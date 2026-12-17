package com.vibeaddons.features.musicdisplay;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.VibeAddons;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lyrics, free and keyless. Word-synced lyrics (each word's own start and end) from LRCMux (lrcmux.dev, which pulls
 * from Deezer and KuGou) when it has them; otherwise LRCLIB (lrclib.net): line-synced lyrics, with each word's timing
 * estimated, or plain text.
 */
public final class Lyrics {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_TOPIC = java.util.regex.Pattern.compile("(?i)\\s*-\\s*topic$");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_VEVO = java.util.regex.Pattern.compile("(?i)VEVO$");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_NON_LETTERS = java.util.regex.Pattern.compile("[^\\p{L}]");
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_NON_SYLLABLE = java.util.regex.Pattern.compile("[^a-z\u00e0-\u00ff']");
   private static final Pattern WORD = Pattern.compile("\\S+");
   private static final Pattern PAUSE_AFTER = Pattern.compile(".*[,;:.!?\u2014-]$");

   public enum State { NONE, LOADING, SYNCED, PLAIN, INSTRUMENTAL, NOT_FOUND, FAILED }

   /**
    * One lyric line. For timed lyrics, {@code wordAt[k]} is the char index where word k starts and {@code wordTime[k]}
    * when it's sung; {@code end} is when the last word finishes. {@code wordEnd[k]}, when known, is when word k stops
    * (the highlight then waits until the next word instead of creeping through the gap). Real times come from
    * word-synced sources (LRCMux) or enhanced LRC word tags ({@code <mm:ss.xx>}); otherwise they're estimated.
    */
   public record Line(long time, String text, boolean instrumental, int[] wordAt, long[] wordTime, long end, long[] wordEnd) {
      public Line(long time, String text) {
         this(time, text, false, null, null, -1L, null);
      }

      public Line(long time, String text, boolean instrumental, int[] wordAt, long[] wordTime, long end) {
         this(time, text, instrumental, wordAt, wordTime, end, null);
      }

      /** How many characters have been sung at {@code pos} ms (fractional). */
      public float sung(long pos) {
         int n = this.text.length();
         if (this.wordAt == null || this.wordAt.length == 0) {
            return pos >= this.time ? n : 0.0F;
         }
         for (int k = 0; k < this.wordAt.length; k++) {
            long t0 = this.wordTime[k];
            if (pos < t0) {
               return this.wordAt[k];
            }
            boolean last = k + 1 >= this.wordAt.length;
            long t1 = this.wordEnd != null ? this.wordEnd[k] : last ? this.end : this.wordTime[k + 1];
            int c0 = this.wordAt[k];
            int c1 = last ? n : this.wordAt[k + 1];
            // Sweep the letters only; the space after a word fills the moment the word is done.
            int vis = c1;
            while (vis > c0 + 1 && Character.isWhitespace(this.text.charAt(vis - 1))) {
               vis--;
            }
            if (pos < t1) {
               return c0 + (vis - c0) * (pos - t0) / (float)Math.max(1L, t1 - t0);
            }
            if (!last && pos < this.wordTime[k + 1]) {
               return c1; // between words: hold
            }
         }
         return n;
      }
   }

   public static final String DOTS = "\u266A \u266A \u266A";
   /** Enhanced-LRC word timestamp, e.g. {@code <00:12.34>}. */
   private static final Pattern WORD_STAMP = Pattern.compile("<(\\d+):(\\d+(?:[.:]\\d+)?)>");
   private static final Pattern VOWELS = Pattern.compile("(?i)[aeiouy\u00e0-\u00ff]+");
   /** Rough singing pace: ms per syllable. */
   private static final long MS_PER_SYLLABLE = 240L;
   /** Gaps longer than this after a line is sung get a "♪ ♪ ♪" instrumental line. */
   private static final long BREAK_MIN = 5000L;

   /**
    * A line that's only a section label ("Chorus", "[Verse 2]", "Solo", "Instrumental x2"), not something sung. Some
    * sources write "Chorus" instead of repeating the chorus's words.
    */
   private static final Pattern SECTION = Pattern.compile(
      "(?i)^[\\[(*#-]*\\s*(pre[- ]?chorus|post[- ]?chorus|chorus|refrain|verse|bridge|hook|intro|outro|interlude|solo"
      + "|guitar solo|instrumental|instrumental break|break|music|breakdown|drop|coda)\\s*(\\d+|[ivx]+)?\\s*(x\\s*\\d+)?"
      + "\\s*[:\\])*-]*$");
   /** Labels that stand in for sung words; when a source has these, its lyrics are incomplete. */
   private static final Pattern SUNG_SECTION = Pattern.compile("(?i).*(chorus|refrain|verse|bridge|hook).*");

   static boolean isSection(String text) {
      return SECTION.matcher(text.trim()).matches();
   }

   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;
   private static final Pattern STAMP = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)]");
   /** Bits video titles add that aren't part of the song name. */
   private static final Pattern JUNK = Pattern.compile(
      "(?i)\\s*[(\\[][^)\\]]*(official|video|audio|lyric|visuali[sz]er|\\bhd\\b|\\b4k\\b|remaster)[^)\\]]*[)\\]]");

   private static volatile State state = State.NONE;
   private static volatile List<Line> lines = List.of();
   private static volatile String forKey = "";
   private static long retryAt;

   private Lyrics() {
   }

   public static State state() {
      return state;
   }

   public static List<Line> lines() {
      return lines;
   }

   /** Auto Sync: how much faster the lyrics' copy runs than the song playing (lyric time = song time * rate). */
   private static volatile double rate = 1.0;

   public static double rate() {
      return rate;
   }

   /** Auto sync's offset in ms: half the length difference between the lyrics' copy and the song playing. */
   public static long autoOffset() {
      return offsetMs;
   }

   private static volatile long offsetMs = 0L;

   /** Called every tick with the current track; starts a lookup when the song changes. */
   static void tick(NowPlaying.Track t, boolean wanted) {
      if (!wanted || t == null) {
         return;
      }
      String key = t.key();
      boolean retry = state == State.FAILED && System.currentTimeMillis() >= retryAt;
      if (key.equals(forKey) && !retry) {
         return;
      }
      // Durations arrive a moment after the title for some apps; wait for one so the match is exact.
      if (!key.equals(forKey) && t.duration() <= 0L && System.currentTimeMillis() - t.baseAt() < 2000L) {
         return;
      }
      forKey = key;
      state = State.LOADING;
      lines = List.of();
      rate = 1.0;
      offsetMs = 0L;
      Thread th = new Thread(() -> fetch(t, key), "Vibe Lyrics");
      th.setDaemon(true);
      th.start();
   }

   private static String enc(String s) {
      return URLEncoder.encode(s, StandardCharsets.UTF_8);
   }

   private static String cleanTitle(String title) {
      return JUNK.matcher(title).replaceAll("").trim();
   }

   private static String cleanArtist(String artist) {
      return RX_VEVO.matcher(RX_TOPIC.matcher(artist).replaceAll("")).replaceAll("").trim();
   }

   private static void fetch(NowPlaying.Track t, String key) {
      try {
         String title = cleanTitle(t.title());
         String artist = cleanArtist(t.artist());
         int dash0 = title.indexOf(" - ");
         // Word-synced first: real timing for every word beats any estimate.
         List<Line> words = mux(title, artist, t.album(), t.duration());
         if (words == null && dash0 > 0) {
            words = mux(title.substring(dash0 + 3).trim(), title.substring(0, dash0).trim(), "", t.duration());
         }
         if (!key.equals(forKey)) {
            return;
         }
         JsonObject hit;
         List<JsonObject> others = new ArrayList<>();
         try {
            hit = lookup(title, artist, t.album(), t.duration(), others);
            // Video-style "Artist - Song" titles, where the "artist" is just the channel.
            if (hit == null && dash0 > 0) {
               hit = lookup(title.substring(dash0 + 3).trim(), title.substring(0, dash0).trim(), "", t.duration(), others);
            }
         } catch (Exception e) {
            if (words == null) {
               throw e;
            }
            hit = null;
         }
         if (!key.equals(forKey)) {
            return;
         }
         // Every timed copy of this song (word-synced + all LRCLIB uploads of the same length) votes: the timing
         // that most copies agree with wins. One badly timed copy (timed for another cut, or just wrong) can't win
         // against the rest, whichever source it comes from.
         List<List<Line>> cands = new ArrayList<>();
         if (words != null) {
            cands.add(words);
         }
         java.util.Set<String> seen = new java.util.HashSet<>();
         List<JsonObject> pool = new ArrayList<>();
         if (hit != null) {
            pool.add(hit);
         }
         pool.addAll(others);
         for (JsonObject o : pool) {
            String lrc = str(o, "syncedLyrics");
            if (lrc.isEmpty() || !seen.add(o.has("id") ? o.get("id").toString() : lrc)) {
               continue;
            }
            List<Line> ls = parseLrc(lrc);
            if (!ls.isEmpty()) {
               cands.add(ls);
            }
         }
         List<Line> pick = vote(cands);
         if (pick != null && words != null && pick != words) {
            // The word-synced copy lost on line timing, but its word-by-word rhythm is still real: fit it onto the
            // winning line times so karaoke follows the words instead of an estimate.
            pick = graft(pick, words);
         }
         if (pick != null) {
            lines = pick;
            state = State.SYNCED;
            return;
         }
         if (MusicDisplayConfig.get().autoSync && t.duration() > 0L) {
            // Auto Sync: no copy of this exact length (sped up, slowed, nightcore, another cut). Take the closest timed
            // copy of the song and stretch its timing to fit the length of the one playing.
            JsonObject fit = autoFit(title, artist, t.duration());
            if (fit == null && dash0 > 0) {
               fit = autoFit(title.substring(dash0 + 3).trim(), title.substring(0, dash0).trim(), t.duration());
            }
            if (!key.equals(forKey)) {
               return;
            }
            if (fit != null) {
               List<Line> parsed = parseLrc(str(fit, "syncedLyrics"));
               if (!parsed.isEmpty()) {
                  rate = fit.get("duration").getAsDouble() * 1000.0 / t.duration();
                  offsetMs = Math.round((fit.get("duration").getAsDouble() * 1000.0 - t.duration()) / 2.0);
                  lines = parsed;
                  state = State.SYNCED;
                  return;
               }
            }
         }
         if (hit == null) {
            state = State.NOT_FOUND;
            return;
         }
         if (hit.has("instrumental") && !hit.get("instrumental").isJsonNull() && hit.get("instrumental").getAsBoolean()) {
            state = State.INSTRUMENTAL;
            return;
         }
         String synced = str(hit, "syncedLyrics");
         String plain = str(hit, "plainLyrics");
         if (!synced.isEmpty()) {
            List<Line> parsed = parseLrc(synced);
            lines = parsed;
            state = parsed.isEmpty() ? State.NOT_FOUND : State.SYNCED;
         } else if (!plain.isEmpty()) {
            List<Line> out = new ArrayList<>();
            for (String l : plain.split("\\r?\\n")) {
               if (isSection(l)) {
                  continue;
               }
               out.add(new Line(-1L, l.trim()));
            }
            lines = out;
            state = State.PLAIN;
         } else {
            state = State.NOT_FOUND;
         }
      } catch (Exception e) {
         if (key.equals(forKey)) {
            state = State.FAILED;
            retryAt = System.currentTimeMillis() + 30000L;
         }
      }
   }

   /**
    * Word-synced lyrics from LRCMux, or null when it has none (only line timing, nothing found, wrong song, busy or
    * down). Never throws, so LRCLIB still gets a try.
    */
   private static List<Line> mux(String title, String artist, String album, long duration) {
      if (title.isEmpty() || artist.isEmpty()) {
         return null;
      }
      try {
         StringBuilder q = new StringBuilder("https://api.lrcmux.dev/get?title=").append(enc(title)).append("&artist=").append(enc(artist));
         if (!album.isEmpty()) {
            q.append("&album=").append(enc(album));
         }
         if (duration > 0L) {
            q.append("&duration=").append(Math.round(duration / 1000.0));
         }
         JsonElement e = get(q.toString());
         if (e == null || !e.isJsonObject()) {
            return null;
         }
         JsonObject o = e.getAsJsonObject();
         JsonObject meta = o.has("meta") && o.get("meta").isJsonObject() ? o.getAsJsonObject("meta") : new JsonObject();
         if (!"word".equals(str(meta, "level")) || !o.has("lines") || !o.get("lines").isJsonArray()) {
            return null;
         }
         // A version more than 10s longer or shorter is probably a different recording (live, extended...).
         if (duration > 0L && o.has("track") && o.get("track").isJsonObject()) {
            JsonObject tr = o.getAsJsonObject("track");
            if (tr.has("duration") && !tr.get("duration").isJsonNull()) {
               double d = tr.get("duration").getAsDouble();
               if (d > 0.0 && Math.abs(d - duration / 1000.0) > 10.0) {
                  return null;
               }
            }
         }
         for (JsonElement el : o.getAsJsonArray("lines")) {
            if (el.isJsonObject()) {
               String tx = str(el.getAsJsonObject(), "text");
               if (isSection(tx) && SUNG_SECTION.matcher(tx).matches()) {
                  return null; // "Chorus" instead of the words: LRCLIB's full lyrics are better
               }
            }
         }
         List<Line> out = parseMux(o.getAsJsonArray("lines"));
         // Timing made for a different cut of the song (KuGou often has these): lines that run past the end of the
         // song we're playing would show every line far too early. LRCLIB's timing matches the length, so use that.
         if (duration > 0L && !out.isEmpty()) {
            Line last = out.get(out.size() - 1);
            long lastAt = last.instrumental() ? last.time() : Math.max(last.time(), last.end());
            if (lastAt > duration + 3000L) {
               return null;
            }
         }
         return out.isEmpty() ? null : out;
      } catch (Exception ex) {
         return null;
      }
   }

   private static long num(JsonObject o, String k, long def) {
      return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsLong() : def;
   }

   /** LRCMux lines: {text, start, end, words: [{text, start, end}]}, times in ms; word texts carry their trailing space. */
   static List<Line> parseMux(JsonArray arr) {
      record L(long start, long end, String text, int[] at, long[] wt, long[] we) {
      }
      List<L> ls = new ArrayList<>();
      for (JsonElement el : arr) {
         if (!el.isJsonObject()) {
            continue;
         }
         JsonObject o = el.getAsJsonObject();
         long start = num(o, "start", -1L);
         if (start < 0L) {
            continue;
         }
         long end = num(o, "end", -1L);
         StringBuilder sb = new StringBuilder();
         List<Integer> at = new ArrayList<>();
         List<Long> wt = new ArrayList<>();
         List<Long> we = new ArrayList<>();
         if (o.has("words") && o.get("words").isJsonArray()) {
            for (JsonElement we0 : o.getAsJsonArray("words")) {
               if (!we0.isJsonObject()) {
                  continue;
               }
               JsonObject w = we0.getAsJsonObject();
               String txt = str(w, "text");
               long ws = num(w, "start", -1L);
               if (txt.isBlank() || ws < 0L) {
                  sb.append(txt);
                  continue;
               }
               // Times only move forward; a word ends no earlier than it starts.
               long prev = wt.isEmpty() ? Long.MIN_VALUE : wt.get(wt.size() - 1);
               ws = Math.max(ws, prev);
               int lead = txt.length() - txt.stripLeading().length();
               sb.append(txt, 0, lead);
               at.add(sb.length());
               sb.append(txt.substring(lead));
               wt.add(ws);
               we.add(Math.max(ws, num(w, "end", ws)));
            }
         }
         String text = sb.toString();
         if (at.isEmpty()) {
            text = str(o, "text");
         }
         if (isSection(text) || isSection(str(o, "text"))) {
            text = "";
            at.clear();
         }
         int lead = text.length() - text.stripLeading().length();
         text = text.trim();
         if (text.isEmpty()) {
            ls.add(new L(start, end, "", null, null, null));
            continue;
         }
         if (at.isEmpty()) {
            ls.add(new L(start, end, text, null, null, null));
            continue;
         }
         int[] a = new int[at.size()];
         long[] t = new long[at.size()];
         long[] e = new long[at.size()];
         for (int k = 0; k < a.length; k++) {
            a[k] = Math.max(0, Math.min(text.length() - 1, at.get(k) - lead));
            t[k] = wt.get(k);
            e[k] = we.get(k);
         }
         a[0] = 0;
         long lineEnd = Math.max(end, e[e.length - 1]);
         ls.add(new L(Math.min(start, t[0]), lineEnd, text, a, t, e));
      }
      ls.sort(Comparator.comparingLong(L::start));
      List<Line> out = new ArrayList<>();
      long firstSung = ls.stream().filter(l -> !l.text().isEmpty()).mapToLong(L::start).findFirst().orElse(-1L);
      if (firstSung >= BREAK_MIN && !ls.isEmpty() && !ls.get(0).text().isEmpty()) {
         out.add(dots(0L, firstSung));
      }
      for (int i = 0; i < ls.size(); i++) {
         L l = ls.get(i);
         long next = i + 1 < ls.size() ? ls.get(i + 1).start() : -1L;
         if (l.text().isEmpty()) {
            out.add(dots(l.start(), next > l.start() ? next : l.start() + 8000L));
            continue;
         }
         Line line = l.at() != null
            ? new Line(l.start(), l.text(), false, l.at(), l.wt(), l.end(), l.we())
            : timed(new Raw(l.start(), l.text(), List.of(), List.of()), next);
         out.add(line);
         if (next > 0L && line.end() > 0L && next - line.end() >= BREAK_MIN && !ls.get(i + 1).text().isEmpty()) {
            out.add(dots(line.end() + 500L, next));
         }
      }
      return out;
   }

   private static String norm(String s) {
      return s.toLowerCase().replaceAll("[^\\p{L}\\p{N}]", "");
   }

   /**
    * For each line of {@code base} whose words match a line of {@code words} (in order), uses that line's word timing,
    * moved to start when {@code base}'s line does and squeezed if it would run into the next line.
    */
   static List<Line> graft(List<Line> base, List<Line> words) {
      List<Line> out = new ArrayList<>(base.size());
      int j = 0;
      for (int i = 0; i < base.size(); i++) {
         Line b = base.get(i);
         Line w = null;
         if (!b.instrumental() && !norm(b.text()).isEmpty()) {
            String key = norm(b.text());
            // Look a few lines ahead, so one missing or extra line doesn't break the matching.
            for (int k = j; k < Math.min(words.size(), j + 6); k++) {
               Line c = words.get(k);
               if (!c.instrumental() && c.wordTime() != null && norm(c.text()).equals(key)) {
                  w = c;
                  j = k + 1;
                  break;
               }
            }
         }
         if (w == null) {
            out.add(b);
            continue;
         }
         long next = Long.MAX_VALUE;
         for (int k = i + 1; k < base.size(); k++) {
            if (base.get(k).time() > b.time()) {
               next = base.get(k).time();
               break;
            }
         }
         long w0 = w.wordTime()[0];
         long span = Math.max(1L, w.end() - w0);
         long room = next == Long.MAX_VALUE ? span : Math.max(1L, next - b.time() - 50L);
         double scale = span > room ? room / (double)span : 1.0;
         int n = w.wordAt().length;
         long[] t = new long[n];
         long[] e = w.wordEnd() == null ? null : new long[n];
         for (int k = 0; k < n; k++) {
            t[k] = b.time() + Math.round((w.wordTime()[k] - w0) * scale);
            if (e != null) {
               e[k] = b.time() + Math.round((w.wordEnd()[k] - w0) * scale);
            }
         }
         out.add(new Line(b.time(), w.text(), false, w.wordAt(), t, b.time() + Math.round(span * scale), e));
      }
      return out;
   }

   /**
    * The candidate the most other candidates agree with; ties go to the earlier one (word-synced first, then LRCLIB's
    * exact match). Null when there are none.
    */
   static List<Line> vote(List<List<Line>> cands) {
      List<Line> best = null;
      int bestScore = -1;
      for (List<Line> c : cands) {
         int score = 0;
         for (List<Line> d : cands) {
            if (d != c && agrees(c, d)) {
               score++;
            }
         }
         if (score > bestScore) {
            bestScore = score;
            best = c;
         }
      }
      return best;
   }

   /** True when two timings put the first and last sung lines within 3 seconds of each other. */
   static boolean agrees(List<Line> a, List<Line> b) {
      long[] x = span(a);
      long[] y = span(b);
      if (x == null || y == null) {
         return true;
      }
      return Math.abs(x[0] - y[0]) <= 3000L && Math.abs(x[1] - y[1]) <= 3000L;
   }

   /** Start of the first and last sung (non-instrumental) line, or null. */
   private static long[] span(List<Line> ls) {
      long first = -1L;
      long last = -1L;
      for (Line l : ls) {
         if (!l.instrumental() && l.time() >= 0L) {
            if (first < 0L) {
               first = l.time();
            }
            last = l.time();
         }
      }
      return first < 0L ? null : new long[]{first, last};
   }

   /** Exact match first (title + artist + album + length), then a search. */
   private static JsonObject lookup(String title, String artist, String album, long duration, List<JsonObject> others) throws Exception {
      if (title.isEmpty()) {
         return null;
      }
      // All uploads of this song with the right length, for the timing vote.
      JsonElement all = get("https://lrclib.net/api/search?track_name=" + enc(title) + (artist.isEmpty() ? "" : "&artist_name=" + enc(artist)));
      if (all != null && all.isJsonArray()) {
         for (JsonElement el : all.getAsJsonArray()) {
            if (el.isJsonObject() && others.size() < 12) {
               JsonObject o = el.getAsJsonObject();
               double d = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : -1.0;
               if (!str(o, "syncedLyrics").isEmpty() && (duration <= 0L || d > 0.0 && Math.abs(d - duration / 1000.0) <= 3.0)) {
                  others.add(o);
               }
            }
         }
      }
      if (!artist.isEmpty()) {
         StringBuilder q = new StringBuilder("https://lrclib.net/api/get?track_name=").append(enc(title)).append("&artist_name=").append(enc(artist));
         if (!album.isEmpty()) {
            q.append("&album_name=").append(enc(album));
         }
         if (duration > 0L) {
            q.append("&duration=").append(Math.round(duration / 1000.0));
         }
         JsonElement e = get(q.toString());
         if (e != null && e.isJsonObject() && e.getAsJsonObject().has("id")) {
            return e.getAsJsonObject();
         }
      }
      return all != null && all.isJsonArray() ? best(all.getAsJsonArray(), duration) : null;
   }

   /** Closest-length timed copy of the song, at most 40% faster or slower than the one playing. */
   private static JsonObject autoFit(String title, String artist, long duration) throws Exception {
      if (title.isEmpty()) {
         return null;
      }
      JsonElement all = get("https://lrclib.net/api/search?track_name=" + enc(title) + (artist.isEmpty() ? "" : "&artist_name=" + enc(artist)));
      if (all == null || !all.isJsonArray()) {
         return null;
      }
      JsonObject best = null;
      double bestDiff = Double.MAX_VALUE;
      for (JsonElement e : all.getAsJsonArray()) {
         if (!e.isJsonObject()) {
            continue;
         }
         JsonObject o = e.getAsJsonObject();
         if (str(o, "syncedLyrics").isEmpty() || !o.has("duration") || o.get("duration").isJsonNull()) {
            continue;
         }
         double r = o.get("duration").getAsDouble() * 1000.0 / duration;
         if (r < 0.6 || r > 1.4) {
            continue;
         }
         double diff = Math.abs(Math.log(r));
         if (diff < bestDiff) {
            bestDiff = diff;
            best = o;
         }
      }
      return best;
   }

   /** Prefers synced lyrics; skips results whose length is more than 10s off (probably a different version). */
   private static JsonObject best(JsonArray arr, long duration) {
      JsonObject best = null;
      double bestScore = Double.MAX_VALUE;
      for (JsonElement e : arr) {
         if (!e.isJsonObject()) {
            continue;
         }
         JsonObject o = e.getAsJsonObject();
         double diff = 0.0;
         if (duration > 0L && o.has("duration") && !o.get("duration").isJsonNull()) {
            diff = Math.abs(o.get("duration").getAsDouble() - duration / 1000.0);
            if (diff > 10.0) {
               continue;
            }
         }
         double score = diff + (str(o, "syncedLyrics").isEmpty() ? 100.0 : 0.0);
         if (score < bestScore) {
            bestScore = score;
            best = o;
         }
      }
      return best;
   }

   private static String str(JsonObject o, String k) {
      return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
   }

   private static JsonElement get(String url) throws Exception {
      HttpRequest req = HttpRequest.newBuilder(URI.create(url))
         .timeout(Duration.ofSeconds(10))
         .header("User-Agent", "VibeAddons/" + VibeAddons.version())
         .GET().build();
      HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (r.statusCode() == 404) {
         return null;
      }
      if (r.statusCode() != 200) {
         throw new Exception("HTTP " + r.statusCode());
      }
      return JsonParser.parseString(r.body());
   }

   private static long stamp(Matcher m) {
      double sec = Double.parseDouble(m.group(2).replace(':', '.'));
      return Long.parseLong(m.group(1)) * 60000L + Math.round(sec * 1000.0);
   }

   /** A raw line before timing is worked out: text plus any real word times (char index, ms). */
   private record Raw(long time, String text, List<int[]> at, List<Long> times) {
   }

   static List<Line> parseLrc(String lrc) {
      List<Raw> raws = new ArrayList<>();
      for (String raw : lrc.split("\\r?\\n")) {
         Matcher m = STAMP.matcher(raw);
         List<Long> times = new ArrayList<>();
         int end = 0;
         while (m.find() && m.start() == end) {
            times.add(stamp(m));
            end = m.end();
         }
         // Strip enhanced-LRC word tags, remembering where each one sat in the clean text.
         String body = raw.substring(end);
         StringBuilder text = new StringBuilder();
         List<int[]> at = new ArrayList<>();
         List<Long> wt = new ArrayList<>();
         Matcher w = WORD_STAMP.matcher(body);
         int last = 0;
         while (w.find()) {
            text.append(body, last, w.start());
            at.add(new int[]{text.length()});
            wt.add(stamp(w));
            last = w.end();
         }
         text.append(body.substring(last));
         // Trim, shifting the word positions to match.
         String full = text.toString();
         int lead = full.length() - full.stripLeading().length();
         String clean = isSection(full) ? "" : full.trim();
         for (int[] a : at) {
            a[0] = Math.max(0, Math.min(clean.length(), a[0] - lead));
         }
         for (long time : times) {
            raws.add(new Raw(time, clean, at, wt));
         }
      }
      raws.sort(Comparator.comparingLong(Raw::time));
      List<Line> out = new ArrayList<>();
      // Intro: dots until the first sung line.
      long firstSung = raws.stream().filter(r -> !r.text().isEmpty()).mapToLong(Raw::time).findFirst().orElse(-1L);
      if (firstSung >= BREAK_MIN && !raws.isEmpty() && !raws.get(0).text().isEmpty()) {
         out.add(dots(0L, firstSung));
      }
      for (int i = 0; i < raws.size(); i++) {
         Raw r = raws.get(i);
         long next = i + 1 < raws.size() ? raws.get(i + 1).time() : -1L;
         if (r.text().isEmpty()) {
            // LRCLIB marks instrumental breaks with an empty line.
            out.add(dots(r.time(), next > r.time() ? next : r.time() + 8000L));
            continue;
         }
         Line l = timed(r, next);
         out.add(l);
         // A long gap with no marker: add dots once the line has been sung.
         if (next > 0L && l.end() > 0L && next - l.end() >= BREAK_MIN && !raws.get(i + 1).text().isEmpty()) {
            out.add(dots(l.end() + 500L, next));
         }
      }
      return out;
   }

   private static Line dots(long from, long to) {
      return new Line(from, DOTS, true, new int[]{0}, new long[]{from}, Math.max(from + 1L, to));
   }

   /** Works out when each word is sung: real tags if the line had them, otherwise a syllable-based estimate. */
   private static Line timed(Raw r, long next) {
      String text = r.text();
      if (!r.at().isEmpty()) {
         List<Integer> at = new ArrayList<>();
         List<Long> times = new ArrayList<>();
         long end = -1L;
         for (int k = 0; k < r.at().size(); k++) {
            int a = r.at().get(k)[0];
            long t = r.times().get(k);
            if (a >= text.length()) {
               end = Math.max(end, t); // a tag after the last word marks when it ends
            } else if (at.isEmpty() || a > at.get(at.size() - 1)) {
               at.add(a);
               times.add(t);
            }
         }
         if (!at.isEmpty()) {
            if (at.get(0) > 0) {
               at.set(0, 0);
            }
            long lastT = times.get(times.size() - 1);
            if (end <= lastT) {
               long guess = lastT + syllables(text.substring(at.get(at.size() - 1))) * MS_PER_SYLLABLE;
               end = next > lastT ? Math.min(next, guess) : guess;
            }
            return new Line(r.time(), text, false, at.stream().mapToInt(Integer::intValue).toArray(),
               times.stream().mapToLong(Long::longValue).toArray(), end);
         }
      }
      // Estimate: each word takes time in proportion to its syllables, with a short pause after commas etc.
      List<Integer> starts = new ArrayList<>();
      List<Integer> weights = new ArrayList<>();
      Matcher m = WORD.matcher(text);
      int total = 0;
      while (m.find()) {
         String word = m.group();
         // Long words (many letters per syllable, like "through", "strength") take a bit longer too.
         int letters = RX_NON_LETTERS.matcher(word).replaceAll("").length();
         int syl = syllables(word);
         int wgt = syl * 4 + Math.max(0, letters - syl * 3) + (PAUSE_AFTER.matcher(word).matches() ? 2 : 0);
         starts.add(m.start());
         weights.add(wgt);
         total += wgt;
      }
      if (!weights.isEmpty()) {
         // Singers usually hold the last word of a line.
         int lastW = weights.get(weights.size() - 1);
         weights.set(weights.size() - 1, lastW + 3);
         total += 3;
      }
      if (starts.isEmpty()) {
         return new Line(r.time(), text);
      }
      long est = Math.max(600L, total * MS_PER_SYLLABLE / 4L);
      long gap = next > r.time() ? next - r.time() : Long.MAX_VALUE;
      // If the line fills most of the gap, it's sung across it; otherwise it's sung at a normal pace then held.
      long dur = gap <= est * 3L / 2L ? gap * 92L / 100L : est;
      int[] at = new int[starts.size()];
      long[] times = new long[starts.size()];
      long acc = 0L;
      for (int k = 0; k < at.length; k++) {
         at[k] = starts.get(k);
         times[k] = r.time() + dur * acc / total;
         acc += weights.get(k);
      }
      at[0] = 0;
      return new Line(r.time(), text, false, at, times, r.time() + dur);
   }

   /** Rough syllable count (vowel groups, silent trailing 'e' ignored). */
   static int syllables(String word) {
      String w = RX_NON_SYLLABLE.matcher(word.toLowerCase()).replaceAll("");
      if (w.length() > 2 && w.endsWith("e") && !w.endsWith("le") && !w.endsWith("ee")) {
         w = w.substring(0, w.length() - 1);
      }
      Matcher m = VOWELS.matcher(w);
      int n = 0;
      while (m.find()) {
         n++;
      }
      return Math.max(1, n);
   }

   /** Index of the line being sung at {@code pos} ms, or -1 before the first one. */
   public static int current(List<Line> ls, long pos) {
      int lo = 0;
      int hi = ls.size() - 1;
      int found = -1;
      while (lo <= hi) {
         int mid = (lo + hi) >>> 1;
         if (ls.get(mid).time() <= pos) {
            found = mid;
            lo = mid + 1;
         } else {
            hi = mid - 1;
         }
      }
      return found;
   }
}
