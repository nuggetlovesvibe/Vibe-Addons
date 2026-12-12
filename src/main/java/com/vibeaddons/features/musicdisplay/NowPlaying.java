package com.vibeaddons.features.musicdisplay;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.FeatureConfig;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What's playing right now, read from Windows' media controls (SMTC) through a small PowerShell helper.
 * Works with any app that shows up in the Windows media flyout: Spotify, browsers, Apple Music, etc.
 */
public final class NowPlaying {
   private static final Logger LOG = LoggerFactory.getLogger("VibeAddons/MusicDisplay");
   public static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
   public static final Identifier COVER = VibeAddons.id("musicdisplay/cover");
   public static final int COVER_SIZE = 128;

   /** One snapshot of the playing track. Times are in ms. */
   public record Track(String app, String title, String artist, String album, boolean playing, long duration, long basePos, long baseAt) {
      public long position() {
         long p = this.basePos + (this.playing ? System.currentTimeMillis() - this.baseAt : 0L);
         return this.duration > 0 ? Math.max(0L, Math.min(this.duration, p)) : Math.max(0L, p);
      }

      public String key() {
         return this.app + "|" + this.title + "|" + this.artist;
      }
   }

   private static volatile Track track;
   private static volatile String status = "Not started";
   private static Process process;
   private static long nextStart;
   private static int failures;
   private static int artHash;
   private static volatile int[] pendingArt;
   private static DynamicTexture coverTex;
   private static volatile boolean hasCover;
   /** Track key the app sent cover art for, and the key we already asked iTunes about. */
   private static volatile String artKey = "";
   private static volatile String lookupKey = "";
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

   private NowPlaying() {
   }

   public static Track track() {
      return track;
   }

   public static String status() {
      return WINDOWS ? status : "Only works on Windows";
   }

   public static boolean hasCover() {
      return hasCover;
   }

   /** Called every client tick: keeps the helper running only while it's needed. */
   static synchronized void tick(boolean wanted) {
      if (!WINDOWS) {
         return;
      }
      if (!wanted) {
         stop();
         return;
      }
      int[] art = pendingArt;
      if (art != null) {
         pendingArt = null;
         uploadCover(art);
      }
      if ((process == null || !process.isAlive()) && System.currentTimeMillis() >= nextStart) {
         start();
      }
   }

   static synchronized void stop() {
      if (process != null) {
         process.descendants().forEach(ProcessHandle::destroy);
         process.destroy();
         process = null;
         status = "Stopped";
      }
      track = null;
   }

   private static void start() {
      // Back off if PowerShell keeps dying (10s, 20s, ... up to 2 min).
      nextStart = System.currentTimeMillis() + Math.min(120000L, 10000L * (1L + failures));
      try {
         Path dir = FeatureConfig.dir().resolve("musicdisplay");
         Files.createDirectories(dir);
         Path script = dir.resolve("nowplaying.ps1");
         try (InputStream in = NowPlaying.class.getResourceAsStream("/assets/vibeaddons/musicdisplay/nowplaying.ps1")) {
            if (in == null) {
               status = "Helper script missing";
               return;
            }
            Files.write(script, in.readAllBytes());
         }
         ProcessBuilder pb = new ProcessBuilder(
            "powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-File", script.toString(), "-ParentPid", Long.toString(ProcessHandle.current().pid())
         );
         pb.redirectError(dir.resolve("helper.log").toFile());
         pb.redirectInput(ProcessBuilder.Redirect.PIPE);
         Process p = pb.start();
         process = p;
         status = "Starting...";
         Thread t = new Thread(() -> read(p), "Vibe Music Display");
         t.setDaemon(true);
         t.start();
      } catch (Exception e) {
         failures++;
         status = "Couldn't start PowerShell";
         LOG.warn("Music Display helper failed to start", e);
      }
   }

