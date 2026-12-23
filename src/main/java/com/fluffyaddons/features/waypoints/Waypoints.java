package com.fluffyaddons.features.waypoints;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ModSounds;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Waypoints and routes: shows them in the world, follows where you are on them, and has the menu to edit them. */
public final class Waypoints extends Feature {
   public static final Waypoints INSTANCE = new Waypoints();
   private static final int ZONE_TICKS = 10;
   private static final int CLEAN_TICKS = 40;

   Prefs prefs;
   Library library;
   Scene scene;
   Editing editing;
   private World world;
   private Actions actions;
   private Keys keys;
   ChatCoords chat;
   private final Eye eye = new Eye();
   private int ticks;

   /** When you started each room's route, and which ones are done. */
   private final Map<Route, Long> roomStart = new IdentityHashMap<>();
   private final Set<Route> roomDone = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

   private Waypoints() {
      super("waypoints", "Waypoints", "Routes and waypoints: route editor, import from Skytils, Skyblocker, Odin, ColeWeight, Soopy and more, export to Odin and others", Category.VISUAL, false);
   }

   static boolean on() {
      return INSTANCE.isEnabled();
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFF7CF0B0;
   }

   @Override
   public void init() {
      var folder = FabricLoader.getInstance().getConfigDir().resolve("waypointer");
      this.prefs = new Prefs(folder);
      this.prefs.load();
      this.library = new Library(folder, this.prefs);
      this.library.load();
      this.scene = new Scene(this.library, this.prefs);
      this.world = new World(this.prefs);
      this.editing = new Editing(this.library, this.prefs);
      this.actions = new Actions(this.library, this.prefs);
      this.actions.init();
      this.keys = new Keys(this);
      this.chat = new ChatCoords(this);
      Commands.register(this);
      ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
         if (!this.isEnabled()) {
            return message;
         }
         try {
            return this.chat.change(message, overlay);
         } catch (RuntimeException e) {
            Prefs.LOG.error("[Fluffy-Addons] Can't look for coordinates in a chat line", e);
            return message;
         }
      });
      Guard.endTick(this::tick);
      Guard.collectSubmits(ctx -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.level == null || mc.gameRenderer.mainCamera() == null || !mc.gameRenderer.mainCamera().isInitialized()) {
            return;
         }
         this.scene.update(mc, ctx.levelState().cameraRenderState.pos);
         this.world.picked = this.editing.outline(mc);
         this.world.draw(mc, ctx, this.scene, this.library.focused());
         if (this.prefs.all.inWorldLabels
            && this.eye.open(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), this.prefs.all.labelFollowCameraEffects)) {
            Labels.drawInWorld(mc, ctx, this.eye, this.prefs, this.scene);
         }
      });
      Guard.hudBefore(VanillaHudElements.CHAT, FluffyAddons.id("waypoint_labels"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.level == null) {
            return;
         }
         if (this.editing.on() && this.prefs.all.showEditModeSubtitle) {
            String text = "EDIT MODE (exit: /wp editmode)";
            g.text(mc.font, text, Math.max(0, (g.guiWidth() - mc.font.width(text)) / 2), g.guiHeight() / 2 + 14, 0xFF55FFFF, true);
         }
         if (!this.scene.parts.isEmpty() && !this.library.active().isEmpty()) {
            if (!this.prefs.all.inWorldLabels && this.eye.open(mc, g.guiWidth(), g.guiHeight(), this.prefs.all.labelFollowCameraEffects)) {
               Labels.draw(mc, g, this.eye, this.prefs, this.scene);
            }
            if (!this.prefs.all.inWorldTracers && this.eye.open(mc, g.guiWidth(), g.guiHeight(), true)) {
               Tracers.draw(mc, g, this.eye, this.prefs, this.scene, this.library.focused());
            }
         }
      });
      ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> this.isEnabled() && this.editing.leftClick(mc, clicks));
      ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> mc.execute(() -> {
         this.library.clearTemporary();
         if (this.prefs.all.resetProgressOnWorldJoin) {
            this.library.restartAll();
         }
      }));
      ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(this.library::clearTemporary));
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> this.library.close());
   }

   // ----- every tick -----

   private void tick(Minecraft mc) {
      this.library.tick();
      if (!this.isEnabled()) {
         if (this.editing.on()) {
            this.editing.set(false, null);
         }
         return;
      }
      this.editing.tick(mc);
      this.keys.tick(mc);
      this.actions.tick(mc);
      if (this.ticks++ % ZONE_TICKS == 0 || mc.level == null) {
         this.locate();
      }
      if (this.ticks % CLEAN_TICKS == 0) {
         long now = System.currentTimeMillis();
         this.library.removeTemporary(p -> p.until == Point.Until.TIME && p.expires > 0 && p.expires <= now);
      }
      if (mc.player == null || mc.level == null) {
         return;
      }
      this.walk(mc);
      this.roomTime(mc);
   }

   void locate() {
      boolean rooms = this.prefs.all.enabled;
      this.library.moved(Zones.here(), rooms ? RoomRoutes.hereId() : null, rooms ? RoomRoutes.here() : null, Dungeon.inBoss());
   }

   private void walk(Minecraft mc) {
      Walk.Rules rules = this.prefs.all.rules();
      Walk.Blocks blocks = new Walk.Blocks() {
         private BlockState at(int x, int y, int z) {
            return mc.level.getBlockState(new BlockPos(x, y, z));
         }

         @Override
         public Walk.Seen at(Point p) {
            return !mc.level.hasChunk(p.x() >> 4, p.z() >> 4) ? Walk.Seen.UNKNOWN : this.at(p.x(), p.y(), p.z()).isAir() ? Walk.Seen.GONE : Walk.Seen.THERE;
         }

         @Override
         public boolean open(Point p) {
            BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
            return mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty();
         }
      };
      long now = System.currentTimeMillis();
      for (Route r : List.copyOf(this.library.active())) {
         int secrets = r.walk.secrets();
         boolean changed = r.walk.mined(blocks, rules);
         changed |= r.walk.tick(mc.player.getX(), mc.player.getY(), mc.player.getZ(), now, rules, blocks);
         if (changed) {
            this.actions.after(r, r.walk.secrets() > secrets);
         }
      }
   }

   /** How long a dungeon room's route took. */
   private void roomTime(Minecraft mc) {
      if (!this.prefs.all.enabled || !Dungeon.inDungeon()) {
         this.roomStart.clear();
         this.roomDone.clear();
         return;
      }
      Route placed = this.library.placed();
      if (placed == null || placed.walk.showAll) {
         return;
      }
      Route r = placed.source;
      if (!placed.walk.finished()) {
         if (this.roomDone.remove(r)) {
            this.roomStart.remove(r);
         }
         this.roomStart.putIfAbsent(r, System.currentTimeMillis());
         return;
      }
      Long start = this.roomStart.remove(r);
      if (!this.roomDone.add(r) || start == null || !this.prefs.all.roomTimes) {
         return;
      }
      long took = Math.max(1, System.currentTimeMillis() - start);
      long best = this.prefs.roomTime(r.id, took);
      String text = RoomRoutes.name(r.zone()) + " " + seconds(took) + (best <= 0 ? "" : took < best ? ", new best" : ", best " + seconds(best));
      mc.gui.hud.setOverlayMessage(Component.literal(text), false);
   }

   private static String seconds(long ms) {
      return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
   }

   // ----- used by the menu, keys and commands -----

   static void play(SoundEvent sound, float pitch, float volume) {
      Look l = INSTANCE.prefs.all;
      ModSounds.play(sound, pitch, volume, l.soundVolume / 100F, l.soundPitch / 100F);
   }

   /** A line in chat from us: never searched for coordinates or codes. */
   static void tell(Component line) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.gui.hud.getChat().addClientSystemMessage(line);
      }
   }

   static void tell(String text, ChatFormatting color) {
      tell(Component.literal(text).withStyle(color));
   }

   /**
    * Adds a waypoint at a place in the world to the end of a route and tells you in chat.
    *
    * @param notTwice skip it when the last one is already there (a key pressed twice)
    */
   static Point add(Route r, int x, int y, int z, String name, int flags, boolean notTwice) {
      Point p = new Point(x, y, z);
      p.name = Texts.clean(name).strip();
      p.color = p.picked = INSTANCE.prefs.all.defaultWaypointColor;
      p.flags = flags;
      return add(r, p, notTwice);
   }

   static Point add(Route r, Point p, boolean notTwice) {
      Library library = INSTANCE.library;
      if (!Editing.canPlace(library, r)) {
         Editing.status("Enter this route's dungeon room to add or move waypoints.", ChatFormatting.YELLOW);
         return null;
      }
      String at = p.coords();
      Editing.store(library, r, p);
      if (notTwice && r.size() > 0 && r.get(r.size() - 1).at(p.x(), p.y(), p.z())) {
         return null;
      }
      r.add(p);
      library.edited(r);
      r.walk.placed(r.size() - 1);
      library.changed();
      added(r, r.size() - 1, at);
      return p;
   }

   private static void added(Route r, int i, String at) {
      MutableComponent line = Component.literal("Added ").withStyle(ChatFormatting.GRAY)
         .append(Component.literal("Waypoint " + r.label(i)).withStyle(ChatFormatting.AQUA)).append(" to ")
         .append(Component.literal("\"" + r.name + "\"").withStyle(ChatFormatting.GREEN)).append(" at (");
      String[] part = r.get(i).coords().split(" ");
      for (int k = 0; k < 3; k++) {
         line.append(Component.literal(part[k]).withStyle(ChatFormatting.YELLOW)).append(k < 2 ? ", " : ")");
      }
      if (INSTANCE.prefs.all.showWaypointChatShareButtons) {
         line.append(" ").append(share("All", "/ac " + at)).append(" ").append(share("Party", "/pc " + at));
      }
      tell(line);
   }

   private static Component share(String label, String command) {
      return Component.literal("[" + label + "]").withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
         .withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal("Send in " + label + " chat"))));
   }

   /** The block a new waypoint goes to when you add it where you stand. */
   static BlockPos under(Minecraft mc) {
      return BlockPos.containing(mc.player.getX(), INSTANCE.prefs.all.placeNewWaypointsBelowPlayer ? mc.player.getY() - 1.0E-5 : mc.player.getY(), mc.player.getZ());
   }

   Point addTemporary(int x, int y, int z, String name, String sender) {
      Look l = this.prefs.all;
      return this.addTemporary(x, y, z, name, sender, l.tempMode(), l.tempDefaultDurationSec);
   }

   Point addTemporary(int x, int y, int z, String name, String sender, Point.Until until, int seconds) {
      Point p = this.library.addTemporary(x, y, z, name, sender, until, System.currentTimeMillis() + seconds * 1000L, this.prefs.all.defaultWaypointColor);
      if (this.prefs.all.focusTempWaypoints) {
         this.library.focus(this.library.temporary(false), p);
      }
      return p;
   }

   /** From the mixins. */
   public static boolean rightClick(Minecraft mc) {
      return INSTANCE.editing != null && on() && INSTANCE.editing.rightClick(mc);
   }

   public static boolean scroll(double by) {
      return INSTANCE.editing != null && on() && INSTANCE.editing.scroll(Minecraft.getInstance(), by);
   }

   /** Whether the dungeon room has to be looked up for a route. */
   public static boolean wantsRooms() {
      return INSTANCE.library != null && on() && INSTANCE.prefs.all.enabled && (INSTANCE.editing.on() || INSTANCE.library.hasRoomRoutes());
   }

   // ----- the keys -----

   /** The menu that was open when the key closed it, and where. */
   private Screen left;
   private String leftAt = "";

   void toggleMenu() {
      Minecraft mc = Minecraft.getInstance();
      Screen back = this.left;
      this.left = null;
      if (back == null || back instanceof ListScreen && !this.leftAt.equals(this.library.hereOrUnknown())
         || back instanceof RouteScreen editor && !editor.exists()) {
         back = new ListScreen(null);
      }
      mc.gui.setScreen(back);
   }

   /** The open key pressed in one of our menus: puts it away until the key is pressed again. */
   boolean putAway(Screen screen, net.minecraft.client.input.KeyEvent e) {
      if (!this.keys.opens(e) || Keys.typing(screen)) {
         return false;
      }
      this.left = screen;
      this.leftAt = this.library.hereOrUnknown();
      Minecraft.getInstance().gui.setScreen(null);
      return true;
   }

   /** Asks for a name first, then adds the waypoint there. */
   void addNamed(BlockPos at, Vec3 exact) {
      Route r = this.library.targetOrNew(this.prefs.all.skipAheadMechanicEnabled);
      if (!Editing.canPlace(this.library, r)) {
         Editing.status("Enter this route's dungeon room to add or move waypoints.", ChatFormatting.YELLOW);
         return;
      }
      Minecraft.getInstance().gui.setScreen(new NameScreen(null, r, at, exact));
   }

   private void walked() {
      this.library.changed();
      this.library.refresh();
   }

   boolean skip() {
      boolean any = false;
      for (Route r : List.copyOf(this.library.active())) {
         if (r.size() > 0 && !r.all && !r.walk.finished()) {
            r.walk.skip(this.prefs.all.restartRouteWhenComplete);
            any = true;
         }
      }
      if (any) {
         this.walked();
      }
      return any;
   }

   boolean back() {
      boolean any = false;
      for (Route r : List.copyOf(this.library.active())) {
         any |= r.size() > 0 && !r.all && r.walk.back();
      }
      if (!any && !this.library.focused() && this.library.placed() != null) {
         any = this.library.placed().walk.back();
      }
      if (any) {
         this.walked();
      }
      return any;
   }

   void showNext(int n) {
      this.prefs.all.sequenceNextWaypointCount = Math.clamp(n, 0, 33);
      this.prefs.save();
   }

   String shownText(boolean next) {
      int n = next ? this.prefs.all.sequenceNextWaypointCount : this.prefs.all.sequencePreviousWaypointCount;
      return (next ? "Next waypoints: " : "Previous waypoints: ") + (n >= 33 ? "All" : n);
   }

   // ----- menus -----

   void openEditor(Route r, Point p) {
      RouteScreen screen = new RouteScreen(new ListScreen(null), r);
      if (p != null) {
         screen.select(r.indexOf(p));
      }
      Minecraft.getInstance().gui.setScreen(screen);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return this.library == null ? null : new ListScreen(parent);
   }
}
