package com.vibeaddons.features.galaxyhand;

public final class GalaxyTag {
   private GalaxyTag() {
   }

   public static int tag(int packedLight) {
      return packedLight & -16 | 3;
   }

   /** Held item: may have its own design and colour. Light that isn't tagged stays as it is. */
   public static int item(int packedLight) {
      return (packedLight & 15) == 0 ? packedLight : packedLight & -16 | 1;
   }

   /** Whole-body tag: same shader, but uses the body outline setting. */
   public static int tagBody(int packedLight) {
      return packedLight & -16 | 2;
   }

   public static int untag(int packedLight) {
      return packedLight & -16;
   }

   /** Light for a cape: galaxy removed unless "Galaxy on cape" is on. */
   public static int cape(int packedLight) {
      return GalaxySettings.get().galaxyCape ? packedLight : untag(packedLight);
   }
}
