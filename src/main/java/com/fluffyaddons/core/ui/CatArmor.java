package com.fluffyaddons.core.ui;

import com.fluffyaddons.FluffyAddons;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Slimmer armor with 3D cat ears on the helmets, while a resource pack that asks for it is on (Fluffy Pack marks itself
 * with a file). The shapes are built once when resources load, so nothing runs per frame.
 */
public final class CatArmor {
   /** How far armor stands off the body. The skin's hat layer sits at 0.5 and its pants at 0.25, so these stay above. */
   private static final float GROW = 0.65F;
   private static final CubeDeformation OUTER = new CubeDeformation(GROW);
   private static final CubeDeformation INNER = new CubeDeformation(0.38F);
   private static volatile boolean on;

   private CatArmor() {
   }

   /** Read before the game builds its models, which happens on every resource reload. */
   public static void reload(ResourceManager manager) {
      on = manager.getResource(FluffyAddons.id("cat_armor.txt")).isPresent();
   }

   public static CubeDeformation outer(CubeDeformation vanilla) {
      return on ? OUTER : vanilla;
   }

   public static CubeDeformation inner(CubeDeformation vanilla) {
      return on ? INNER : vanilla;
   }

   /** Two triangular ears on a helmet. Their texture sits in a corner of the armor sheet that no other part uses. */
   public static void addEars(MeshDefinition helmet) {
      if (!on) {
         return;
      }
      PartDefinition head = helmet.getRoot().getChild("head");
      // Zombie villagers have a taller head than everyone else.
      float top = head.bake(64, 32).getRandomCube(RandomSource.create(0)).minY - GROW;
      ear(head, "right_cat_ear", -1, top);
      ear(head, "left_cat_ear", 1, top);
   }

   /** A square plate standing on its corner and sunk halfway into the helmet, so only a triangle shows. */
   private static void ear(PartDefinition head, String name, int side, float top) {
      head.addOrReplaceChild(name, CubeListBuilder.create(),
            new PartPose(side * 2.7F, top + 0.1F, -2.2F, 0, 0, side * 0.14F, 0.64F, 1.12F, 0.8F))
         .addOrReplaceChild("plate", CubeListBuilder.create().texOffs(24, 0).addBox(-2, -2, -1, 4, 4, 2),
            PartPose.rotation(0, 0, Mth.HALF_PI / 2));
   }
}
