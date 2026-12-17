package com.vibeaddons.features.tunnelmaps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class TunnelMapsConfig {
   // On/off is the feature toggle (FeatureConfig), not stored here.
   public boolean showLandmarks = true;
   public boolean autoCommission = false;
   public boolean travelScroll = false;
   public boolean leftClickPigeon = true;
   public boolean dynamicPathColor = true;
   public int pathColor = -16711936;
   public float textSize = 1.0F;
   public float pathWidth = 4.0F;
   public boolean distanceFirst = false;
   public boolean compactGemstone = false;
   public boolean excludeFairy = false;
   public int listX = 20;
   public int listY = 20;
   public float listScale = 1.0F;
   /** Show a one-line note in the inventory when the module is on but you aren't in the Glacite Tunnels. */
   public boolean areaHint = true;
   public static final String[] PATH_COLOR_NAMES = new String[]{"Green", "Aqua", "Yellow", "Red", "Light Purple", "White", "Gold", "Blue"};
   public static final int[] PATH_COLORS = new int[]{-11141291, -11141121, -171, -43691, -43521, -1, -22016, -11184641};
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static TunnelMapsConfig instance;

   public static TunnelMapsConfig get() {
      if (instance == null) {
         instance = load();
      }

      return instance;
   }

   private static Path file() {
      return com.vibeaddons.core.ConfigFolder.dir().resolve("tunnelmaps.json");
   }

   /** Settings file of the standalone Tunnel Maps mod, imported on first launch. */
   private static Path legacyFile() {
      return FabricLoader.getInstance().getConfigDir().resolve("tunnelmaps.json");
   }

   private static TunnelMapsConfig load() {
      try {
         Path f = Files.exists(file()) ? file() : legacyFile();
         if (Files.exists(f)) {
            TunnelMapsConfig c = GSON.fromJson(Files.readString(f), TunnelMapsConfig.class);
            if (c != null) {
               return c;
            }
         }
      } catch (Exception var1) {
      }

      return new TunnelMapsConfig();
   }

   public void save() {
      this.textSize = Math.max(0.5F, Math.min(2.5F, this.textSize));
      this.pathWidth = Math.max(1.0F, Math.min(15.0F, this.pathWidth));
      this.listScale = Math.max(0.5F, Math.min(3.0F, this.listScale));

      try {
         Files.createDirectories(file().getParent());
         com.vibeaddons.core.util.SafeFiles.writeString(file(), GSON.toJson(this));
      } catch (Exception var2) {
      }
   }
}
