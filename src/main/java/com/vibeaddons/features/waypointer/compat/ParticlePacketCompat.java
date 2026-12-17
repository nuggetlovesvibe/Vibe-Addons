package com.vibeaddons.features.waypointer.compat;

import com.vibeaddons.features.waypointer.crystal.CrystalHollowsParticleHook;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

public final class ParticlePacketCompat {
    private ParticlePacketCompat() {}

    public static void onPacket(ClientboundLevelParticlesPacket packet) {
        CrystalHollowsParticleHook.onParticlePacket(packet.particle().getType(),
                packet.x(), packet.y(), packet.z(), packet.count());
    }
}
