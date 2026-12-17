package com.vibeaddons.features.scoreboard;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.features.cape.CapeLoader;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
//#if MC >= 26.3
//$$ import org.lwjgl.sdl.SDLDialog;
//$$ import org.lwjgl.sdl.SDL_DialogFileCallback;
//$$ import org.lwjgl.sdl.SDL_DialogFileFilter;
//#endif
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The player's own Custom Scoreboard background picture (.png, .jpg or animated .gif). The chosen file is copied into
 * config/vibeaddons/ so it survives the original being moved, then decoded off the render thread and uploaded as
 * one texture per GIF frame.
 */
public final class ScoreboardBackground {
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final int MAX_BYTES = 40 * 1024 * 1024;
   /** Longest side kept after decoding: sharp at the usual GUI scales, without huge GIFs eating video memory. */
   private static final int MAX_SIDE = 320;
   private static final int MAX_FRAMES = 150;
   static final String[] FIT = {"Fill (crop)", "Stretch", "Fit"};

   private static Identifier[] ids = new Identifier[0];
   private static int[] ends = new int[0];
   private static int texW;
   private static int texH;
   /** File name (in the config folder) that is loaded or loading; null = nothing yet. */
   private static String loaded;
   private static volatile boolean loading;
   private static long start = System.currentTimeMillis();

   //#if MC >= 26.3
   //$$ private static SDL_DialogFileCallback dialogCallback;
   //$$ private static SDL_DialogFileFilter.Buffer dialogFilters;
   //#endif
   private static ByteBuffer filterName;
   private static ByteBuffer filterPattern;

   private ScoreboardBackground() {
   }

   /** True when a picture is ready to draw. */
   static boolean ready() {
      ensureLoaded();
      return ids.length > 0;
   }

   static String status() {
      String f = CustomScoreboard.Config.get().bgImage;
      if (loading) {
         return "Loading...";
      }
      if (f == null || f.isBlank()) {
         return "Choose file";
      }
      return ids.length > 1 ? "GIF, " + ids.length + " frames" : ids.length == 1 ? "Picture set" : "Choose file";
   }

   /** Loads the saved picture the first time it is needed (or after it changed). */
   private static void ensureLoaded() {
      String f = CustomScoreboard.Config.get().bgImage;
      if (f == null || f.isBlank() || f.equals(loaded) || loading) {
         return;
      }
      loaded = f;
      Path p = FeatureConfig.dir().resolve(f);
      loading = true;
      Thread t = new Thread(() -> load(p, false), "Vibe Addons scoreboard picture");
      t.setDaemon(true);
      t.start();
   }

