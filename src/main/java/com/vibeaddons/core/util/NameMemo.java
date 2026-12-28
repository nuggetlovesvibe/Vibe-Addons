package com.vibeaddons.core.util;

import net.minecraft.network.chat.Component;

/**
 * What an entity's custom name says, kept on the entity itself. Fights fill the world with hundreds of damage numbers and
 * mob tags that are asked for their text several times on every frame, so this has to be cheaper than a map lookup.
 */
public final class NameMemo {
   /** Implemented by every entity (core.EntityNameMemoMixin). */
   public interface Holder {
      NameMemo vibe$nameMemo();

      void vibe$nameMemo(NameMemo memo);
   }

   final Component name;
   final String plain;
   /** Whether the name is a damage number: 0 = not checked yet, 1 = yes, 2 = no. */
   public byte damage;

   NameMemo(Component name, String plain) {
      this.name = name;
      this.plain = plain;
   }

   /** The name without § codes. */
   public String plain() {
      return this.plain;
   }
}
