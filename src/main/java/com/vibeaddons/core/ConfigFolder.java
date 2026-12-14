package com.vibeaddons.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Shareable settings folder: .minecraft/vibeaddons-config. Every setting file lives here and is
 * rewritten whenever a setting changes, so the folder can be copied to another player or
 * Minecraft instance. Caches, downloads and the license key stay in config/vibeaddons.
 * Presets live in profiles/&lt;name&gt;; loading one is staged in .pending and applied on next launch.
 */
public final class ConfigFolder {
   public static final String NAME = "vibeaddons-config";
   private static final String MIGRATED = ".migrated";
   private static final String PENDING = ".pending";
   private static Path dir;

   private ConfigFolder() {
   }

   public static synchronized Path dir() {
      if (dir == null) {
         dir = FabricLoader.getInstance().getGameDir().resolve(NAME);
         try {
            Files.createDirectories(dir);
            applyPending();
            migrate();
         } catch (Exception ignored) {
         }
      }
      return dir;
   }

   public static Path profiles() {
      return dir().resolve("profiles");
   }

   /** One-time copy of settings from config/vibeaddons (where they lived before 1.33.16). */
   private static void migrate() throws IOException {
      Path marker = dir.resolve(MIGRATED);
      if (Files.exists(marker)) {
         return;
      }
      Path old = FeatureConfig.dir();
      for (Path f : jsonFiles(old)) {
         String n = f.getFileName().toString();
         if (isSetting(n) && !Files.exists(dir.resolve(n))) {
            Files.copy(f, dir.resolve(n));
         }
      }
      Files.writeString(marker, "Settings were copied here from config/vibeaddons. Delete this file to copy them again.\n");
   }

   /** Settings files, not caches or the (private) license key. */
   private static boolean isSetting(String name) {
      return name.endsWith(".json") && !name.contains("cache") && !name.equals("license.json") && !name.equals("skyblock-items.json");
   }

   private static void applyPending() throws IOException {
      Path p = dir.resolve(PENDING);
      if (!Files.isDirectory(p)) {
         return;
      }
      for (Path f : jsonFiles(p)) {
         Files.copy(f, dir.resolve(f.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
         Files.delete(f);
      }
      try (Stream<Path> s = Files.list(p)) {
         for (Path f : s.toList()) {
            Files.deleteIfExists(f);
         }
      }
      Files.deleteIfExists(p);
   }

   private static List<Path> jsonFiles(Path d) throws IOException {
      if (!Files.isDirectory(d)) {
         return List.of();
      }
      try (Stream<Path> s = Files.list(d)) {
         return new ArrayList<>(s.filter(f -> Files.isRegularFile(f) && isSetting(f.getFileName().toString())).toList());
      }
   }

   /** Letters, digits, - and _ only, so a name can't escape the profiles folder. */
   public static String cleanName(String name) {
      String n = name.trim().replaceAll("[^A-Za-z0-9_-]", "_");
      return n.isEmpty() || n.length() > 32 ? null : n;
   }

   /** Copies the current settings into profiles/&lt;name&gt;. Returns the file count. */
   public static int saveProfile(String name) throws IOException {
      Path target = profiles().resolve(name);
      Files.createDirectories(target);
      int n = 0;
      for (Path f : jsonFiles(dir())) {
         Files.copy(f, target.resolve(f.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
         n++;
      }
      return n;
   }

   /** Stages profiles/&lt;name&gt; to replace the settings on next launch. Returns the file count, or -1 if missing. */
   public static int loadProfile(String name) throws IOException {
      Path src = profiles().resolve(name);
      if (!Files.isDirectory(src)) {
         return -1;
      }
      Path p = dir().resolve(PENDING);
      Files.createDirectories(p);
      int n = 0;
      for (Path f : jsonFiles(src)) {
         Files.copy(f, p.resolve(f.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
         n++;
      }
      return n;
   }

   public static List<String> profileNames() {
      Path p = profiles();
      if (!Files.isDirectory(p)) {
         return List.of();
      }
      try (Stream<Path> s = Files.list(p)) {
         return s.filter(Files::isDirectory).map(f -> f.getFileName().toString()).sorted().toList();
      } catch (IOException e) {
         return List.of();
      }
   }
}
