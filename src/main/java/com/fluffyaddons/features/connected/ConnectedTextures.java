package com.fluffyaddons.features.connected;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Guard;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Connected Textures: touching glass (and other blocks with a frame in their texture) shows as one piece with only the outer
 * edge drawn. {@link JoinedSprites} makes the frameless pictures while textures load, {@link JoinedModel} picks between them
 * while a chunk is built. Nothing runs per frame, and with the module off no extra picture or model exists.
 */
public final class ConnectedTextures extends Feature {
   private static final String ID = "connectedtextures";
   public static final ConnectedTextures INSTANCE = new ConnectedTextures();

   static final int OFF = 0, GLASS = 1, ALL = 2;
   private static final String[] BLOCKS = {"Glass only (weak PCs)", "All blocks with a frame"};
   /** Continuity does the same job, so with it installed this module stays out of the way. */
   private static final boolean CONTINUITY = FabricLoader.getInstance().isModLoaded("continuity");

   /** What chunks are built with now. Read by the chunk builder threads. */
   static volatile int shown = OFF;
   /** What the loaded textures were made for. */
   static volatile int loaded = OFF;
   /** What a reload was last asked for, so a reload that fails is not asked for again and again. */
   private static int asked = OFF;

   private ConnectedTextures() {
      super(ID, "Connected Textures", "Glass and other framed blocks join into one solid piece, with only the outer edge drawn", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFA9E4F5;
   }

   @Override
   public void init() {
      if (CONTINUITY) return;
      ModelLoadingPlugin.register(ctx -> ctx.modifyBlockModelAfterBake().register(ModelModifier.WRAP_PHASE, JoinedModel::wrap));
      Guard.endTick(this::tick);
   }

   private static int chosen() {
      return Opts.i(ID, "blocks", 1) == 0 ? GLASS : ALL;
   }

   /** What the textures should be made for. The license isn't known yet while the game starts, so only the switch counts. */
   static int wanted() {
      return !CONTINUITY && FeatureConfig.get().isEnabled(ID) ? chosen() : OFF;
   }

   private void tick(Minecraft mc) {
      int want = this.isEnabled() ? chosen() : OFF;
      if (want == OFF) asked = OFF;
      if (want > loaded && asked != want && mc.gui.overlay() == null) {
         asked = want;
         mc.reloadResourcePacks();
         return;
      }
      int now = Math.min(want, loaded);
      if (now != shown) {
         shown = now;
         if (mc.level != null) mc.levelExtractor.allChanged();
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("blocks", "Blocks", BLOCKS, 1))
         .dock(CONTINUITY ? "Continuity is installed: use its resource packs instead" : "Turning this on reloads textures once");
   }
}
