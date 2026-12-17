package com.vibeaddons.features.musicdisplay;

import com.vibeaddons.core.FeatureConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Auto sync by ear (Windows). A helper listens to the PC's sound output and reports how loud the voice range is,
 * every 20 ms. Once a second that loudness is matched against when the lyrics say someone is singing, over the
 * last ~12 s, at every shift from -3 s to +3 s. The shift that fits best is how far the lyrics are off. A few
 * agreeing measurements are needed before it counts, and the offset shown moves there in shrinking steps.
 */
final class AudioSync {
   private static final Logger LOG = LoggerFactory.getLogger("VibeAddons/AudioSync");
   private static final int BIN = 20;
   private static final int WINDOW = 12000;
   private static final int MAX_LAG = 3000;
   /** Before the first measurement: a little ahead, for the delay between the player's report and the speakers. */
   static final long DEFAULT_LEAD = 300L;

   private static Process process;
   private static long nextStart;
   private static int failures;
   /** Loudness bins: wall-clock time of each bin and its value. */
   private static final ArrayDeque<long[]> bins = new ArrayDeque<>();
   private static final ArrayDeque<Long> measured = new ArrayDeque<>();
   private static volatile String songKey = "";
   private static long lastMeasure;
   private static volatile double target = DEFAULT_LEAD;
   private static double shown = DEFAULT_LEAD;
   private static long shownAt;

   private AudioSync() {
   }

   /** Called every tick: runs the helper only while Auto sync has synced lyrics to follow. */
   static synchronized void tick(boolean wanted, NowPlaying.Track t) {
      if (!NowPlaying.WINDOWS) {
         return;
      }
      if (!wanted || t == null) {
         stop();
         return;
      }
      if (!t.key().equals(songKey)) {
         songKey = t.key();
         synchronized (bins) {
            measured.clear();
         }
         target = DEFAULT_LEAD;
      }
      if ((process == null || !process.isAlive()) && System.currentTimeMillis() >= nextStart) {
         start();
      }
      long now = System.currentTimeMillis();
      if (t.playing() && Lyrics.state() == Lyrics.State.SYNCED && now - lastMeasure >= 1000L) {
         lastMeasure = now;
         List<Lyrics.Line> ls = Lyrics.lines();
         Thread th = new Thread(() -> measure(t, ls), "Vibe Audio Match");
         th.setDaemon(true);
         th.start();
      }
   }

   /** The offset (ms) to add on top of the player's position, eased toward the measured one. */
   static long offset() {
      long now = System.nanoTime();
      double dt = shownAt == 0L ? 0.0 : Math.min(0.25, (now - shownAt) / 1.0E9);
      shownAt = now;
      double err = target - shown;
      if (Math.abs(err) > 1500.0) {
         shown = target;
      } else if (Math.abs(err) > 10.0) {
         // Big gaps close fast, then the steps shrink as it gets close, so it settles without overshooting.
         double speed = Math.abs(err) > 400.0 ? 2.0 : 0.6;
         shown += err * Math.min(1.0, dt * speed);
      }
      return Math.round(shown);
   }

   static synchronized void stop() {
      if (process != null) {
         process.descendants().forEach(ProcessHandle::destroy);
         process.destroy();
         process = null;
      }
      synchronized (bins) {
         bins.clear();
      }
   }

   private static void start() {
      nextStart = System.currentTimeMillis() + Math.min(120000L, 10000L * (1L + failures));
      try {
         Path dir = FeatureConfig.dir().resolve("musicdisplay");
         Files.createDirectories(dir);
         Path script = dir.resolve("audiolevel.ps1");
         try (InputStream in = AudioSync.class.getResourceAsStream("/assets/vibeaddons/musicdisplay/audiolevel.ps1")) {
            if (in == null) {
               return;
            }
            Files.write(script, in.readAllBytes());
         }
         ProcessBuilder pb = new ProcessBuilder(
            "powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", script.toString(), "-ParentPid", Long.toString(ProcessHandle.current().pid())
         );
         pb.redirectError(dir.resolve("audio.log").toFile());
         pb.redirectInput(ProcessBuilder.Redirect.PIPE);
         Process p = pb.start();
         process = p;
         Thread th = new Thread(() -> read(p), "Vibe Audio Sync");
         th.setDaemon(true);
         th.start();
      } catch (Exception e) {
         failures++;
         LOG.warn("Audio sync helper failed to start", e);
      }
   }

