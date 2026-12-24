package com.fluffyaddons.core.ui;

import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Your own character standing still in a box of a menu, to show how something looks on you. */
public final class Mannequin {
   private static final float DEG = (float)(Math.PI / 180.0);

   private Mannequin() {
   }

   /**
    * size = how much of the box's height one block is, middle = which height of the body stands in the middle (1 = the
    * top of the head), turn = 0 from behind, 180 from the front. dress changes what the model wears and may return a
    * short note to show in its place (still loading), or null.
    */
   public static void draw(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, float size, float middle, float turn, float hover,
      Function<AvatarRenderState, String> dress) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer p = mc.player;
      String note = null;
      if (p == null) {
         note = "Join a world";
      } else {
         try {
            EntityRenderState st = mc.getEntityRenderDispatcher().getRenderer(p).createRenderState(p, 1.0F);
            if (st instanceof AvatarRenderState a) {
               // Standing still and upright, whatever you were doing when you opened the menu.
               a.nameTag = null;
               a.bodyRot = turn;
               a.yRot = 0.0F;
               a.xRot = 0.0F;
               a.walkAnimationSpeed = 0.0F;
               a.isCrouching = false;
               a.swimAmount = 0.0F;
               a.isFallFlying = false;
               a.isVisuallySwimming = false;
               a.isPassenger = false;
               a.pose = net.minecraft.world.entity.Pose.STANDING;
               a.capeFlap = 0.0F;
               a.capeLean = 0.0F;
               a.capeLean2 = 0.0F;
               note = dress.apply(a);
               float scale = h * size * (1.0F + 0.03F * hover);
               Quaternionf cam = new Quaternionf().rotateX(8.0F * DEG);
               Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI).mul(cam);
               g.entity(st, scale / p.getScale(), new Vector3f(0.0F, p.getBbHeight() * middle, 0.0F), rot, cam, x, y, x + w, y + h);
            }
         } catch (Throwable t) {
            note = "No preview";
         }
      }
      if (note != null) {
         String s = FluffyScreen.fit(font, note, w - 4);
         Fonts.text(g, font, s, x + (w - Fonts.width(font, s)) / 2, y + h / 2 - 4, FluffyScreen.TEXT_MUTED, false);
      }
   }
}
