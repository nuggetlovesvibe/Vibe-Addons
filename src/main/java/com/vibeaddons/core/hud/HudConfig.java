package com.vibeaddons.core.hud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;

/** Positions of core on-screen elements, in config/vibeaddons/hud.json. */
public final class HudConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static HudConfig instance;

   /** Message line: offset from its default spot (centred, just above the action bar). */
   public int messageOffsetX = 0;
   public int messageOffsetY = 0;
   public float messageScale = 1.0F;

   private static Path file() {
      return com.vibeaddons.core.ConfigFolder.dir().resolve("hud.json");
   }

   public static HudConfig get() {
      if (instance == null) {
         instance = new HudConfig();
         try {
            if (Files.exists(file())) {
               HudConfig c = GSON.fromJson(Files.readString(file()), HudConfig.class);
               if (c != null) {
                  instance = c;
               }
            }
         } catch (Exception ignored) {
         }
      }
      return instance;
   }

   public void save() {
      this.messageScale = Math.max(0.5F, Math.min(3.0F, this.messageScale));
      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), GSON.toJson(this));
      } catch (Exception ignored) {
      }
   }
}
