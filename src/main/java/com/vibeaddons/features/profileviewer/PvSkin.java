package com.vibeaddons.features.profileviewer;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Another player's skin, resolved the same way player heads are (profile resolver, then the skin manager's lookup),
 * on a stand-in player entity the viewer can draw. The model shows at once with the default skin and switches to
 * the real one as soon as it has downloaded.
 */
final class PvSkin {
   private static final Map<UUID, Supplier<PlayerSkin>> LOOKUPS = new ConcurrentHashMap<>();
   private static final Map<UUID, Boolean> STARTED = new ConcurrentHashMap<>();
   private static RemotePlayer cached;
   private static UUID cachedId;

   private PvSkin() {
   }

   static UUID parse(String s) {
      try {
         String h = s.replace("-", "");
         return UUID.fromString(h.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
      } catch (Exception e) {
         return null;
      }
   }

   private static void start(UUID id) {
      if (STARTED.putIfAbsent(id, true) != null) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      ResolvableProfile.createUnresolved(id).resolveProfile(mc.services().profileResolver()).whenComplete((p, err) -> {
         if (p != null) {
            mc.execute(() -> LOOKUPS.put(id, mc.getSkinManager().createLookup(p, true)));
         } else {
            org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("PV skin: profile lookup failed for {}", id, err);
            STARTED.remove(id);
         }
      });
   }

   /** The real skin once downloaded, else null. */
   static PlayerSkin skin(UUID id) {
      if (id == null) {
         return null;
      }
      start(id);
      Supplier<PlayerSkin> l = LOOKUPS.get(id);
      return l == null ? null : l.get();
   }

   /** The model for this player (default skin until theirs loads), or null outside a world. */
   static RemotePlayer model(UUID id, String name) {
      Minecraft mc = Minecraft.getInstance();
      if (id == null || mc.level == null) {
         return null;
      }
      start(id);
      if (cached == null || !id.equals(cachedId) || cached.level() != mc.level) {
         cached = new RemotePlayer(mc.level, new GameProfile(id, name)) {
            @Override
            public PlayerSkin getSkin() {
               PlayerSkin s = PvSkin.skin(id);
               return s != null ? s : super.getSkin();
            }

            /** Keeps the floating name off the model; the page already shows it. */
            @Override
            public boolean isInvisibleTo(net.minecraft.world.entity.player.Player viewer) {
               return true;
            }
         };
         // Drawing held and worn items needs an entity id; this stand-in never joins the world.
         cached.setId(-1_000_001);
         cachedId = id;
      }
      return cached;
   }
}
