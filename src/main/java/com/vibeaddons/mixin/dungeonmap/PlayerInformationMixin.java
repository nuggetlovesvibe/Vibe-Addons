package com.vibeaddons.mixin.dungeonmap;

import com.vibeaddons.features.dungeons.DungeonMap;
import net.minecraft.client.Options;
import net.minecraft.server.level.ClientInformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cheater map: reports a view distance of at least 16 chunks in dungeons, so the server sends every room up front. */
@Mixin(Options.class)
public class PlayerInformationMixin {
   private static final int DUNGEON_VIEW_DISTANCE = 16;

   @Inject(method = "buildPlayerInformation", at = @At("RETURN"), cancellable = true, require = 0)
   private void vibeaddons$widerDungeonView(CallbackInfoReturnable<ClientInformation> cir) {
      ClientInformation i = cir.getReturnValue();
      if (i == null || i.viewDistance() >= DUNGEON_VIEW_DISTANCE || !DungeonMap.wantFarChunks()) {
         return;
      }
      cir.setReturnValue(new ClientInformation(i.language(), DUNGEON_VIEW_DISTANCE, i.chatVisibility(), i.chatColors(),
         i.modelCustomisation(), i.mainHand(), i.textFilteringEnabled(), i.allowsListing(), i.particleStatus()));
   }
}
