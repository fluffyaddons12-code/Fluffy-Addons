package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.features.diana.BurrowGuesser;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Crop Start: remembers where each of your farms begins and marks it while you hold that crop's tool. */
public final class CropStart extends Feature {
   public static final CropStart INSTANCE = new CropStart();
   private static final String ID = "cropstart";

   private CropStart() {
      super(ID, "Crop Start", "Garden: marks where each farm begins. Stand there with the tool in hand and use /fluffy cropstart", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFF9CE37D;
   }

   /** Saves where you stand as the start of the crop in hand, or forgets it. */
   public static void set(boolean clear) {
      Minecraft mc = Minecraft.getInstance();
      if (!INSTANCE.isEnabled()) {
         HudMessage.show("§cTurn on Crop Start first", 2500L);
      } else if (mc.player == null || Garden.crop == null) {
         HudMessage.show("§cHold a farming tool in the Garden", 2500L);
      } else if (clear) {
         HudMessage.show(Garden.data().starts.remove(Garden.crop) == null ? "§cNo start saved for " + Garden.crop.label : "§aRemoved the start of " + Garden.crop.label, 2500L);
         Garden.changed();
      } else {
         Garden.data().starts.put(Garden.crop, new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
         Garden.changed();
         HudMessage.show("§aSaved the start of " + Garden.crop.label, 2500L);
      }
   }

   @Override
   public void init() {
      Garden.use(this);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!Garden.here || Garden.crop == null || !this.isEnabled()) return;
         double[] at = Garden.data().starts.get(Garden.crop);
         if (at == null) return;
         Vec3 cam = ctx.levelState().cameraRenderState.pos;
         Vec3 p = new Vec3(at[0], at[1], at[2]);
         double d = p.distanceToSqr(cam);
         int argb = Palette.argb(Opts.color(ID, "color", 0xFF9CE37D));
         if (d < 90.0 * 90.0) WorldBoxes.outline(ctx, new AABB(Math.floor(at[0]), at[1], Math.floor(at[2]), Math.floor(at[0]) + 1.0, at[1] + 1.0, Math.floor(at[2]) + 1.0), argb, 2.0F, true);
         if (d < 9.0) return;
         if (Opts.b(ID, "beam", true)) BurrowGuesser.beam(ctx, cam, p, argb);
         BurrowGuesser.label(ctx, cam, p.add(0.0, 2.0, 0.0), "§a" + Garden.crop.label + " start", "§f" + Math.round(Math.sqrt(d)) + "m");
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.button("Save the start of the crop in hand", "Set here", () -> set(false))
         .button("Forget the start of the crop in hand", "Remove", () -> set(true))
         .toggle("beam", "Beam", true)
         .color("color", "Colour", 0xFF9CE37D));
   }
}
