package com.vibeaddons.features.renderoptimiser;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;

public final class RenderOptimiserConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static RenderOptimiserConfig instance;

   public boolean disableTextShadow = false;
   public boolean containerTextShadow = false;
   /** 0-100: dark overlay behind inventories and containers. 100 = vanilla. */
   public int containerDim = 100;
   public boolean disableFog = false;
   public boolean fullBright = false;
   public boolean hideFallingBlocks = false;
   public boolean hideLightning = false;
   public boolean hideBlindness = false;
   /** On by default: nobody wants the screen wobble. Only applies while the module is on. */
   public boolean hideNausea = true;
   public boolean hideFire = false;
   public boolean hideParticles = false;
   public boolean hidePotionBubbles = false;
   public boolean hideInventoryEffects = false;
   public boolean hideSoulWeaver = false;
   public boolean hideHealerFairy = false;
   public boolean hideHealerOrbs = false;

   private static Path file() {
      return com.vibeaddons.core.ConfigFolder.dir().resolve("renderoptimiser.json");
   }

   public static RenderOptimiserConfig get() {
      if (instance == null) {
         instance = new RenderOptimiserConfig();
         try {
            if (Files.exists(file())) {
               RenderOptimiserConfig c = GSON.fromJson(Files.readString(file()), RenderOptimiserConfig.class);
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
      this.containerDim = Math.max(0, Math.min(100, this.containerDim));
      try {
         Files.createDirectories(file().getParent());
         com.vibeaddons.core.util.SafeFiles.writeString(file(), GSON.toJson(this));
      } catch (Exception ignored) {
      }
   }
}
