package com.vibeaddons.core.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin.Kind;
import net.minecraft.client.Minecraft;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.FeatureConfig;

public final class Updater {
   /** Release folder in the repo: holds version.json and the current jar. */
   private static final String RELEASES = "https://github.com/nuggetlovesvibe/Vibe-Addons/releases/download/";
   private static final String BASE = "https://raw.githubusercontent.com/nuggetlovesvibe/Vibe-Addons/main/vibe%20addons/";
   private static volatile Updater.State state = Updater.State.IDLE;
   private static volatile String latestVersion = "";
   private static volatile String latestJar = "";
   private static volatile String message = "";
   private static volatile boolean shutdownHookAdded;
   private static volatile boolean relaunch;
   private static volatile String readyVersion = "";
   private static volatile boolean restartWhenReady;
   private static volatile boolean restartChecking;
   private static volatile Path swapOld;
   private static volatile Path swapPending;
   private static volatile Path swapFinal;
   /** The Windows helper script, extracted before the game closes. Null: use the plain commands instead. */
   private static volatile Path swapScript;

   private Updater() {
   }

   public static Updater.State state() {
      return state;
   }

   public static String latestVersion() {
      return latestVersion;
   }

   public static String message() {
      return message;
   }

   public static String currentVersion() {
      return FabricLoader.getInstance().getModContainer(VibeAddons.MOD_ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
   }

   private static HttpClient client() {
      return com.vibeaddons.core.util.Http.CLIENT;
   }

   /**
    * Reads version.json and stores the newest version and jar name. Returns true if it is newer than this install.
    * The ?t= query makes GitHub's CDN skip its 5-minute cache, so a new release shows up immediately.
    */
   private static boolean fetchLatest() throws Exception {
      HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + "version.json?t=" + System.currentTimeMillis()))
         .timeout(Duration.ofSeconds(15L))
         .header("Cache-Control", "no-cache")
         .GET()
         .build();
      HttpResponse<String> res = client().send(req, BodyHandlers.ofString());
      if (res.statusCode() != 200) {
         throw new IllegalStateException("Update check failed (" + res.statusCode() + ")");
      }
      JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
      String jar = jarFor(o, minecraftVersion());
      if (jar == null) {
         // No build of the newest version for this Minecraft version: nothing to install.
         return false;
      }
      latestVersion = o.get("version").getAsString();
      latestJar = jar;
      return compare(latestVersion, currentVersion()) > 0;
   }

   /** The running Minecraft version, e.g. "26.3" or "26.3.1". */
   static String minecraftVersion() {
      return FabricLoader.getInstance().getModContainer("minecraft").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
   }

   /**
    * Picks the jar built for this Minecraft version. version.json's "builds" maps Minecraft version to jar name
    * ("26.2", "26.3"); a patch release like 26.3.1 uses the 26.3 build. Without "builds" (old format), "jar" is used
    * if its "minecraft" matches. Returns null when there is no matching build.
    */
   static String jarFor(JsonObject o, String mc) {
      String minor = minor(mc);
      if (o.has("builds") && o.get("builds").isJsonObject()) {
         JsonObject b = o.getAsJsonObject("builds");
         if (b.has(mc)) {
            return b.get(mc).getAsString();
         }
         for (String k : b.keySet()) {
            if (minor(k).equals(minor)) {
               return b.get(k).getAsString();
            }
         }
         return null;
      }
      if (o.has("minecraft") && !minor(o.get("minecraft").getAsString()).equals(minor)) {
         return null;
      }
      return o.get("jar").getAsString();
   }

   private static String minor(String v) {
      String[] p = v.split("\\.");
      return p.length >= 2 ? p[0] + "." + p[1] : v;
   }

   private static volatile boolean checking;

   /**
    * Checks for a newer version. Any older version is offered the newest one, however many releases behind it is.
    * While an update is already offered, re-checks keep it offered and just refresh which version that is.
    */
   public static void checkAsync() {
      if (checking || state == State.DOWNLOADING || state == State.READY) {
         return;
      }
      checking = true;
      boolean offered = state == State.AVAILABLE;
      if (!offered) {
         state = State.CHECKING;
      }
      Thread th = new Thread(() -> {
         try {
            boolean newer = fetchLatest();
            if (state != State.DOWNLOADING && state != State.READY) {
               state = newer ? State.AVAILABLE : State.UP_TO_DATE;
            }
         } catch (Throwable t) {
            if (!offered && state == State.CHECKING) {
               state = State.FAILED;
               message = "Update check failed";
            }
         } finally {
            checking = false;
         }
      }, "Vibe Addons update check");
      th.setDaemon(true);
      th.start();
   }

   static int compare(String a, String b) {
      String[] x = a.split("[.+-]");
      String[] y = b.split("[.+-]");

      for (int i = 0; i < Math.max(x.length, y.length); i++) {
         int p = i < x.length ? num(x[i]) : 0;
         int q = i < y.length ? num(y[i]) : 0;
         if (p != q) {
            return Integer.compare(p, q);
         }
      }

      return 0;
   }

   private static int num(String s) {
      try {
         return Integer.parseInt(s.replaceAll("\\D", ""));
      } catch (Exception var2) {
         return 0;
      }
   }

   static Path installedJar() {
      ModContainer c = FabricLoader.getInstance().getModContainer(VibeAddons.MOD_ID).orElse(null);
      if (c != null && c.getOrigin().getKind() == Kind.PATH) {
         List<Path> paths = c.getOrigin().getPaths();
         if (paths.isEmpty()) {
            return null;
         } else {
            Path p = paths.get(0);
            return Files.isRegularFile(p) && p.toString().endsWith(".jar") ? p : null;
         }
      } else {
         return null;
      }
   }

   public static void downloadAndInstallAsync() {
      if (state == Updater.State.AVAILABLE) {
         state = Updater.State.DOWNLOADING;
         Thread th = new Thread(
            () -> {
               try {
                  Path oldJar = installedJar();
                  if (oldJar == null) {
                     throw new IllegalStateException("Can't find the installed jar");
                  }

                  // Re-read version.json first: the jar seen at the last check may have been replaced by a newer release.
                  if (!fetchLatest()) {
                     state = State.UP_TO_DATE;
                     return;
                  }

                  Path dir = oldJar.getParent();
                  String fileName = Path.of(latestJar).getFileName().toString();
                  Path finalJar = dir.resolve(fileName);
                  Path tmp = dir.resolve(fileName + ".download");
                  // The GitHub release asset never moves; the raw copy in the repo is replaced by every
                  // newer release, so a stale cache or a release in progress makes it 404. Try both, a few times.
                  String[] urls = {
                     RELEASES + "v" + latestVersion + "/Vibe-Addons-" + minecraftVersion() + ".jar",
                     BASE + URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20") + "?t=" + System.currentTimeMillis()
                  };
                  String error = "no response";
                  boolean ok = false;
                  for (int attempt = 0; attempt < 3 && !ok; attempt++) {
                     if (attempt > 0) {
                        Thread.sleep(2000L * attempt);
                     }
                     for (String url : urls) {
                        try {
                           HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2L))
                              .header("Cache-Control", "no-cache").GET().build();
                           HttpResponse<Path> res = client().send(req, BodyHandlers.ofFile(tmp));
                           if (res.statusCode() != 200) {
                              error = "HTTP " + res.statusCode();
                              continue;
                           }
                           verify(tmp);
                           ok = true;
                           break;
                        } catch (Exception e) {
                           error = e.getMessage();
                        }
                     }
                  }
                  if (!ok) {
                     Files.deleteIfExists(tmp);
                     throw new IllegalStateException("Download failed (" + error + ")");
                  }
                  Path pending = dir.resolve(fileName + ".pending");
                  Files.move(tmp, pending, StandardCopyOption.REPLACE_EXISTING);
                  scheduleSwap(oldJar, pending, finalJar);
                  readyVersion = latestVersion;
                  state = Updater.State.READY;
                  message = "Click to restart and finish updating to V" + latestVersion;
                  if (restartWhenReady) {
                     restartWhenReady = false;
                     Minecraft.getInstance().execute(Updater::restartNow);
                  }
               } catch (Throwable var9) {
                  state = Updater.State.FAILED;
                  message = "Update failed: " + var9.getMessage();
               }
            },
            "Vibe Addons updater"
         );
         th.setDaemon(true);
         th.start();
      }
   }

   private static void verify(Path jar) throws Exception {
      try (ZipFile zip = new ZipFile(jar.toFile())) {
         ZipEntry entry = zip.getEntry("fabric.mod.json");
         if (entry == null) {
            throw new IllegalStateException("Downloaded file isn't a mod");
         }

         String json = new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
         if (!VibeAddons.MOD_ID.equals(JsonParser.parseString(json).getAsJsonObject().get("id").getAsString())) {
            throw new IllegalStateException("Downloaded file isn't Vibe Addons");
         }
      }
   }

   private static void scheduleSwap(Path oldJar, Path pending, Path finalJar) {
      swapOld = oldJar;
      swapPending = pending;
      swapFinal = finalJar;
      swapScript = windows() ? extractScript() : null;
      if (!shutdownHookAdded) {
         shutdownHookAdded = true;
         Runtime.getRuntime().addShutdownHook(new Thread(Updater::runSwapHelper, "Vibe Addons update swap"));
      }
   }

   /**
    * Before restarting, checks once more for a newer release than the one downloaded. If one landed meanwhile,
    * downloads that instead and restarts when it is ready, so an outdated version is never installed.
    */
   public static void restartNow() {
      if (state != Updater.State.READY || restartChecking) {
         return;
      }
      restartChecking = true;
      message = "Checking for a newer version...";
      Thread th = new Thread(() -> {
         boolean newer = false;
         try {
            String ready = readyVersion;
            fetchLatest();
            newer = !ready.isEmpty() && compare(latestVersion, ready) > 0;
         } catch (Throwable ignored) {
            // Offline or GitHub down: install what is already downloaded.
         }
         boolean redownload = newer;
         Minecraft.getInstance().execute(() -> {
            restartChecking = false;
            if (redownload) {
               try {
                  if (swapPending != null) {
                     Files.deleteIfExists(swapPending);
                  }
               } catch (Exception ignored) {
               }
               swapPending = null;
               swapOld = null;
               swapFinal = null;
               restartWhenReady = true;
               state = Updater.State.AVAILABLE;
               message = "Newer version V" + latestVersion + " found, downloading...";
               downloadAndInstallAsync();
            } else {
               relaunch = true;
               Minecraft.getInstance().stop();
            }
         });
      }, "Vibe Addons update recheck");
      th.setDaemon(true);
      th.start();
   }

   private static boolean windows() {
      return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
   }

   private static Path extractScript() {
      try (InputStream in = Updater.class.getResourceAsStream("/assets/vibeaddons/update/restart.ps1")) {
         if (in == null) {
            return null;
         }
         Path dir = FeatureConfig.dir().resolve("update");
         Files.createDirectories(dir);
         Path script = dir.resolve("restart.ps1");
         Files.write(script, in.readAllBytes());
         return script.toAbsolutePath();
      } catch (Exception e) {
         return null;
      }
   }

   /** The PowerShell call that swaps the jars and, when {@code again} is set, reopens the instance in Prism. */
   static List<String> scriptCommand(Path script, long gamePid, Path old, Path pending, Path finalJar, String[] again, long launcherPid) {
      List<String> cmd = new ArrayList<>(List.of(
         "powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
         "-File", script.toString(), "-GamePid", Long.toString(gamePid),
         "-Old", old.toString(), "-Pending", pending.toString(), "-Final", finalJar.toString()
      ));
      if (again != null) {
         cmd.addAll(List.of("-Launcher", again[0], "-LauncherPid", Long.toString(launcherPid), "-Instance", again[2]));
      }
      return cmd;
   }

   private static String[] relaunchCommand() {
      try {
         String launcher = ProcessHandle.current().parent().flatMap(p -> p.info().command()).orElse(null);
         if (launcher != null && launcher.toLowerCase(Locale.ROOT).contains("prism")) {
            Path gameDir = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
            Path instanceDir = gameDir.getFileName().toString().endsWith("minecraft") ? gameDir.getParent() : gameDir;
            return new String[]{launcher, "--launch", instanceDir.getFileName().toString()};
         } else {
            return null;
         }
      } catch (Throwable var3) {
         return null;
      }
   }

   private static String q(Object p) {
      return "\"" + p + "\"";
   }

   private static void runSwapHelper() {
      if (swapOld == null || swapPending == null || swapFinal == null) {
         return;
      }
      try {
         String[] again = relaunch ? relaunchCommand() : null;
         Path script = swapScript;
         if (script != null) {
            try {
               long launcherPid = ProcessHandle.current().parent().map(ProcessHandle::pid).orElse(0L);
               new ProcessBuilder(scriptCommand(script, ProcessHandle.current().pid(), swapOld, swapPending, swapFinal, again, launcherPid))
                  .redirectErrorStream(true)
                  .redirectOutput(script.resolveSibling("restart.log").toFile())
                  .start();
               return;
            } catch (Exception ignored) {
               // No PowerShell: the plain commands below still do the swap.
            }
         }
         ProcessBuilder pb;
         if (windows()) {
            String cmd = "ping -n 4 127.0.0.1 >nul & del /f /q " + q(swapOld) + " & move /y " + q(swapPending) + " " + q(swapFinal);
            if (again != null) {
               cmd = cmd + " & start \"\" " + q(again[0]) + " " + again[1] + " " + q(again[2]);
            }

            pb = new ProcessBuilder("cmd", "/c", cmd);
         } else {
            String cmd = "sleep 3; rm -f '" + swapOld + "'; mv -f '" + swapPending + "' '" + swapFinal + "'";
            if (again != null) {
               cmd = cmd + "; nohup '" + again[0] + "' " + again[1] + " '" + again[2] + "' >/dev/null 2>&1 &";
            }

            pb = new ProcessBuilder("sh", "-c", cmd);
         }

         pb.redirectErrorStream(true).redirectOutput(java.lang.ProcessBuilder.Redirect.DISCARD).start();
      } catch (Throwable var4) {
      }
   }

   public static enum State {
      IDLE,
      CHECKING,
      UP_TO_DATE,
      AVAILABLE,
      DOWNLOADING,
      READY,
      FAILED;
   }
}
