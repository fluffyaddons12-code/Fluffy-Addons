package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.BurrowGuesser;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.diana.SpadeCurve;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Hotspot Finder: alerts and waypoints for fishing hotspots in sight, and the spot the Hotspot Radar's flame trail
 * points at. One look at the armor stands twice a second, only on islands that have hotspots.
 */
public final class HotspotFinder extends Feature {
   public static final HotspotFinder INSTANCE = new HotspotFinder();
   private static final String ID = "hotspotfinder";
   private static final Set<String> ISLANDS = Set.of(
      "Backwater Bayou", "Spider's Den", "Hub", "Jerry's Workshop", "Lotus Atoll", "The Park", "Crimson Isle", "Torrhus Canyon");
   /** Bonus name, settings key. A bonus that isn't listed always alerts. */
   private static final String[][] PERKS = {
      {"Sea Creature Chance", "scc"}, {"Double Hook Chance", "dhc"}, {"Fishing Speed", "speed"}, {"Treasure Chance", "treasure"}, {"Trophy Fish Chance", "trophy"}
   };
   private static final int PINK = 0xFFFF77DD;
   /** Inside this range a missing hotspot is really gone, not just out of sight. */
   private static final double SURE_RANGE = 30.0;
   private static final long GUESS_LIFE = 5 * 60_000L;

   private static final class Spot {
      final Vec3 pos;
      final long found = System.currentTimeMillis();
      long seen = this.found;
      String perk = "";
      int color = PINK;
      boolean announced;
      /** Settings key of the bonus, empty if it isn't a listed one. */
      String key = "";
      boolean fished;

      Spot(Vec3 pos) {
         this.pos = pos;
      }

      /** The bonus is one you turned off. */
      boolean hidden() {
         return !this.key.isEmpty() && !b("perk_" + this.key, true);
      }

      String label() {
         return (this.perk.isEmpty() ? "" : this.perk + " ") + "§dHotspot";
      }
   }

   private final List<Spot> spots = new ArrayList<>();
   private ClientLevel level;
   private int tick;
   private Vec3 guess;
   private long guessAt;
   private final List<double[]> trail = new ArrayList<>();
   private long usedAt;
   private long lastFlame;

