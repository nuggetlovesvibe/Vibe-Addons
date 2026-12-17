package com.vibeaddons.features.waypointer;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Waypoints and routes: a port of Waypointer by Babbur (GPL-3.0, see LICENSE-GPL-3.0.txt). Route editor, per-zone
 * routes, mineshaft, dungeon and Crystal Hollows helpers, and import / export for every other waypoint mod.
 */
public final class WaypointsFeature extends Feature {
   public static final WaypointsFeature INSTANCE = new WaypointsFeature();
   private static WaypointerClient client;

   private WaypointsFeature() {
      super("waypoints", "Waypoints", "Routes and waypoints: route editor, import from Skytils, Skyblocker, Odin, ColeWeight, Soopy and more, export to Odin and others", Category.VISUAL, false);
   }

   /** Waypointer code checks this before drawing or reacting to keys. */
   public static boolean on() {
      return INSTANCE.isEnabled();
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFF7CF0B0;
   }

   @Override
   public void init() {
      new Waypointer().onInitialize();
      client = new WaypointerClient();
      client.onInitializeClient();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return client == null ? null : client.openGuiScreen(parent);
   }
}
