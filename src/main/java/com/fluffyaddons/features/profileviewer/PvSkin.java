package com.fluffyaddons.features.profileviewer;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.PlayerSkin;

/** Loads another player's real skin and wraps it in a stand-in player entity the viewer can draw. */
final class PvSkin {
   private static final Map<UUID, PlayerSkin> SKINS = new ConcurrentHashMap<>();
   private static final Map<UUID, Boolean> LOADING = new ConcurrentHashMap<>();
   private static RemotePlayer cached;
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

   /** The loaded skin, or null (starts loading through model()). */
   static PlayerSkin skin(UUID id) {
      return id == null ? null : SKINS.get(id);
   }

   /** The model for this player, or null while the skin loads or outside a world. */
   static RemotePlayer model(UUID id, String name) {
      Minecraft mc = Minecraft.getInstance();
      if (id == null) {
         return null;
      }
      PlayerSkin skin = SKINS.get(id);
      if (skin == null && mc.getConnection() != null) {
         var info = mc.getConnection().getPlayerInfo(id);
         if (info != null) {
            skin = info.getSkin();
         }
      }
      if (skin == null) {
         if (LOADING.putIfAbsent(id, true) == null) {
            CompletableFuture.supplyAsync(() -> {
               var r = mc.services().sessionService().fetchProfile(id, true);
               return r == null ? null : r.profile();
            }).thenCompose(p -> p == null ? CompletableFuture.completedFuture(java.util.Optional.<PlayerSkin>empty()) : mc.getSkinManager().get(p))
               .whenComplete((o, err) -> {
                  if (o != null && o.isPresent()) {
                     SKINS.put(id, o.get());
                  } else {
                     org.slf4j.LoggerFactory.getLogger("fluffyaddons").warn("PV skin load failed for {}", id, err);
                  }
               });
         }
         return null;
      }
      if (mc.level == null) {
         return null;
      }
      if (cached == null || !id.equals(cachedId) || cached.level() != mc.level) {
         PlayerSkin s = skin;
         cached = new RemotePlayer(mc.level, new GameProfile(id, name)) {
            @Override
            public PlayerSkin getSkin() {
               return s;
            }
         };
         cachedId = id;
      }
      return cached;
   }
}
