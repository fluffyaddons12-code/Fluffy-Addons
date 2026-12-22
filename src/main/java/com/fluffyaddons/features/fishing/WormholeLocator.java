package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.BurrowGuesser;
import com.fluffyaddons.features.diana.DianaSounds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Wormhole Locator: Diamond and Gold Froggles float an arrow around you that points at an open wormhole. This matches
 * the arrow with the known wormhole places (from the SkyHanni-REPO) and marks the one it means.
 */
public final class WormholeLocator extends Feature {
   public static final WormholeLocator INSTANCE = new WormholeLocator();
   private static final String ID = "wormholelocator";
   /** How exactly the arrow must point at a wormhole (cosine of the angle). */
   private static final double TOLERANCE = 0.98;

   /** Tab list island name -> wormholes. */
   private final Map<String, List<Vec3>> places = new HashMap<>();
   private List<Vec3> found = List.of();
   private ClientLevel level;
   private Vec3 last;
   private boolean froggles;
   private long closedAt;
   private int tick;

   private WormholeLocator() {
      super(ID, "Wormhole Locator", "Marks the wormhole your Diamond or Gold Froggles point at, and tells you when it closes", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "🌀";
   }

   private static boolean b(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.found = List.of();
      this.last = null;
   }

   @Override
   public void init() {
      try (InputStream in = WormholeLocator.class.getResourceAsStream("/assets/fluffyaddons/fishing/wormholes.json")) {
         JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            List<Vec3> l = new ArrayList<>();
            for (JsonElement p : e.getValue().getAsJsonArray()) {
               String[] c = p.getAsString().split(",");
               l.add(new Vec3(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2])));
            }
            this.places.put(e.getKey(), l);
         }
      } catch (Exception ignored) {
      }
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && PlainText.trimmed(message).equals("Your Wormhole closed up...")) this.closed();
      });
      PacketHooks.register(this::onPacket);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.found.isEmpty() && this.isEnabled()) this.render(ctx);
      });
   }

   private void onTick(Minecraft mc) {
      if (++this.tick % 10 != 0 || !this.isEnabled()) return;
      if (mc.level != this.level) {
         this.level = mc.level;
         this.found = List.of();
         this.last = null;
      }
      this.froggles = false;
      if (mc.level == null || mc.player == null) return;
      List<Vec3> all = Skyblock.inSkyblock() ? this.places.get(Skyblock.island()) : null;
      if (all != null) {
         String head = ItemData.id(mc.player.getItemBySlot(EquipmentSlot.HEAD));
         this.froggles = head.equals("FROGGLES_DIAMOND") || head.equals("FROGGLES_GOLD");
      }
      if (!this.froggles) {
         this.found = List.of();
         this.last = null;
         return;
      }
      Vec3 me = mc.player.position();
      boolean arrow = false;
      List<Vec3> now = new ArrayList<>(2);
      for (Display.TextDisplay d : mc.level.getEntitiesOfClass(Display.TextDisplay.class, AABB.ofSize(me, 6.0, 6.0, 6.0), d -> d.position().distanceTo(me) <= 3.0)) {
         arrow = true;
         Vec3 w = match(d, all);
         if (w != null && !now.contains(w)) now.add(w);
      }
      // While you walk the arrow lags behind and can point between two; the last answer stays until you stand still.
      boolean moving = this.last != null && (me.x - this.last.x) * (me.x - this.last.x) + (me.z - this.last.z) * (me.z - this.last.z) > 0.25;
      if (!now.isEmpty()) this.found = now;
      else if (!arrow || !moving) this.found = List.of();
      this.last = me;
   }

   /** The wormhole closest to the way this arrow points, or null. */
   private static Vec3 match(Display.TextDisplay arrow, List<Vec3> all) {
      Display.RenderState state = arrow.renderState();
      if (state == null) return null;
      Vector3f way = state.transformation().get(1.0F).leftRotation().transform(new Vector3f(0.0F, 1.0F, 0.0F));
      double len = Math.sqrt(way.x * way.x + way.z * way.z);
      if (len < 1.0E-3) return null;
      Vec3 best = null;
      double bestScore = TOLERANCE;
      for (Vec3 w : all) {
         double dx = w.x - arrow.getX();
         double dz = w.z - arrow.getZ();
         double far = Math.sqrt(dx * dx + dz * dz);
         if (far < 1.0E-3) continue;
         double score = (way.x * dx + way.z * dz) / (len * far);
         if (score >= bestScore) {
            bestScore = score;
            best = w;
         }
      }
      return best;
   }

   private boolean onPacket(Packet<?> packet) {
      if (this.froggles && packet instanceof ClientboundSoundPacket p && p.getPitch() == 0.6984127F && p.getSound().value() == SoundEvents.ENDERMAN_TELEPORT && this.isEnabled()) this.closed();
      return false;
   }

   private void closed() {
      this.found = List.of();
      long now = System.currentTimeMillis();
      // The chat line and the sound come together.
      if (now - this.closedAt < 3000L || !b("closed", true)) return;
      this.closedAt = now;
      HotspotFinder.title("§dWormhole §cclosed!", "", 40);
      DianaSounds.play(ID, "closedSound", DianaSounds.BELL, 0.8);
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level != this.level) return;
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      int color = Palette.argb(Opts.color(ID, "color", 0xFFFF77DD));
      Vec3 nearest = null;
      for (Vec3 w : this.found) {
         Vec3 c = w.add(0.5, 0.5, 0.5);
         double d = c.distanceTo(cam);
         if (nearest == null || d < nearest.distanceTo(cam)) nearest = c;
         if (d < 90.0) {
            AABB a = new AABB(w.x, w.y, w.z, w.x + 1.0, w.y + 1.0, w.z + 1.0);
            WorldBoxes.filled(ctx, a, color & 0xFFFFFF | 0x50000000, true);
            WorldBoxes.outline(ctx, a, color, 3.0F, true);
         }
         if (b("beam", true) && d > 8.0) BurrowGuesser.beam(ctx, cam, c, color);
         BurrowGuesser.label(ctx, cam, c.add(0.0, 1.5, 0.0), "§dWormhole", "§f" + Math.round(d) + "m");
      }
      if (nearest != null && b("line", true)) {
         Vec3 from = mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(mc.player.getLookAngle());
         WorldBoxes.line(ctx, from, BurrowGuesser.clamp(cam, nearest, 90.0), color, 2.5F, true);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.header("Waypoint")
            .toggle("line", "Line to it", true)
            .toggle("beam", "Beacon beam", true)
            .color("color", "Colour", 0xFFFF77DD)
            .header("Closing")
            .toggle("closed", "Title and sound when it closes", true);
         DianaSounds.options(s, ID, "closedSound", "Closing sound", DianaSounds.BELL, 0.8);
      });
   }
}
