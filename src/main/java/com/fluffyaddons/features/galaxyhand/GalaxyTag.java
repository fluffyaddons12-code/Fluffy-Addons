package com.fluffyaddons.features.galaxyhand;

public final class GalaxyTag {
   private GalaxyTag() {
   }

   public static int tag(int packedLight) {
      return packedLight & -16 | 3;
   }

   /** Whole-body tag: same shader, but uses the body outline setting. */
   public static int tagBody(int packedLight) {
      return packedLight & -16 | 2;
   }

   public static boolean tagged(int packedLight) {
      return (packedLight & 2) != 0;
   }

   public static int untag(int packedLight) {
      return packedLight & -16;
   }

   /** Light for a cape: galaxy removed unless "Effect on cape" is on. */
   public static int cape(int packedLight) {
      return GalaxySettings.get().galaxyCape ? packedLight : untag(packedLight);
   }
}
