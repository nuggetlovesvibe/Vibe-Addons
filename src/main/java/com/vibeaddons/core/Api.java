package com.vibeaddons.core;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Address of the Vibe Addons server (license keys, name keys, custom names and shared cosmetics).
 * A server.txt file in the config folder overrides it, e.g. for testing a second server.
 */
public final class Api {
   public static final String DEFAULT = "https://vibe-addons.vibe-addons-server.workers.dev";
   private static String base;

   private Api() {
   }

   public static String base() {
      if (base == null) {
         String b = DEFAULT;
         try {
            Path f = FeatureConfig.dir().resolve("server.txt");
            if (Files.exists(f)) {
               String s = Files.readString(f).trim();
               if (s.startsWith("https://") || s.startsWith("http://localhost") || s.startsWith("http://127.0.0.1")) {
                  b = s;
               }
            }
         } catch (Exception ignored) {
         }
         base = b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
      }
      return base;
   }

   /** Full URL of an API path such as "/v1/names". */
   public static URI uri(String path) {
      return URI.create(base() + path);
   }
}
