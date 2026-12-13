package com.vibeaddons.mixin.packdisabler;

import com.vibeaddons.features.packdisabler.PackDisabler;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Pack Disabler: mounts the saved SkyBlock pack under every other pack. */
@Mixin(Minecraft.class)
public abstract class PackRepositorySourceMixin {
   @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/server/packs/repository/PackRepository;<init>([Lnet/minecraft/server/packs/repository/RepositorySource;)V"), index = 0, require = 0)
   private RepositorySource[] vibeaddons$addSkyblockPack(RepositorySource[] sources) {
      RepositorySource[] out = Arrays.copyOf(sources, sources.length + 1);
      out[sources.length] = PackDisabler.SOURCE;
      return out;
   }
}