   /** Opens the system file picker; the chosen picture becomes the background. */
   static void choose() {
      //#if MC >= 26.3
      //$$ Minecraft mc = Minecraft.getInstance();
      //$$ try {
         //$$ freeDialog();
         //$$ filterName = MemoryUtil.memUTF8("Pictures (png, jpg, gif)");
         //$$ filterPattern = MemoryUtil.memUTF8("png;jpg;jpeg;gif");
         //$$ dialogFilters = SDL_DialogFileFilter.calloc(1);
         //$$ dialogFilters.get(0).set(filterName, filterPattern);
         //$$ dialogCallback = SDL_DialogFileCallback.create((userdata, filelist, filter) -> {
            //$$ String path = null;
            //$$ boolean failed = filelist == 0L;
            //$$ if (!failed) {
               //$$ long first = MemoryUtil.memGetAddress(filelist);
               //$$ if (first != 0L) {
                  //$$ path = MemoryUtil.memUTF8(first);
               //$$ }
            //$$ }
            //$$ String chosen = path;
            //$$ // SDL may call this from its own thread: do the rest on the game thread.
            //$$ mc.execute(() -> {
               //$$ freeDialog();
               //$$ if (failed) {
                  //$$ Chat.mod("§cCouldn't open the file picker. Paste the picture's file path in Custom Scoreboard settings instead.");
               //$$ } else if (chosen != null) {
                  //$$ importFile(chosen);
               //$$ }
            //$$ });
         //$$ });
         //$$ SDLDialog.SDL_ShowOpenFileDialog(dialogCallback, 0L, mc.getWindow().handle(), dialogFilters, (CharSequence)null, false);
      //$$ } catch (Throwable e) {
         //$$ LOG.warn("Scoreboard picture: file picker failed", e);
         //$$ freeDialog();
         //$$ Chat.mod("§cCouldn't open the file picker. Paste the picture's file path in Custom Scoreboard settings instead.");
      //$$ }
   
      //#else
      Minecraft mc = Minecraft.getInstance();
      // 26.2 has no SDL: use LWJGL's tinyfd file dialog on its own thread (it blocks until closed).
      Thread th = new Thread(() -> {
         String chosen = null;
         boolean failed = false;
         try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
            org.lwjgl.PointerBuffer pats = stack.mallocPointer(4);
            pats.put(stack.UTF8("*.png")).put(stack.UTF8("*.jpg")).put(stack.UTF8("*.jpeg")).put(stack.UTF8("*.gif")).flip();
            chosen = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog("Scoreboard picture", "", pats, "Pictures (png, jpg, gif)", false);
         } catch (Throwable e) {
            LOG.warn("Scoreboard picture: file picker failed", e);
            failed = true;
         }
         String path = chosen;
         boolean bad = failed;
         mc.execute(() -> {
            if (bad) {
               Chat.mod("§cCouldn't open the file picker. Paste the picture's file path in Custom Scoreboard settings instead.");
            } else if (path != null) {
               importFile(path);
            }
         });
      }, "Vibe Addons file picker");
      th.setDaemon(true);
      th.start();
      //#endif
   }

   private static void freeDialog() {
      //#if MC >= 26.3
      //$$ if (dialogCallback != null) {
         //$$ dialogCallback.free();
         //$$ dialogCallback = null;
      //$$ }
      //$$ if (dialogFilters != null) {
         //$$ dialogFilters.free();
         //$$ dialogFilters = null;
      //$$ }
      //$$ if (filterName != null) {
         //$$ MemoryUtil.memFree(filterName);
         //$$ filterName = null;
      //$$ }
      //$$ if (filterPattern != null) {
         //$$ MemoryUtil.memFree(filterPattern);
         //$$ filterPattern = null;
      //$$ }
   
      //#endif
   }

   /** Copies a picture file into the config folder and loads it. Path may be typed or pasted (quotes allowed). */
   static void importFile(String raw) {
      if (raw == null) {
         return;
      }
      String s = raw.trim();
      if (s.length() >= 2 && (s.startsWith("\"") && s.endsWith("\"") || s.startsWith("'") && s.endsWith("'"))) {
         s = s.substring(1, s.length() - 1);
      }
      if (s.isEmpty()) {
         return;
      }
      Path src;
      try {
         src = Path.of(s);
      } catch (Exception e) {
         Chat.mod("§cThat isn't a valid file path.");
         return;
      }
      loading = true;
      Thread t = new Thread(() -> load(src, true), "Vibe Addons scoreboard picture");
      t.setDaemon(true);
      t.start();
   }

   /** Reads, decodes and (on the game thread) uploads. copy = save it into the config folder as the new picture. */
   private static void load(Path src, boolean copy) {
      try {
         if (!Files.isRegularFile(src)) {
            throw new Exception("file not found");
         }
         if (Files.size(src) > MAX_BYTES) {
            throw new Exception("file is over 40 MB");
         }
         byte[] data = Files.readAllBytes(src);
         CapeLoader.Decoded d = CapeLoader.decode(data, MAX_SIDE, MAX_FRAMES);
         String name = null;
         if (copy) {
            String ext = data.length > 3 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F' ? "gif" : extOf(src);
            name = "scoreboard-background-" + System.currentTimeMillis() + "." + ext;
            Path dir = FeatureConfig.dir();
            Files.createDirectories(dir);
            Files.write(dir.resolve(name), data);
         }
         String newName = name;
         Minecraft.getInstance().execute(() -> {
            upload(d);
            loading = false;
            if (newName != null) {
               CustomScoreboard.Config c = CustomScoreboard.Config.get();
               String old = c.bgImage;
               c.bgImage = newName;
               c.bgMode = 1;
               c.save();
               loaded = newName;
               deleteOld(old, newName);
               Chat.mod("§aScoreboard background set" + (d.frames().size() > 1 ? " (animated, " + d.frames().size() + " frames)." : "."));
            }
         });
      } catch (Throwable e) {
         LOG.warn("Scoreboard picture: couldn't load {}", src, e);
         String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
         Minecraft.getInstance().execute(() -> {
            loading = false;
            Chat.mod("§cCouldn't use that picture: " + why);
         });
      }
   }

   private static String extOf(Path p) {
      String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
      int dot = n.lastIndexOf('.');
      String e = dot < 0 ? "png" : n.substring(dot + 1);
      return e.matches("[a-z0-9]{1,5}") ? e : "png";
   }

   private static void deleteOld(String old, String keep) {
      if (old == null || old.isBlank() || old.equals(keep) || !old.startsWith("scoreboard-background")) {
         return;
      }
      try {
         Files.deleteIfExists(FeatureConfig.dir().resolve(old));
      } catch (Exception ignored) {
      }
   }

   /** Removes the picture (back to the plain colour panel). */
   static void clear() {
      CustomScoreboard.Config c = CustomScoreboard.Config.get();
      String old = c.bgImage;
      c.bgImage = "";
      c.bgMode = 0;
      c.save();
      releaseTextures();
      loaded = null;
      deleteOld(old, "");
   }

   private static void releaseTextures() {
      TextureManager tm = Minecraft.getInstance().getTextureManager();
      for (Identifier id : ids) {
         tm.release(id);
      }
      ids = new Identifier[0];
      ends = new int[0];
   }

   private static void upload(CapeLoader.Decoded d) {
      releaseTextures();
      TextureManager tm = Minecraft.getInstance().getTextureManager();
      String tag = Long.toHexString(System.nanoTime());
      Identifier[] out = new Identifier[d.frames().size()];
      int[] e = new int[out.length];
      int total = 0;
      for (int i = 0; i < out.length; i++) {
         DynamicTexture tex = new DynamicTexture(() -> "vibeaddons scoreboard picture", d.w(), d.h(), false);
         NativeImage n = tex.getPixels();
         int[] px = d.frames().get(i);
         for (int y = 0; y < d.h(); y++) {
            for (int x = 0; x < d.w(); x++) {
               int c = px[y * d.w() + x];
               n.setPixelABGR(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16) & 0xFF);
            }
         }
         tex.upload();
         out[i] = VibeAddons.id("scoreboard_bg/" + tag + "/" + i);
         tm.register(out[i], tex);
         total += Math.max(20, d.delays().get(i));
         e[i] = total;
      }
      texW = d.w();
      texH = d.h();
      ends = e;
      ids = out;
      start = System.currentTimeMillis();
   }

   private static Identifier frame() {
      if (ids.length == 1) {
         return ids[0];
      }
      int total = ends[ends.length - 1];
      long t = (System.currentTimeMillis() - start) % Math.max(1, total);
      for (int i = 0; i < ends.length; i++) {
         if (t < ends[i]) {
            return ids[i];
         }
      }
      return ids[ids.length - 1];
   }

   /** Draws the picture into 0,0..w,h using the chosen fit; alpha 0-255. */
   static void draw(GuiGraphicsExtractor g, int w, int h, int fit, int alpha) {
      if (ids.length == 0 || w <= 0 || h <= 0 || alpha <= 0) {
         return;
      }
      int color = Math.min(255, alpha) << 24 | 0xFFFFFF;
      Identifier id = frame();
      switch (fit) {
         case 1 -> g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0.0F, 0.0F, w, h, texW, texH, texW, texH, color);
         case 2 -> {
            float s = Math.min((float)w / texW, (float)h / texH);
            int dw = Math.max(1, Math.round(texW * s));
            int dh = Math.max(1, Math.round(texH * s));
            g.blit(RenderPipelines.GUI_TEXTURED, id, (w - dw) / 2, (h - dh) / 2, 0.0F, 0.0F, dw, dh, texW, texH, texW, texH, color);
         }
         default -> {
            // Cover the box, cropping the overflow equally on both sides.
            float boxAspect = (float)w / h;
            float texAspect = (float)texW / texH;
            float u = 0.0F;
            float v = 0.0F;
            int rw = texW;
            int rh = texH;
            if (texAspect > boxAspect) {
               rw = Math.max(1, Math.round(texH * boxAspect));
               u = (texW - rw) / 2.0F;
            } else {
               rh = Math.max(1, Math.round(texW / boxAspect));
               v = (texH - rh) / 2.0F;
            }
            g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, u, v, w, h, rw, rh, texW, texH, color);
         }
      }
   }
}
