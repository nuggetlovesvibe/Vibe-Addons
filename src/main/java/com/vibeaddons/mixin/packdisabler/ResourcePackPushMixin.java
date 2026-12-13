package com.vibeaddons.mixin.packdisabler;

import com.vibeaddons.features.packdisabler.PackDisabler;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pack Disabler: tells Hypixel the SkyBlock pack loaded without loading it. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ResourcePackPushMixin {
   @Shadow
   @Final
   protected Connection connection;

   @Inject(method = "handleResourcePackPush", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
      shift = At.Shift.AFTER), cancellable = true, require = 0)
   private void vibeaddons$skipSkyblockPack(ClientboundResourcePackPushPacket packet, CallbackInfo ci) {
      if (PackDisabler.onPush(packet, this.connection)) {
         ci.cancel();
      }
   }
}