   private static void read(Process p) {
      try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
         String line;
         while ((line = r.readLine()) != null) {
            line = line.trim();
            if (!line.startsWith("{")) {
               continue;
            }
            failures = 0;
            try {
               JsonObject o = JsonParser.parseString(line).getAsJsonObject();
               long t0 = o.get("t").getAsLong();
               JsonArray e = o.getAsJsonArray("e");
               synchronized (bins) {
                  for (int i = 0; i < e.size(); i++) {
                     bins.addLast(new long[]{t0 + (long)i * BIN, Double.doubleToRawLongBits(e.get(i).getAsDouble())});
                  }
                  long cut = System.currentTimeMillis() - WINDOW - 2000L;
                  while (!bins.isEmpty() && bins.peekFirst()[0] < cut) {
                     bins.pollFirst();
                  }
               }
            } catch (Exception ex) {
               LOG.debug("Bad audio line", ex);
            }
         }
      } catch (Exception ignored) {
      }
      synchronized (AudioSync.class) {
         if (process == p) {
            process = null;
            failures++;
         }
      }
   }

   /** 1 where the lyrics say a word (or, without word times, a line) is being sung at {@code pos}, else 0. */
   private static boolean singing(List<Lyrics.Line> ls, long pos) {
      int i = Lyrics.current(ls, pos);
      if (i < 0 || i >= ls.size()) {
         return false;
      }
      Lyrics.Line l = ls.get(i);
      if (l.instrumental() || l.text().isBlank()) {
         return false;
      }
      long end = l.end() > l.time() ? l.end() : i + 1 < ls.size() ? ls.get(i + 1).time() : l.time() + 4000L;
      if (pos >= end) {
         return false;
      }
      if (l.wordTime() != null && l.wordTime().length > 0) {
         for (int k = 0; k < l.wordTime().length; k++) {
            long w0 = l.wordTime()[k];
            long w1 = l.wordEnd() != null ? l.wordEnd()[k] : k + 1 < l.wordTime().length ? l.wordTime()[k + 1] : end;
            if (pos >= w0 && pos < w1) {
               return true;
            }
         }
         return false;
      }
      return true;
   }

   private static void measure(NowPlaying.Track t, List<Lyrics.Line> ls) {
      List<long[]> win;
      synchronized (bins) {
         win = new ArrayList<>(bins);
      }
      long now = System.currentTimeMillis();
      win.removeIf(b -> b[0] < now - WINDOW);
      int n = win.size();
      if (n < WINDOW / BIN / 2) {
         return;
      }
      // Song position (incl. the length-difference shift) each bin was heard at.
      long base = t.position() + Lyrics.autoOffset();
      double[] a = new double[n];
      long[] pos = new long[n];
      for (int i = 0; i < n; i++) {
         a[i] = Math.log(Double.longBitsToDouble(win.get(i)[1]) + 1.0E-4);
         pos[i] = base - (now - win.get(i)[0]);
      }
      // Loudness changes, not loudness: a quick rise is a voice coming in, a drop is it stopping.
      double[] da = new double[n];
      for (int i = 2; i < n; i++) {
         da[i] = a[i] - (a[i - 1] + a[i - 2]) / 2.0;
      }
      if (!zscore(da)) {
         return;
      }
      int lags = MAX_LAG / BIN;
      double best = -1.0;
      double second = -1.0;
      int bestLag = 0;
      double[] corr = new double[2 * lags + 1];
      double[] b = new double[n];
      double[] db = new double[n];
      for (int L = -lags; L <= lags; L++) {
         for (int i = 0; i < n; i++) {
            b[i] = singing(ls, pos[i] + (long)L * BIN) ? 1.0 : 0.0;
         }
         for (int i = 2; i < n; i++) {
            db[i] = b[i] - (b[i - 1] + b[i - 2]) / 2.0;
         }
         if (!zscore(db)) {
            return; // no word starts or stops in the window: nothing to line up
         }
         double s = 0.0;
         for (int i = 0; i < n; i++) {
            s += da[i] * db[i];
         }
         s /= n;
         corr[L + lags] = s;
         if (s > best) {
            best = s;
            bestLag = L;
         }
      }
      for (int L = -lags; L <= lags; L++) {
         if (Math.abs(L - bestLag) > 10) {
            second = Math.max(second, corr[L + lags]);
         }
      }
      // Only trust a clear, standout match.
      if (best < 0.06 || best - second < 0.015) {
         return;
      }
      long lag = (long)bestLag * BIN;
      LOG.info("Audio sync: lyrics best match {} ms (score {})", lag, String.format("%.3f", best));
      synchronized (bins) {
         measured.addLast(lag);
         while (measured.size() > 7) {
            measured.pollFirst();
         }
         if (measured.size() >= 2) {
            long[] m = measured.stream().mapToLong(Long::longValue).toArray();
            Arrays.sort(m);
            long med = m[m.length / 2];
            // Need most recent measurements to agree before moving.
            int near = 0;
            for (long v : m) {
               if (Math.abs(v - med) <= 120L) {
                  near++;
               }
            }
            if (near * 2 > m.length) {
               target = med;
            }
         }
      }
   }

   private static boolean zscore(double[] x) {
      double mean = 0.0;
      for (double v : x) {
         mean += v;
      }
      mean /= x.length;
      double var = 0.0;
      for (double v : x) {
         var += (v - mean) * (v - mean);
      }
      double sd = Math.sqrt(var / x.length);
      if (sd < 1.0E-6) {
         return false;
      }
      for (int i = 0; i < x.length; i++) {
         x[i] = (x[i] - mean) / sd;
      }
      return true;
   }
}
