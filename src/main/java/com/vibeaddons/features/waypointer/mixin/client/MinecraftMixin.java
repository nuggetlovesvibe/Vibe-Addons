package com.vibeaddons.features.waypointer.mixin.client;

import com.vibeaddons.features.waypointer.WaypointerClient;
import com.vibeaddons.features.waypointer.ClientServices;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/InteractionHand;values()[Lnet/minecraft/world/InteractionHand;"),
            cancellable = true)
    private void waypointer$editBeforeInteraction(CallbackInfo ci) {
        if (!com.vibeaddons.features.waypointer.WaypointsFeature.on()) return;

        ClientServices services = WaypointerClient.services();
        if (services != null && services.repositionMode().handleRightClick((Minecraft) (Object) this)) ci.cancel();
    }
}
