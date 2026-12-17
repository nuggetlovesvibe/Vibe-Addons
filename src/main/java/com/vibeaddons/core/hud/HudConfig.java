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

   /** Edit GUI category panels by category name: position and whether it's hidden. */
   /** Version of the default panel layout last applied. */
   public int panelLayout = 0;
   public java.util.Map<String, Panel> editorPanels = new java.util.HashMap<>();

   public static final class Panel {
      public int x = -1;
      public int y = -1;
      public boolean hidden;
   }

   /** Elements hidden from the Edit GUI view only (module id, or "el:" + element name for core elements). */
   public java.util.Set<String> editorHidden = new java.util.HashSet<>();

   public boolean editorHidden(String key) {
      return this.editorHidden != null && this.editorHidden.contains(key);
   }

   public void toggleEditorHidden(String key) {
      if (this.editorHidden == null) {
         this.editorHidden = new java.util.HashSet<>();
      }
      if (!this.editorHidden.remove(key)) {
         this.editorHidden.add(key);
      }
   }

   public Panel panel(String id) {
      if (this.editorPanels == null) {
         this.editorPanels = new java.util.HashMap<>();
      }
      return this.editorPanels.computeIfAbsent(id, k -> new Panel());
   }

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
         com.vibeaddons.core.util.SafeFiles.writeString(file(), GSON.toJson(this));
      } catch (Exception ignored) {
      }
   }
}
