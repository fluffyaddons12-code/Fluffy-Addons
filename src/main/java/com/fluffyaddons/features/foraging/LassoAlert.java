package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/** Lasso Alert: a title and sound the moment the creature on your lasso can be reeled in. */
public final class LassoAlert extends Feature {
   public static final LassoAlert INSTANCE = new LassoAlert();
   private static final String ID = "lassoalert";
   private boolean told;
   /** Creatures last seen on your lead; checked every tick so the alert isn't late. */
   private List<Leashable> held = List.of();
   private int tick;

   private LassoAlert() {
      super(ID, "Lasso Alert", "Tells you when the creature on your lasso is ready to reel in", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "➰";
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
   }

   private void onTick(Minecraft mc) {
      if (mc.player == null || mc.level == null || !this.isEnabled() || !Skyblock.inSkyblock()) {
         this.held = List.of();
         return;
      }
      if (++this.tick % 4 == 0) this.held = Leashable.leashableLeashedTo(mc.player);
      if (this.held.isEmpty()) {
         this.told = false;
         return;
      }
      boolean reel = false;
      for (Leashable l : this.held) {
         if (!(l instanceof Entity e) || !e.isAlive()) continue;
         for (ArmorStand a : mc.level.getEntitiesOfClass(ArmorStand.class, e.getBoundingBox().inflate(2.0, 4.0, 2.0), x -> x.hasCustomName())) {
            if (PlainText.trimmed(a.getCustomName()).equals("REEL")) {
               reel = true;
               break;
            }
         }
      }
      if (reel && !this.told) {
         if (Opts.b(ID, "title", true)) Forest.title("§e§lREEL", 20);
         if (Opts.b(ID, "sound", true)) Forest.ding(1.0F);
      }
      this.told = reel;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("title", "Title", true).toggle("sound", "Sound", true));
   }
}
