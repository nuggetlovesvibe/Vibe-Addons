package com.vibeaddons.features.cape;

import com.mojang.blaze3d.platform.NativeImage;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.FeatureConfig;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/** Turns a link (Discord, Giphy, Tenor, Imgur, any direct image) into cape textures. */
public final class CapeLoader {
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final int MAX_BYTES = 28 * 1024 * 1024;
   private static final int MAX_SIDE = 256;
   private static final int MAX_FRAMES = 200;
   /** Hosts other players' capes may come from. The API enforces the same list. */
   private static final String[] SHARED_HOSTS = {
      "discordapp.com", "discordapp.net", "discord.com", "giphy.com", "tenor.com", "imgur.com", "catbox.moe",
      "gyazo.com", "postimg.cc", "ibb.co", "githubusercontent.com", "pinimg.com", "redd.it", "imgbox.com", "gifer.com", "tumblr.com", "klipy.com"
   };
   private static final Pattern OG_IMAGE = Pattern.compile(
      "<meta[^>]+(?:property|name)=[\"'](?:og:image|twitter:image)[\"'][^>]*content=[\"']([^\"']+)[\"']"
         + "|<meta[^>]+content=[\"']([^\"']+)[\"'][^>]*(?:property|name)=[\"'](?:og:image|twitter:image)[\"']",
      Pattern.CASE_INSENSITIVE);
   private static final Pattern GIPHY_PAGE = Pattern.compile("^https://(?:www\\.)?giphy\\.com/(?:gifs|stickers)/(?:[^/?#]*-)?([A-Za-z0-9]+)/?(?:[?#].*)?$");
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;
   private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
      Thread t = new Thread(r, "Vibe Addons capes");
      t.setDaemon(true);
      return t;
   });

   private CapeLoader() {
   }

   public static boolean sharedHost(String url) {
      try {
         URI u = URI.create(url);
         if (!"https".equals(u.getScheme()) || u.getHost() == null) {
            return false;
         }
         String h = u.getHost().toLowerCase(Locale.ROOT);
         for (String s : SHARED_HOSTS) {
            if (h.equals(s) || h.endsWith("." + s)) {
               return true;
            }
         }
      } catch (Exception ignored) {
      }
      return false;
   }

   /** Cleans up a pasted link: page links become direct media links where we can tell without fetching. */
   public static String normalize(String raw) {
      String url = raw == null ? "" : raw.trim();
      if (url.startsWith("<") && url.endsWith(">")) {
         url = url.substring(1, url.length() - 1);
      }
      if (url.startsWith("http://")) {
         url = "https://" + url.substring(7);
      }
      Matcher g = GIPHY_PAGE.matcher(url);
      if (g.matches()) {
         return "https://media.giphy.com/media/" + g.group(1) + "/giphy.gif";
      }
      String lower = url.toLowerCase(Locale.ROOT);
      if (lower.contains("giphy.com/media/") && lower.contains(".webp")) {
         url = url.replaceAll("(?i)\\.webp", ".gif");
      }
      if (lower.contains("imgur.com/") && lower.endsWith(".gifv")) {
         url = url.substring(0, url.length() - 5) + ".gif";
      }
      if (lower.contains("discordapp.net/") || lower.contains("discordapp.com/")) {
         url = url.replaceAll("(?i)([?&])format=webp", "$1format=png");
      }
      return url;
   }

   /** Resolves a page link (Tenor, Imgur page, etc.) to its image by reading og:image. Blocking. */
   public static String resolve(String url) throws Exception {
      url = normalize(url);
      Fetched res = get(url);
      if (!res.type().contains("text/html")) {
         cachePut(url, res.body());
         return url;
      }
      String html = new String(res.body(), StandardCharsets.UTF_8);
      Matcher m = OG_IMAGE.matcher(html);
      if (!m.find()) {
         throw new Exception("that page has no image in it");
      }
      String found = (m.group(1) != null ? m.group(1) : m.group(2)).replace("&amp;", "&");
      return normalize(found);
   }

   private static final java.util.concurrent.atomic.AtomicInteger UPLOADS = new java.util.concurrent.atomic.AtomicInteger();

   /** Starts loading url into img (download or disk cache, decode, upload). */
   public static void load(String url, CapeImage img) {
      POOL.execute(() -> {
         try {
            byte[] data = fetch(url);
            Decoded d = decode(data);
            Minecraft.getInstance().execute(() -> upload(url, d, img));
         } catch (Throwable t) {
            img.error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            img.state = CapeImage.State.FAILED;
            LOG.warn("Cape: couldn't load {}: {}", url, img.error);
         }
      });
   }

   /** Longest side of a picture on the HUD, and of a GIF there (each frame is its own texture, so it stays smaller). */
   private static final int PICTURE_SIDE = 1024;
   private static final int GIF_SIDE = 320;

   /** Loads a link (page links too) or a file on this PC, sized for the HUD. */
   public static void loadPicture(String source, CapeImage img) {
      POOL.execute(() -> {
         try {
            byte[] data;
            if (source.regionMatches(true, 0, "http", 0, 4)) {
               String url = normalize(source);
               data = fetch(Files.exists(cacheFile(url)) ? url : resolve(url));
            } else {
               Path f = Path.of(source);
               if (!Files.isRegularFile(f)) {
                  throw new Exception("file not found");
               }
               if (Files.size(f) > MAX_BYTES) {
                  throw new Exception("file is over 28 MB");
               }
               data = Files.readAllBytes(f);
            }
            boolean gif = data.length > 6 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F';
            Decoded d = decode(data, gif ? GIF_SIDE : PICTURE_SIDE, MAX_FRAMES);
            Minecraft.getInstance().execute(() -> upload(source, d, img));
         } catch (Throwable t) {
            img.error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            img.state = CapeImage.State.FAILED;
            // Not the source: a file path can hold the player's real name.
            LOG.warn("Picture HUD: couldn't load a picture: {}", t.getClass().getSimpleName());
         }
      });
   }

   public static void release(CapeImage img) {
      img.released = true;
      Identifier[] ids = img.ids;
      img.ids = new Identifier[0];
      img.state = CapeImage.State.FAILED;
      Minecraft.getInstance().execute(() -> {
         TextureManager tm = Minecraft.getInstance().getTextureManager();
         for (Identifier id : ids) {
            tm.release(id);
         }
      });
   }

   private static void upload(String url, Decoded d, CapeImage img) {
      if (img.released) {
         // Released while downloading (cache eviction): uploading now would register textures nobody frees.
         return;
      }
      TextureManager tm = Minecraft.getInstance().getTextureManager();
      // A serial per upload keeps ids unique when two images share a URL (a cape and a chat preview), so releasing
      // one never frees the other's textures.
      String hash = hash(url).substring(0, 16) + "/" + UPLOADS.getAndIncrement();
      Identifier[] ids = new Identifier[d.frames.size()];
      for (int i = 0; i < ids.length; i++) {
         DynamicTexture tex = new DynamicTexture(() -> "vibeaddons cape", d.w, d.h, false);
         NativeImage n = tex.getPixels();
         int[] px = d.frames.get(i);
         for (int y = 0; y < d.h; y++) {
            for (int x = 0; x < d.w; x++) {
               int c = px[y * d.w + x];
               // ARGB -> ABGR
               n.setPixelABGR(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16) & 0xFF);
            }
         }
         tex.upload();
         ids[i] = VibeAddons.id("cape/" + hash + "/" + i);
         tm.register(ids[i], tex);
      }
      int[] ends = new int[ids.length];
      int t = 0;
      for (int i = 0; i < ids.length; i++) {
         t += d.delays.get(i);
         ends[i] = t;
      }
      img.width = d.w;
      img.height = d.h;
      img.ends = ends;
      img.total = Math.max(1, t);
      img.ids = ids;
      img.state = CapeImage.State.READY;
   }

   // ---------- download ----------

   private record Fetched(String type, byte[] body) {
   }

   private static Fetched get(String url) throws Exception {
      URI u = URI.create(url);
      if (!"https".equals(u.getScheme())) {
         throw new Exception("link must start with https://");
      }
      HttpRequest req = HttpRequest.newBuilder(u).timeout(Duration.ofSeconds(20))
         .header("User-Agent", "Mozilla/5.0 (Vibe Addons cape loader)")
         .header("Accept", "image/gif,image/png,image/jpeg,text/html;q=0.8,*/*;q=0.5")
         .GET().build();
      HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
      try (InputStream in = res.body()) {
         if (res.statusCode() != 200) {
            throw new Exception(res.statusCode() == 404 || res.statusCode() == 403
               ? "link is dead or expired (HTTP " + res.statusCode() + ")" : "HTTP " + res.statusCode());
         }
         ByteArrayOutputStream out = new ByteArrayOutputStream();
         byte[] buf = new byte[16384];
         int n;
         while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BYTES) {
               throw new Exception("file is over 28 MB");
            }
         }
         return new Fetched(res.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT), out.toByteArray());
      }
   }

   /** Disk cache first (so expiring Discord links keep working once seen), then the network. */
   private static byte[] fetch(String url) throws Exception {
      Path f = cacheFile(url);
      if (Files.exists(f)) {
         return Files.readAllBytes(f);
      }
      Fetched res = get(url);
      if (res.type().contains("text/html")) {
         throw new Exception("that's a web page, not an image - use /vibe cape <link> so it can be resolved");
      }
      cachePut(url, res.body());
      return res.body();
   }

   private static Path cacheFile(String url) {
      return FeatureConfig.dir().resolve("capes").resolve(hash(url) + ".bin");
   }

   private static void cachePut(String url, byte[] data) {
      try {
         Path f = cacheFile(url);
         Files.createDirectories(f.getParent());
         Files.write(f, data);
      } catch (Exception e) {
         LOG.warn("Cape: cache not saved", e);
      }
   }

   private static String hash(String s) {
      try {
         return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)));
      } catch (Exception e) {
         return Integer.toHexString(s.hashCode());
      }
   }

   // ---------- decode ----------

   /** Decoded picture: ARGB frames (one for a still image) and per-frame delays in ms. */
   public record Decoded(int w, int h, List<int[]> frames, List<Integer> delays) {
   }

   private static Decoded decode(byte[] data) throws Exception {
      return decode(data, MAX_SIDE, MAX_FRAMES);
   }

   /** Decodes a .gif (all frames), .png or .jpg, shrunk so its longest side is at most maxSide. */
   public static Decoded decode(byte[] data, int maxSide, int maxFrames) throws Exception {
      if (data.length > 12 && data[0] == 'R' && data[1] == 'I' && data[8] == 'W' && data[9] == 'E') {
         throw new Exception("WebP isn't supported - use a .gif, .png or .jpg link");
      }
      if (data.length > 6 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F') {
         return decodeGif(data, maxSide, maxFrames);
      }
      BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
      if (img == null) {
         throw new Exception("not an image (need .gif, .png or .jpg)");
      }
      BufferedImage s = scale(img, maxSide);
      List<int[]> frames = new ArrayList<>();
      frames.add(s.getRGB(0, 0, s.getWidth(), s.getHeight(), null, 0, s.getWidth()));
      return new Decoded(s.getWidth(), s.getHeight(), frames, List.of(1000));
   }

   private static Decoded decodeGif(byte[] data, int maxSide, int maxFrames) throws Exception {
      Iterator<ImageReader> it = ImageIO.getImageReadersByFormatName("gif");
      if (!it.hasNext()) {
         throw new Exception("no GIF decoder");
      }
      ImageReader reader = it.next();
      try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
         reader.setInput(in, false);
         int cw = 0;
         int ch = 0;
         IIOMetadata sm = reader.getStreamMetadata();
         if (sm != null) {
            Node lsd = child(sm.getAsTree("javax_imageio_gif_stream_1.0"), "LogicalScreenDescriptor");
            if (lsd != null) {
               cw = attr(lsd, "logicalScreenWidth", 0);
               ch = attr(lsd, "logicalScreenHeight", 0);
            }
         }
         BufferedImage canvas = null;
         List<int[]> frames = new ArrayList<>();
         List<Integer> delays = new ArrayList<>();
         int outW = 0;
         int outH = 0;
         for (int i = 0; i < maxFrames; i++) {
            BufferedImage frame;
            IIOMetadata meta;
            try {
               frame = reader.read(i);
               meta = reader.getImageMetadata(i);
            } catch (IndexOutOfBoundsException end) {
               break;
            } catch (Exception broken) {
               if (frames.isEmpty()) {
                  throw new Exception("broken GIF");
               }
               break;
            }
            Node root = meta.getAsTree("javax_imageio_gif_image_1.0");
            Node desc = child(root, "ImageDescriptor");
            Node gce = child(root, "GraphicControlExtension");
            int fx = desc == null ? 0 : attr(desc, "imageLeftPosition", 0);
            int fy = desc == null ? 0 : attr(desc, "imageTopPosition", 0);
            int delay = gce == null ? 10 : attr(gce, "delayTime", 10);
            String disposal = gce == null ? "none" : gce.getAttributes().getNamedItem("disposalMethod").getNodeValue();
            if (canvas == null) {
               canvas = new BufferedImage(Math.max(cw, fx + frame.getWidth()), Math.max(ch, fy + frame.getHeight()), BufferedImage.TYPE_INT_ARGB);
            }
            BufferedImage before = "restoreToPrevious".equals(disposal) ? copy(canvas) : null;
            Graphics2D g = canvas.createGraphics();
            g.drawImage(frame, fx, fy, null);
            g.dispose();
            BufferedImage s = scale(canvas, maxSide);
            outW = s.getWidth();
            outH = s.getHeight();
            frames.add(s.getRGB(0, 0, outW, outH, null, 0, outW));
            delays.add((delay <= 1 ? 10 : delay) * 10);
            if ("restoreToBackgroundColor".equals(disposal)) {
               Graphics2D c = canvas.createGraphics();
               c.setComposite(java.awt.AlphaComposite.Clear);
               c.fillRect(fx, fy, frame.getWidth(), frame.getHeight());
               c.dispose();
            } else if (before != null) {
               canvas = before;
            }
         }
         if (frames.isEmpty()) {
            throw new Exception("empty GIF");
         }
         return new Decoded(outW, outH, frames, delays);
      } finally {
         reader.dispose();
      }
   }

   private static BufferedImage copy(BufferedImage src) {
      BufferedImage b = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = b.createGraphics();
      g.drawImage(src, 0, 0, null);
      g.dispose();
      return b;
   }

   /** Shrinks so the longest side is at most maxSide; always returns a fresh ARGB image. */
   private static BufferedImage scale(BufferedImage src, int maxSide) {
      int w = src.getWidth();
      int h = src.getHeight();
      double f = Math.min(1.0, (double)maxSide / Math.max(w, h));
      int nw = Math.max(1, (int)Math.round(w * f));
      int nh = Math.max(1, (int)Math.round(h * f));
      BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = out.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.drawImage(src, 0, 0, nw, nh, null);
      g.dispose();
      return out;
   }

   private static Node child(Node n, String name) {
      for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
         if (name.equals(c.getNodeName())) {
            return c;
         }
      }
      return null;
   }

   private static int attr(Node n, String name, int def) {
      NamedNodeMap a = n.getAttributes();
      Node v = a == null ? null : a.getNamedItem(name);
      try {
         return v == null ? def : Integer.parseInt(v.getNodeValue());
      } catch (NumberFormatException e) {
         return def;
      }
   }
}