   private HotspotFinder() {
      super(ID, "Hotspot Finder", "Alerts you to fishing hotspots, marks them with a waypoint and shows where your Hotspot Radar points", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "◎";
   }

   private static boolean b(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   private static boolean here() {
      return Skyblock.inSkyblock() && ISLANDS.contains(Skyblock.island());
   }

   private void clear() {
      this.spots.clear();
      this.trail.clear();
      this.guess = null;
      this.usedAt = 0L;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.clear();
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      PacketHooks.register(this::onPacket);
      UseItemCallback.EVENT.register((player, world, hand) -> this.onUse(player.getItemInHand(hand)));
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> this.onUse(player.getItemInHand(hand)));
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if ((this.guess != null || !this.spots.isEmpty()) && this.isEnabled()) this.render(ctx);
      });
   }

   // ---------------------------------------------------------------- hotspots in sight

   private void onTick(Minecraft mc) {
      if (++this.tick % 10 != 0 || !this.isEnabled()) return;
      if (mc.level != this.level) {
         this.level = mc.level;
         this.clear();
      }
      if (mc.level == null || mc.player == null) return;
      if (!here()) {
         if (this.guess != null || !this.spots.isEmpty()) this.clear();
         return;
      }
      long now = System.currentTimeMillis();
      Vec3 me = mc.player.position();
      List<ArmorStand> stands = null;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand a) || !a.hasCustomName()) continue;
         if (!PlainText.trimmed(a.getCustomName()).equals("HOTSPOT")) continue;
         if (stands == null) stands = new ArrayList<>();
         stands.add(a);
      }
      if (stands != null) for (ArmorStand a : stands) this.see(mc, a, now);
      this.track(mc.player.fishing);

      boolean ready = !b("needRod", true) || hasRod(mc.player.getInventory());
      long keep = (long)(Opts.n(ID, "keep", 60) * 1000.0);
      for (Iterator<Spot> it = this.spots.iterator(); it.hasNext(); ) {
         Spot s = it.next();
         if (s.seen == now) {
            // The bonus line can come in a moment after the name.
            if (!s.announced && ready && (!s.perk.isEmpty() || now - s.found > 1500L)) this.announce(s);
         } else if (s.pos.distanceTo(me) < SURE_RANGE) {
            it.remove();
            if (s.fished && ready && b("gone", true)) {
               title("§dHotspot §cis gone", s.perk, 40);
               DianaSounds.play(ID, "goneSound", DianaSounds.BELL, 0.8);
            }
         } else if (now - s.seen > keep) {
            it.remove();
         }
      }
      if (this.guess != null && (now - this.guessAt > GUESS_LIFE || this.guess.distanceTo(me) < 10.0 || this.known(this.guess, 12.0))) this.guess = null;
   }

   private void see(Minecraft mc, ArmorStand a, long now) {
      Vec3 at = a.position();
      Spot s = null;
      for (Spot o : this.spots) if (o.pos.distanceToSqr(at) < 1.0) s = o;
      if (s == null) {
         s = new Spot(at);
         this.spots.add(s);
      }
      s.seen = now;
      if (!s.perk.isEmpty()) return;
      // The bonus is a second armor stand right under the name.
      for (ArmorStand p : mc.level.getEntitiesOfClass(ArmorStand.class, new AABB(at.x - 0.1, at.y - 1.0, at.z - 0.1, at.x + 0.1, at.y, at.z + 0.1), Entity::hasCustomName)) {
         if (p == a || p.getX() != at.x || p.getZ() != at.z || p.getY() >= at.y || at.y - p.getY() > 1.0) continue;
         Component name = p.getCustomName();
         String plain = Skyblock.strip(name.getString()).trim();
         if (plain.isEmpty()) continue;
         s.perk = ItemData.formatted(name).trim();
         s.color = color(name);
         for (String[] k : PERKS) if (plain.contains(k[0])) s.key = k[1];
         return;
      }
   }

   private static int color(Component name) {
      return name.visit((style, text) -> style.getColor() == null || text.isBlank() ? Optional.<Integer>empty() : Optional.of(0xFF000000 | style.getColor().getValue()), Style.EMPTY).orElse(PINK);
   }

   /** Remembers the hotspot your bobber is in, so only that one tells you when it is gone. */
   private void track(FishingHook hook) {
      if (hook == null || this.spots.isEmpty() || !hook.isInWater() && !hook.isInLava()) return;
      Spot best = null;
      for (Spot s : this.spots) {
         if (s.pos.distanceToSqr(hook.position()) <= 25.0 && (best == null || s.pos.distanceToSqr(hook.position()) < best.pos.distanceToSqr(hook.position()))) best = s;
      }
      if (best != null) for (Spot s : this.spots) s.fished = s == best;
   }

   private static boolean hasRod(Inventory inv) {
      for (int i = 0; i < 9; i++) {
         ItemStack s = inv.getItem(i);
         if (s.getItem() instanceof FishingRodItem || isRadar(s)) return true;
      }
      return false;
   }

   private boolean known(Vec3 at, double range) {
      for (Spot s : this.spots) if (s.pos.distanceTo(at) < range) return true;
      return false;
   }

   private void announce(Spot s) {
      s.announced = true;
      if (s.hidden()) return;
      if (b("alert", true)) {
         title("§dNew Hotspot", s.perk, 40);
         DianaSounds.play(ID, "newSound", DianaSounds.PLING, 1.2);
      }
      String text = "x: " + (int)Math.floor(s.pos.x) + ", y: " + (int)Math.floor(s.pos.y) + ", z: " + (int)Math.floor(s.pos.z)
         + " | " + (s.perk.isEmpty() ? "" : Skyblock.strip(s.perk) + " ") + "Hotspot";
      if (b("autoShare", false)) {
         Chat.command("pc " + text);
      } else if (b("chat", true)) {
         Chat.mod(Component.literal(s.label() + " §ffound! ").append(share("§9§l[Party]", "/pc " + text)).append(" ").append(share("§e§l[All]", "/ac " + text)));
      }
   }

   private static Component share(String label, String command) {
      return Component.literal(label).withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Click to share its coordinates"))));
   }

   static void title(String title, String subtitle, int ticks) {
      Minecraft mc = Minecraft.getInstance();
      mc.gui.hud.setTimes(0, ticks, 10);
      mc.gui.hud.setSubtitle(Component.literal(subtitle));
      mc.gui.hud.setTitle(Component.literal(title));
   }

   // ---------------------------------------------------------------- Hotspot Radar

   private static boolean isRadar(ItemStack s) {
      return !s.isEmpty() && ItemData.id(s).equals("HOTSPOT_RADAR");
   }

   private InteractionResult onUse(ItemStack held) {
      if (!this.isEnabled() || !isRadar(held) || !b("radar", true) || !here()) return InteractionResult.PASS;
      long now = System.currentTimeMillis();
      // A second use would cut off the trail that is being read.
      if (now - this.lastFlame < 200L) return InteractionResult.FAIL;
      this.trail.clear();
      this.usedAt = now;
      return InteractionResult.PASS;
   }

   /** The radar's flames fly along a curve that starts at you and ends at the hotspot, like the spade's in Diana. */
   private boolean onPacket(Packet<?> packet) {
      if (this.usedAt == 0L || !(packet instanceof ClientboundLevelParticlesPacket p) || p.particle().getType() != ParticleTypes.FLAME) return false;
      if (p.count() != 1 || p.xMaxSpeed() != 0.0F || !this.isEnabled()) return false;
      long now = System.currentTimeMillis();
      this.lastFlame = now;
      if (now - this.usedAt > 1000L) return false;
      for (double[] o : this.trail) if (sqr(o, p) < 1.0E-4) return false;
      if (!this.trail.isEmpty() && sqr(this.trail.get(this.trail.size() - 1), p) > 9.0) return false;
      this.trail.add(new double[]{p.x(), p.y(), p.z()});
      double[] end = SpadeCurve.extrapolate(this.trail);
      if (end == null || !(Math.abs(end[0]) < 2000.0 && Math.abs(end[2]) < 2000.0 && end[1] > 0.0 && end[1] < 256.0)) return false;
      this.guess = new Vec3(end[0], end[1], end[2]);
      this.guessAt = now;
      return false;
   }

   private static double sqr(double[] a, ClientboundLevelParticlesPacket p) {
      double x = a[0] - p.x();
      double y = a[1] - p.y();
      double z = a[2] - p.z();
      return x * x + y * y + z * z;
   }

   // ---------------------------------------------------------------- drawing

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      // The next tick clears what belongs to the last lobby.
      if (mc.player == null || mc.level != this.level) return;
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      if (b("waypoint", true)) {
         for (Spot s : this.spots) if (!s.hidden()) mark(ctx, cam, s.pos, s.color, s.label());
      }
      if (this.guess != null) {
         mark(ctx, cam, this.guess, 0xFFFF9F43, "§6Radar Hotspot");
         if (b("line", true)) {
            Vec3 from = mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(mc.player.getLookAngle());
            WorldBoxes.line(ctx, from, BurrowGuesser.clamp(cam, this.guess, 90.0), 0xFFFF9F43, 2.5F, true);
         }
      }
   }

   private static void mark(LevelRenderContext ctx, Vec3 cam, Vec3 at, int argb, String label) {
      double d = at.distanceTo(cam);
      // Up close its own name tag is enough.
      if (d < 8.0) return;
      if (b("beam", true)) BurrowGuesser.beam(ctx, cam, at, argb);
      BurrowGuesser.label(ctx, cam, at.add(0.0, 1.5, 0.0), label, "§f" + Math.round(d) + "m");
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("needRod", "Alert only with a rod in your hotbar", true)
            .header("New hotspot")
            .toggle("alert", "Title and sound", true)
            .toggle("chat", "Chat message with share buttons", true)
            .toggle("autoShare", "Send it to your party right away", false);
         DianaSounds.options(s, ID, "newSound", "New hotspot sound", DianaSounds.PLING, 1.2);
         s.header("Hotspot gone")
            .toggle("gone", "Alert when the one you fish in is gone", true);
         DianaSounds.options(s, ID, "goneSound", "Gone sound", DianaSounds.BELL, 0.8);
         s.header("Waypoints")
            .toggle("waypoint", "Mark hotspots", true)
            .toggle("beam", "Beacon beam", true)
            .slider("keep", "Keep it when out of sight for", 0, 300, 10, 60, v -> Math.round(v) + "s")
            .header("Hotspot Radar")
            .toggle("radar", "Show where the radar points", true)
            .toggle("line", "Line to it", true)
            .header("Hotspots to show");
         for (String[] k : PERKS) s.toggle("perk_" + k[1], k[0], true);
      });
   }
}
