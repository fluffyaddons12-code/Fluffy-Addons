package com.fluffyaddons.features.profileviewer;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Another player's skin, resolved the same way player heads are (profile resolver, then the skin manager's lookup),
 * on a stand-in player entity the viewer can draw. The model shows at once with the default skin and switches to
 * the real one as soon as it has downloaded.
 */
final class PvSkin {
   private static final Map<UUID, Supplier<PlayerSkin>> LOOKUPS = new ConcurrentHashMap<>();
   private static final Map<UUID, Boolean> STARTED = new ConcurrentHashMap<>();
   /** Entity number for the stand-in: the game refuses to draw one without, and servers never use this one. */
   private static final int MODEL_ID = -26_030_001;
   /** Every outer skin layer and the cape. */
   private static final byte ALL_PARTS = 0x7F;
   private static Model cached;
   private static UUID cachedId;

   private PvSkin() {
   }

   static UUID parse(String s) {
      try {
         String h = s.replace("-", "");
         return UUID.fromString(h.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
      } catch (Exception e) {
         return null;
      }
   }

   private static void start(UUID id) {
      if (STARTED.putIfAbsent(id, true) != null) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      ResolvableProfile.createUnresolved(id).resolveProfile(mc.services().profileResolver()).whenComplete((p, err) -> {
         if (p != null) {
            mc.execute(() -> LOOKUPS.put(id, mc.getSkinManager().createLookup(p, true)));
         } else {
            org.slf4j.LoggerFactory.getLogger("fluffyaddons").warn("PV skin: profile lookup failed for {}", id, err);
            STARTED.remove(id);
         }
      });
   }

   /** The real skin once downloaded, else null. */
   static PlayerSkin skin(UUID id) {
      if (id == null) {
         return null;
      }
      start(id);
      Supplier<PlayerSkin> l = LOOKUPS.get(id);
      return l == null ? null : l.get();
   }

   /** The model for this player (default skin until theirs loads), or null outside a world. */
   private static Model model(UUID id, String name) {
      Minecraft mc = Minecraft.getInstance();
      if (id == null || mc.level == null) {
         return null;
      }
      start(id);
      if (cached == null || !id.equals(cachedId) || cached.level() != mc.level) {
         cached = new Model(mc.level, id, name);
         cachedId = id;
      }
      return cached;
   }

   /**
    * Draws the player in 3D like the inventory screen does: head and body turn to the mouse and the arms sway. False when
    * there is no world to draw it with.
    */
   static boolean draw(GuiGraphicsExtractor g, UUID id, String name, int x0, int y0, int x1, int y1, int size, float mx, float my) {
      Model model = model(id, name);
      if (model == null) {
         return false;
      }
      Minecraft mc = Minecraft.getInstance();
      float turn = (float) Math.atan(((x0 + x1) / 2F - mx) / 40F);
      float tilt = (float) Math.atan(((y0 + y1) / 2F - my) / 40F);
      EntityRenderState state = mc.getEntityRenderDispatcher().getRenderer(model).createRenderState(model, 1F);
      state.shadowPieces.clear();
      state.outlineColor = 0;
      state.nameTag = null;
      state.scoreText = null;
      state.lightCoords = 0xF000F0; // full brightness, wherever the viewer stands
      // Counted from the clock, so the sway stays smooth between ticks.
      state.ageInTicks = (System.currentTimeMillis() % 3_600_000L) / 50F;
      if (state instanceof LivingEntityRenderState l) {
         l.bodyRot = 180F + turn * 20F;
         l.yRot = turn * 20F;
         l.xRot = -tilt * 20F;
         l.boundingBoxWidth /= l.scale;
         l.boundingBoxHeight /= l.scale;
         l.scale = 1F;
      }
      Quaternionf camera = new Quaternionf().rotateX(tilt * 20F * (float) (Math.PI / 180));
      Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(camera);
      g.entity(state, size, new Vector3f(0F, state.boundingBoxHeight / 2F + 0.0625F, 0F), pose, camera, x0, y0, x1, y1);
      return true;
   }

   /** The stand-in: never added to the world, so nothing else sees it. */
   private static final class Model extends RemotePlayer {
      private final UUID owner;

      Model(ClientLevel level, UUID owner, String name) {
         super(level, new GameProfile(owner, name));
         this.owner = owner;
         this.setId(MODEL_ID);
         this.entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, ALL_PARTS);
      }

      @Override
      public PlayerSkin getSkin() {
         PlayerSkin s = PvSkin.skin(this.owner);
         return s != null ? s : super.getSkin();
      }
   }
}
