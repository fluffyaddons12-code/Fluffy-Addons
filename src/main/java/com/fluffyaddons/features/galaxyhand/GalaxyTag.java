package com.fluffyaddons.features.galaxyhand;

public final class GalaxyTag {
   private GalaxyTag() {
   }

   /** Lowest bit of the sky light, which the game leaves empty like those of the block light: held items' own look. */
   private static final int ITEM = 1 << 16;
   private static final int CLEAR = ~(15 | ITEM);

   /** Your own first-person hand: the outline and its glow are drawn around it afterwards, see {@link HandGlow}. */
   public static int tagHand(int packedLight, boolean item) {
      return packedLight & CLEAR | (HandGlow.usable() ? 1 : 3) | item(item);
   }

   /** Your held item seen from outside. */
   public static int tag(int packedLight) {
      return packedLight & CLEAR | 3 | item(true);
   }

   private static int item(boolean item) {
      return item && GalaxySettings.get().forItems() != GalaxySettings.get() ? ITEM : 0;
   }

   /** Whole-body tag: same shader, but uses the body outline setting. */
   public static int tagBody(int packedLight) {
      return packedLight & CLEAR | 2;
   }

   public static boolean tagged(int packedLight) {
      return (packedLight & 2) != 0;
   }

   public static int untag(int packedLight) {
      return packedLight & CLEAR;
   }

   /** Light for a cape: galaxy removed unless "Effect on cape" is on. */
   public static int cape(int packedLight) {
      return GalaxySettings.get().galaxyCape ? packedLight : untag(packedLight);
   }
}
