package com.vibeaddons.mixin.core;

import com.vibeaddons.core.util.NameMemo;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Room on each entity for the plain text of its name (see {@link NameMemo}). */
@Mixin(Entity.class)
public class EntityNameMemoMixin implements NameMemo.Holder {
   @Unique
   private NameMemo vibe$memo;

   @Override
   public NameMemo vibe$nameMemo() {
      return this.vibe$memo;
   }

   @Override
   public void vibe$nameMemo(NameMemo memo) {
      this.vibe$memo = memo;
   }
}
