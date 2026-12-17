package com.vibeaddons.features.profileviewer;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * SkyBlock item models from the loaded resource packs (Hypixel's server pack names its item definitions after the
 * SkyBlock id). Giving viewer items that model makes them look like they do in game with the pack on; with the Pack
 * Disabler on, its model hook turns them back into the classic look, same as real items.
 */
public final class PvModels {
   private static Map<String, Identifier> index;
   private static Object builtFor;

   private PvModels() {
   }

   public static Identifier find(String sbId) {
      if (sbId == null || sbId.isEmpty()) {
         return null;
      }
      var rm = Minecraft.getInstance().getResourceManager();
      String packs = rm.listPacks().map(net.minecraft.server.packs.PackResources::packId).collect(java.util.stream.Collectors.joining(","));
      if (index == null || !packs.equals(builtFor)) {
         Map<String, Identifier> m = new HashMap<>();
         try {
            rm.listResources("items", id -> id.getPath().endsWith(".json")).keySet().forEach(file -> {
               if ("minecraft".equals(file.getNamespace())) {
                  return;
               }
               String p = file.getPath().substring("items/".length(), file.getPath().length() - 5);
               Identifier model = Identifier.fromNamespaceAndPath(file.getNamespace(), p);
               m.putIfAbsent(p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT), model);
            });
         } catch (Exception ignored) {
         }
         index = m;
         builtFor = packs;
      }
      String k = sbId.toLowerCase(Locale.ROOT);
      Identifier id = index.get(k);
      if (id == null) {
         id = index.get(k.replace(':', '_').replace('-', '_'));
      }
      return id;
   }
}
