package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class BigHitboxesTest {
   @Test
   void fullSizeLeverIsTheWholeBlock() {
      BigHitboxes.Sized levers = new BigHitboxes.Sized(BigHitboxes::leverBase);
      for (AttachFace face : AttachFace.values()) {
         for (Direction d : Direction.Plane.HORIZONTAL) {
            assertEquals(new AABB(0, 0, 0, 1, 1, 1), levers.get(face, d, 1.0).bounds());
         }
      }
   }

   @Test
   void shapesStayOnTheBlockTheyHangFrom() {
      BigHitboxes.Sized buttons = new BigHitboxes.Sized(s -> BigHitboxes.buttonBase(s, 2.0));
      assertEquals(new AABB(0, 0, 0, 1, 0.125, 1), buttons.get(AttachFace.FLOOR, Direction.NORTH, 1.0).bounds());
      assertEquals(new AABB(0, 0.875, 0, 1, 1, 1), buttons.get(AttachFace.CEILING, Direction.EAST, 1.0).bounds());
      // Facing north means it hangs on the block to the south.
      assertEquals(new AABB(0, 0, 0.875, 1, 1, 1), buttons.get(AttachFace.WALL, Direction.NORTH, 1.0).bounds());
      assertEquals(new AABB(0, 0, 0, 0.125, 1, 1), buttons.get(AttachFace.WALL, Direction.EAST, 1.0).bounds());
      BigHitboxes.Sized levers = new BigHitboxes.Sized(BigHitboxes::leverBase);
      assertEquals(new AABB(0.25, 0, 0.25, 0.75, 0.5, 0.75), levers.get(AttachFace.FLOOR, Direction.NORTH, 0.5).bounds());
      // Moving the slider rebuilds the shape.
      assertEquals(new AABB(0, 0, 0, 1, 1, 1), levers.get(AttachFace.FLOOR, Direction.NORTH, 1.0).bounds());
   }
}