   private static void read(Process p) {
      long started = System.currentTimeMillis();
      boolean gotLine = false;
      try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
         String line;
         while ((line = r.readLine()) != null) {
            line = line.trim();
            if (!line.startsWith("{")) {
               continue;
            }
            gotLine = true;
            failures = 0;
            try {
               handle(JsonParser.parseString(line).getAsJsonObject());
            } catch (Exception e) {
               LOG.debug("Bad Music Display line", e);
            }
         }
      } catch (Exception ignored) {
      }
      synchronized (NowPlaying.class) {
         if (process == p) {
            process = null;
            track = null;
            if (!gotLine || System.currentTimeMillis() - started < 15000L) {
               failures++;
            }
            status = "Helper stopped (see config/vibeaddons/musicdisplay/helper.log)";
         }
      }
   }

   private static String str(JsonObject o, String k) {
      return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString().trim() : "";
   }

   private static long num(JsonObject o, String k) {
      return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsLong() : 0L;
   }

   private static void handle(JsonObject o) {
      if (!o.has("ok") || !o.get("ok").getAsBoolean()) {
         track = null;
         status = "Nothing playing";
         return;
      }
      String title = str(o, "title");
      if (title.isEmpty()) {
         track = null;
         status = "Nothing playing";
         return;
      }
      long now = System.currentTimeMillis();
      boolean playing = o.has("playing") && o.get("playing").getAsBoolean();
      long dur = Math.max(0L, num(o, "dur"));
      long pos = num(o, "pos");
      long upd = num(o, "upd");
      long sent = num(o, "now");
      // Move the reported position forward to *our* now (covers the app's update lag plus PowerShell/pipe latency).
      // Both clocks are this PC's wall clock. Fall back to the helper's send time if the app's timestamp looks wrong.
      long since = now - upd;
      boolean noStamp = upd <= 0L || since < 0L || since >= Math.max(dur, 1L) + 5000L;
      if (noStamp) {
         since = sent > 0L ? Math.max(0L, now - sent) : 0L;
      }
      if (playing) {
         pos += since;
      }
      // Same raw position as last time from an app with no usable timestamp = no new info, ignore it.
      boolean stale = noStamp && rawPos == num(o, "pos");
      rawPos = num(o, "pos");
      String artist = str(o, "artist");
      String album = str(o, "album");
      // Apple Music puts "Artist — Album" in the artist field and leaves the album empty.
      int dash = artist.indexOf(" \u2014 ");
      if (dash > 0) {
         if (album.isEmpty()) {
            album = artist.substring(dash + 3).trim();
         }
         artist = artist.substring(0, dash).trim();
      }
      Track old = track;
      Track next = new Track(str(o, "app"), title, artist, album, playing, dur, pos, now);
      if (old != null && old.key().equals(next.key()) && old.playing() == playing && old.duration() == dur) {
         long target = dur > 0L ? Math.max(0L, Math.min(dur, pos)) : Math.max(0L, pos);
         long err = target - old.position();
         if (playing && Math.abs(err) < 1500L) {
            // Small drift: keep the smooth clock and pull it halfway to the app each report (~0.5s apart),
            // so it locks on within a second or two instead of staying up to 1.5s off forever.
            if (stale || Math.abs(err) <= 25L) {
               next = old;
            } else {
               next = new Track(next.app(), title, artist, album, true, dur, old.position() + err / 2L, now);
            }
         }
      } else if (old == null || !old.key().equals(next.key())) {
         hasCover = false;
         artHash = 0;
      }
      track = next;
      status = playing ? "Playing" : "Paused";
      String art = str(o, "art");
      if (!art.isEmpty() && art.hashCode() != artHash) {
         artHash = art.hashCode();
         try {
            int[] px = decode(Base64.getDecoder().decode(art));
            if (px != null) {
               pendingArt = px;
               artKey = next.key();
            }
         } catch (Exception e) {
            LOG.debug("Couldn't read cover art", e);
         }
      }
      // No cover from the app (Apple Music doesn't share one): look it up on iTunes after a short wait.
      String key = next.key();
      if (!key.equals(artKey) && !key.equals(lookupKey)
         && (isAppleMusic(next.app()) || old != null && old.key().equals(key) && now - firstSeen >= 3000L)) {
         lookupKey = key;
         Track t = next;
         Thread th = new Thread(() -> fetchCover(t), "Vibe Music Cover");
         th.setDaemon(true);
         th.start();
      }
      if (old == null || !old.key().equals(key)) {
         firstSeen = now;
      }
   }

   private static long firstSeen;
   private static long rawPos = -1L;

   static boolean isAppleMusic(String app) {
      return app.toLowerCase(Locale.ROOT).contains("applemusic");
   }

   private static String enc(String s) {
      return URLEncoder.encode(s, StandardCharsets.UTF_8);
   }

   /** Finds the cover on the free iTunes Search API (no key) and queues it if the song is still playing. */
   private static void fetchCover(Track t) {
      try {
         String term = (t.artist() + " " + t.title()).trim();
         JsonObject res = JsonParser.parseString(get("https://itunes.apple.com/search?media=music&entity=song&limit=10&term=" + enc(term), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)))
            .getAsJsonObject();
         String url = null;
         int bestScore = -1;
         for (JsonElement e : res.getAsJsonArray("results")) {
            JsonObject r = e.getAsJsonObject();
            if (!r.has("artworkUrl100")) {
               continue;
            }
            int score = (same(r, "trackName", t.title()) ? 2 : 0) + (same(r, "artistName", t.artist()) ? 2 : 0) + (same(r, "collectionName", t.album()) ? 1 : 0);
            if (score > bestScore) {
               bestScore = score;
               url = r.get("artworkUrl100").getAsString();
            }
         }
         if (url == null) {
            return;
         }
         byte[] img = get(url.replace("100x100bb", "300x300bb"), HttpResponse.BodyHandlers.ofByteArray());
         int[] px = decode(img);
         Track now = track;
         // Only use it if the app hasn't sent real art meanwhile and the same song is still on.
         if (px != null && now != null && now.key().equals(t.key()) && !t.key().equals(artKey)) {
            pendingArt = px;
         }
      } catch (Exception e) {
         LOG.debug("Couldn't look up cover art", e);
      }
   }

   private static boolean same(JsonObject o, String k, String v) {
      return !v.isEmpty() && o.has(k) && o.get(k).getAsString().equalsIgnoreCase(v);
   }

   private static <T> T get(String url, HttpResponse.BodyHandler<T> body) throws Exception {
      HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
         .header("User-Agent", "VibeAddons/" + VibeAddons.version()).GET().build();
      HttpResponse<T> r = HTTP.send(req, body);
      if (r.statusCode() != 200) {
         throw new Exception("HTTP " + r.statusCode());
      }
      return r.body();
   }

   /** Square-crops and scales the cover to COVER_SIZE, returns ARGB pixels. */
   private static int[] decode(byte[] data) throws Exception {
      BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
      if (img == null) {
         return null;
      }
      // Many apps (Spotify) pad the cover with bars; crop to the centred square.
      int side = Math.min(img.getWidth(), img.getHeight());
      BufferedImage sq = img.getSubimage((img.getWidth() - side) / 2, (img.getHeight() - side) / 2, side, side);
      BufferedImage out = new BufferedImage(COVER_SIZE, COVER_SIZE, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = out.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(sq, 0, 0, COVER_SIZE, COVER_SIZE, null);
      g.dispose();
      return out.getRGB(0, 0, COVER_SIZE, COVER_SIZE, null, 0, COVER_SIZE);
   }

   private static void uploadCover(int[] px) {
      if (px == null) {
         return;
      }
      if (coverTex == null) {
         coverTex = new DynamicTexture(() -> "vibeaddons music cover", COVER_SIZE, COVER_SIZE, false);
         Minecraft.getInstance().getTextureManager().register(COVER, coverTex);
      }
      NativeImage n = coverTex.getPixels();
      for (int y = 0; y < COVER_SIZE; y++) {
         for (int x = 0; x < COVER_SIZE; x++) {
            int c = px[y * COVER_SIZE + x];
            n.setPixelABGR(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16) & 0xFF);
         }
      }
      coverTex.upload();
      hasCover = true;
   }
}
