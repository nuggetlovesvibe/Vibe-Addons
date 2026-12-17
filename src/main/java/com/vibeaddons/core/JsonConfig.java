package com.vibeaddons.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

/** Loads and saves a module's settings object as vibeaddons-config/&lt;name&gt;.json (see ConfigFolder). */
public final class JsonConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

   private JsonConfig() {
   }

   private static Path file(String name) {
      return ConfigFolder.dir().resolve(name + ".json");
   }

   public static <T> T load(String name, Class<T> type, Supplier<T> fallback) {
      try {
         Path f = file(name);
         if (Files.exists(f)) {
            T t = GSON.fromJson(Files.readString(f), type);
            if (t != null) {
               return t;
            }
         }
      } catch (Exception ignored) {
      }
      return fallback.get();
   }

   public static void save(String name, Object value) {
      try {
         Files.createDirectories(ConfigFolder.dir());
         com.vibeaddons.core.util.SafeFiles.writeString(file(name), GSON.toJson(value));
      } catch (Exception ignored) {
      }
   }

   /** Copies every public instance field of source into target (used for Reset). */
   public static void assign(Object target, Object source) {
      for (java.lang.reflect.Field f : target.getClass().getFields()) {
         if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || java.lang.reflect.Modifier.isFinal(f.getModifiers())) {
            continue;
         }
         try {
            f.set(target, f.get(source));
         } catch (IllegalAccessException ignored) {
         }
      }
   }
}
