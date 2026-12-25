package com.vibeaddons.features.profileviewer;

import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.packdisabler.PackDisabler;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;

/**
 * SkyBlock item models from the loaded resource packs (Hypixel's server pack mostly names its item definitions after the
 * SkyBlock id). Giving viewer items that model makes them look like they do in game with the pack on; with the Pack
 * Disabler on, its model hook turns them back into the classic look, same as real items.
 */
public final class PvModels {
   private static Map<String, Identifier> index = Map.of();
   private static Set<Identifier> known = Set.of();
   private static String builtFor;
   private static int builtTable;
   private static int generation;
   private static long nextCheck;

   private PvModels() {
   }

   /** Goes up when the loaded packs or the classic item table change, so cached stacks know to rebuild. */
   public static int generation() {
      long now = System.currentTimeMillis();
      if (now >= nextCheck) {
         nextCheck = now + 1000L;
         refresh();
      }
      return generation;
   }

   private static void refresh() {
      var rm = Minecraft.getInstance().getResourceManager();
      String packs = rm.listPacks().map(PackResources::packId).collect(Collectors.joining(","));
      int table = PackDisabler.loadedModels();
      if (table != builtTable) {
         builtTable = table;
         generation++;
      }
      if (packs.equals(builtFor)) {
         return;
      }
      Map<String, Identifier> names = new HashMap<>();
      Set<Identifier> all = new HashSet<>();
      try {
         rm.listResources("items", id -> id.getPath().endsWith(".json")).keySet().forEach(file -> {
            if ("minecraft".equals(file.getNamespace())) {
               return;
            }
            String p = file.getPath().substring("items/".length(), file.getPath().length() - 5);
            Identifier model = Identifier.fromNamespaceAndPath(file.getNamespace(), p);
            all.add(model);
            names.putIfAbsent(p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT), model);
         });
      } catch (Exception ignored) {
      }
      index = names;
      known = all;
      builtFor = packs;
      generation++;
   }

   public static Identifier find(String sbId) {
      if (sbId == null || sbId.isEmpty()) {
         return null;
      }
      generation();
      // Many models aren't named after the id (TITANIUM_DRILL_1 is titanium_drill_dr_x355): the item repo knows those.
      ItemRepo.Entry e = ItemRepo.get(sbId);
      if (e != null && e.model != null && known.contains(e.model)) {
         return e.model;
      }
      String k = sbId.toLowerCase(Locale.ROOT);
      Identifier id = index.get(k);
      return id != null ? id : index.get(k.replace(':', '_').replace('-', '_'));
   }
}
