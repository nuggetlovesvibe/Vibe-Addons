package com.vibeaddons.features.autoclosechest;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.PacketHooks;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.MenuType;

/**
 * Auto Close Chest: secret chests in dungeons close the moment they open (the secret still counts). The menu never
 * flashes on screen. Port of quoi!'s Auto Close Chest (jcnlk), GPL-3.0: see LICENSE-GPL-3.0.txt.
 */
public final class AutoCloseChest extends Feature {
   public static final AutoCloseChest INSTANCE = new AutoCloseChest();
   private static final Set<String> TITLES = Set.of("Chest", "Large Chest", "Trapped Chest");
   private static final Set<MenuType<?>> TYPES = Set.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3,
      MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);

   private AutoCloseChest() {
      super("autoclosechest", "Auto Close Chest", "Closes dungeon secret chests as soon as they open", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFC8A165;
   }

   @Override
   public void init() {
      PacketHooks.register(packet -> {
         if (!(packet instanceof ClientboundOpenScreenPacket p) || !this.isEnabled() || !Dungeon.inClear()) {
            return false;
         }
         if (!TYPES.contains(p.getType()) || !TITLES.contains(p.getTitle().getString().trim())) {
            return false;
         }
         var conn = Minecraft.getInstance().getConnection();
         if (conn == null) {
            return false;
         }
         conn.send(new ServerboundContainerClosePacket(p.getContainerId()));
         return true;
      });
   }
}
