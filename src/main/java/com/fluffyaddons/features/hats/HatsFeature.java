package com.fluffyaddons.features.hats;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.CosmeticFlags;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

/** Pixel-style hats and animated pets on your head. Synced in CosmeticFlags bits 1-5 (hat index). */
public final class HatsFeature extends Feature {
   public static final HatsFeature INSTANCE = new HatsFeature();
   private int lastShared = -1;

   private HatsFeature() {
      super("hats", "Hats", "Hats and animated pets (cat, fox, dog...) on your head, picked from a menu with previews. Other Fluffy-Addons users see them too.", Category.COSMETICS, false);
   }

   public void init() {
      CosmeticFlags.init();
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((LivingEntityRenderLayerRegistrationCallback)(t, r, reg, ctx) -> {
         if (r instanceof AvatarRenderer a) {
            reg.register(new HatsLayer(a));
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         int f = flags();
         if (f != lastShared) {
            lastShared = f;
            CosmeticFlags.share();
         }
      });
   }

   /** 1-based hat index of your own pick. */
   public static int own() {
      return Math.max(0, Math.min(HatModels.NAMES.length - 1, Opts.i("hats", "type", 0))) + 1;
   }

   public static int flags() {
      if (!INSTANCE.isEnabled()) {
         return 0;
      }
      // Kippy Hat also sets the old Kippy bit so older Fluffy versions still see it.
      return ((own() & 31) << 1) | (own() == HatModels.NAMES.length ? CosmeticFlags.KIPPY_HAT : 0);
   }

   @Override
   protected void onToggle(boolean enabled) {
      CosmeticFlags.share();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new HatsScreen(parent);
   }

   Screen options(Screen parent) {
      return new OptsScreen(parent, this, s -> s.dropdown("type", "Hat", HatModels.NAMES, 0).toggle("showOthers", "Show other players' hats", true));
   }

   public String icon() {
      return "♛";
   }

   public int iconColor() {
      return 0xFFF2C230;
   }
}
