package com.fluffyaddons.features.diana;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.util.Chat;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Diana Rare Mob Alert: tells you when you dig out a rare mob, sends its coordinates for the mobs you picked, and turns
 * other players' coordinates into waypoints for the mobs you want to hear about.
 */
public final class RareMobAlert extends Feature {
   public static final RareMobAlert INSTANCE = new RareMobAlert();
   private static final String ID = "dianararemobs";
   private static final String[] CHANNELS = {"Party", "All chat", "Guild", "Co-op"};
   private static final String[] COMMANDS = {"pc", "ac", "gc", "cc"};
   /** Sender, then coordinates in any of the usual shapes ("x: 1 y: 2 z: 3", "x: 1, y: 2, z: 3 | Mob"), then the rest. */
   private static final Pattern COORDS = Pattern.compile("^(.+?): .*?\\bx: ?(-?\\d+)(?:\\.\\d+)?,? ?y: ?(-?\\d+)(?:\\.\\d+)?,? ?z: ?(-?\\d+)(?:\\.\\d+)?(.*)$");
   /** The way old party mods write it: "A MINOS INQUISITOR has spawned near [Foraging Island] at Coords 1 2 -3". */
   private static final Pattern SPAWNED = Pattern.compile("^(.+?): A (.+?) has spawned near .* at Coords (-?\\d+) (-?\\d+) (-?\\d+)\\b.*$", Pattern.CASE_INSENSITIVE);
   private static final Pattern BRACKETS = Pattern.compile("\\[[^]]*]");
   private static final Pattern NAME = Pattern.compile("\\w{2,16}");
   private static final Pattern DEAD = Pattern.compile("^(.+?): .*(?:mob|inquisitor|king minos|manticore|sphinx).{0,20}\\bdead\\b.*$", Pattern.CASE_INSENSITIVE);

   private static final class Mark {
      final Vec3 pos;
      /** Null when the message didn't name one. */
      final Diana.Mob mob;
      final String sender;
      final long at = System.currentTimeMillis();

      Mark(Vec3 pos, Diana.Mob mob, String sender) {
         this.pos = pos;
         this.mob = mob;
         this.sender = sender;
      }

      String name() {
         return this.mob == null ? "§dRare Mob" : this.mob.coloured();
      }
   }

   private final List<Mark> marks = new ArrayList<>();
   private static volatile Map<Integer, Integer> glowing = Map.of();
   private KeyMapping shareKey;
   private Diana.Mob lastMob;
   private BlockPos lastPos;
   private long lastAt;
   /** The mob whose coordinates went to the party last, so its death can be told too. */
   private Diana.Mob shared;
   private int tick;
   /** The same coordinates written the way SkyHanni and SBO read them, waiting to be sent. */
   private String plain;
   private long plainAt;

   private RareMobAlert() {
      super(ID, "Diana Rare Mob Alert", "Alerts you to rare Diana mobs, sends the coordinates of the mobs you pick and shows other people's as waypoints", Category.EVENTS, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFFFF77DD;
   }

   private static boolean b(String key, boolean def) {
      return Opts.b(ID, key, def);
   }

   /** Where the newest shared rare mob is, for Diana Warp. */
   static Vec3 target() {
      if (!INSTANCE.isEnabled() || INSTANCE.marks.isEmpty()) return null;
      return INSTANCE.marks.get(INSTANCE.marks.size() - 1).pos;
   }

   /** Burrows step aside while somebody's rare mob is up. */
   static boolean focusing() {
      return !INSTANCE.marks.isEmpty() && INSTANCE.isEnabled() && b("focus", false);
   }

   /** RGB glow colour, or -1. Called from the glow mixin for every entity. */
   public static int glowColor(Entity e) {
      Map<Integer, Integer> m = glowing;
      Integer c = m.isEmpty() ? null : m.get(e.getId());
      return c == null ? RareMobHelper.lynxGlow(e) : c;
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.clear();
   }

   private void clear() {
      this.marks.clear();
      this.plain = null;
      this.shared = null;
      glowing = Map.of();
   }

   @Override
   public void init() {
      Diana.init(this);
      RareMobs.init(this);
      this.shareKey = KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.fluffyaddons.diana.share", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      Diana.LISTENERS.add(new Diana.Listener() {
         @Override
         public void mob(Diana.Mob mob, BlockPos pos) {
            if (RareMobAlert.this.isEnabled()) RareMobAlert.this.onDug(mob, pos);
         }

         @Override
         public void chat(String plain, net.minecraft.network.chat.Component message) {
            if (RareMobAlert.this.isEnabled()) RareMobAlert.this.onChat(plain);
         }

         @Override
         public void rareDied(RareMobs.Seen mob) {
            if (RareMobAlert.this.isEnabled()) RareMobAlert.this.onDied(mob);
         }

         @Override
         public void world() {
            RareMobAlert.this.clear();
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (Diana.hub && !this.marks.isEmpty() && this.isEnabled()) this.render(ctx);
      });
      PanelHud.register(this, "Diana Rare Mob", "raremob", 4, 66, 13, () -> Diana.hub, this::panel);
   }

   // ---------------------------------------------------------------- sending

   private void onDug(Diana.Mob mob, BlockPos pos) {
      Minecraft mc = Minecraft.getInstance();
      this.lastMob = mob;
      this.lastPos = pos != null ? pos : mc.player == null ? null : mc.player.blockPosition();
      this.lastAt = Diana.now();
      if (mob.rare && b("alert", true)) {
         Diana.title("§" + mob.code + "§l" + mob.label, "§fYou dug it out!", 40);
         if (b("sound", true)) DianaSounds.play(ID, "ownSound", DianaSounds.PLING, 1.0);
      }
      if (Opts.b(ID, "send_" + mob.key(), mob.rare)) this.share();
   }

   /** Its waypoint is done, here and for the party members you called. */
   private void onDied(RareMobs.Seen s) {
      Vec3 at = s.body.position();
      this.marks.removeIf(k -> k.pos.distanceTo(at) < 40.0);
      if (!s.own || s.mob != this.shared) return;
      this.shared = null;
      // The words SkyHanni looks for to take the waypoint away.
      if (b("died", true)) Chat.command("pc Rare Diana Mob dead!");
   }

   /** Fluffy Addons - x: 10 y: 72 z: -40 || Minos Inquisitor */
   private void share() {
      if (this.lastPos == null || this.lastMob == null) return;
      int ch = Math.max(0, Math.min(COMMANDS.length - 1, Opts.i(ID, "channel", 0)));
      int x = this.lastPos.getX();
      int y = this.lastPos.getY() + 1;
      int z = this.lastPos.getZ();
      Chat.command(COMMANDS[ch] + " Fluffy Addons - x: " + x + " y: " + y + " z: " + z + " || " + this.lastMob.label);
      // SkyHanni and SBO only read a party message that starts with the coordinates, and only rare mobs. A moment
      // later, because Hypixel drops messages sent too fast.
      if (ch == 0 && this.lastMob.rare) this.shared = this.lastMob;
      if (ch == 0 && this.lastMob.rare && b("plain", true)) {
         this.plain = "pc x: " + x + ", y: " + y + ", z: " + z + " | " + this.lastMob.label;
         this.plainAt = Diana.now() + 1200L;
      }
   }

   // ---------------------------------------------------------------- receiving

   private void onChat(String t) {
      if (t.startsWith("You are not ") && t.contains("in a party")) {
         this.plain = null;
         this.shared = null;
      }
      if (!b("receive", true)) return;
      if (t.indexOf("x:") > 0) {
         Matcher m = COORDS.matcher(t);
         if (m.matches()) this.onCoords(m.group(1), m.group(2), m.group(3), m.group(4), m.group(5));
      } else if (t.contains(" at Coords ")) {
         Matcher m = SPAWNED.matcher(t);
         if (m.matches()) this.onCoords(m.group(1), m.group(3), m.group(4), m.group(5), m.group(2));
      } else if (!this.marks.isEmpty() && t.contains("dead")) {
         Matcher m = DEAD.matcher(t);
         if (!m.matches()) return;
         String who = sender(m.group(1));
         this.marks.removeIf(k -> k.sender.equals(who));
      }
   }

   /** The player's name out of "Party > [MVP+] Name", "[312] Name" or "Guild > Name [Officer]". */
   private static String sender(String header) {
      Matcher m = NAME.matcher(BRACKETS.matcher(header).replaceAll(" "));
      String last = "";
      while (m.find()) last = m.group();
      return last;
   }

   private void onCoords(String header, String sx, String sy, String sz, String name) {
      Minecraft mc = Minecraft.getInstance();
      String who = sender(header);
      // Not your own, also not the ones you whisper to somebody.
      if (mc.player == null || who.isEmpty() || header.startsWith("To ") || who.equals(mc.player.getGameProfile().name())) return;
      int from = Opts.i(ID, "from", 0);
      boolean party = header.startsWith("Party >");
      boolean known = party || header.startsWith("Guild >") || header.startsWith("Co-op >") || header.startsWith("From ");
      if ((from == 2 && !party) || (from == 1 && !known)) return;
      String rest = name.replace("|", " ").trim();
      Diana.Mob mob = Diana.Mob.in(rest);
      if (mob == null) mob = Diana.Mob.of(rest);
      if (mob == null && !rest.isEmpty() && rest.toLowerCase(java.util.Locale.ROOT).contains("inquis")) mob = Diana.Mob.INQUISITOR;
      String key = mob == null ? "none" : mob.rare ? mob.key() : "other";
      if (!Opts.b(ID, "get_" + key, true)) return;
      double x = Integer.parseInt(sx) + 0.5;
      double y = Integer.parseInt(sy);
      double z = Integer.parseInt(sz) + 0.5;
      // Only places on the Hub can be a Diana mob.
      if (x < -300 || x > 220 || y < 40 || y > 220 || z < -260 || z > 220) return;
      Mark mark = new Mark(new Vec3(x, y, z), mob, who);
      boolean again = this.marks.removeIf(k -> k.sender.equals(who) && k.mob == mark.mob && k.pos.distanceToSqr(mark.pos) < 100.0);
      this.marks.add(mark);
      if (this.marks.size() > 8) this.marks.remove(0);
      if (again) return;
      if (b("alertOthers", true)) Diana.title(mark.name(), "§7from §f" + who, 40);
      if (b("sound", true)) DianaSounds.play(ID, "otherSound", DianaSounds.PLING, 1.4);
   }

   // ---------------------------------------------------------------- tracking

   private void onTick(Minecraft mc) {
      if (this.shareKey == null || mc.player == null || !Diana.hub || !this.isEnabled()) return;
      while (this.shareKey.consumeClick()) {
         if (this.lastMob == null || Diana.now() - this.lastAt > 300_000L) HudMessage.show("§cNo mob dug out in the last 5 minutes");
         else this.share();
      }
      if (this.plain != null && Diana.now() >= this.plainAt) {
         Chat.command(this.plain);
         this.plain = null;
      }
      if (++this.tick % 10 != 0) return;
      long life = (long)(Opts.n(ID, "life", 75) * 1000.0);
      long now = Diana.now();
      Vec3 me = mc.player.position();
      this.marks.removeIf(k -> now - k.at > life || k.pos.distanceToSqr(me) < 36.0);
      Map<Integer, Integer> glow = new HashMap<>();
      if (b("glow", true)) for (RareMobs.Seen s : RareMobs.AROUND) glow.put(s.body.getId(), colour(s.mob));
      glowing = glow;
   }

   static int colour(Diana.Mob m) {
      return switch (m) {
         case KING -> 0xFFAA00;
         case MANTICORE -> 0x4CD964;
         case SPHINX -> 0x55FFFF;
         default -> 0xFF77DD;
      };
   }

   // ---------------------------------------------------------------- drawing

   private void render(LevelRenderContext ctx) {
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      Minecraft mc = Minecraft.getInstance();
      double life = Opts.n(ID, "life", 75) * 1000.0;
      boolean left = b("left", true);
      boolean beam = b("beam", true);
      for (Mark k : this.marks) {
         int c = 0xFF000000 | (k.mob == null ? 0xFF77DD : colour(k.mob));
         double d = k.pos.distanceTo(cam);
         if (d < 90.0) {
            AABB a = new AABB(k.pos.x - 0.5, k.pos.y - 1.0, k.pos.z - 0.5, k.pos.x + 0.5, k.pos.y, k.pos.z + 0.5);
            WorldBoxes.filled(ctx, a, c & 0xFFFFFF | 0x50000000, true);
            WorldBoxes.outline(ctx, a, c, 3.0F, true);
         }
         BurrowGuesser.label(ctx, cam, k.pos.add(0.0, 1.4, 0.0), k.name() + " §7(" + k.sender + ")", "§f" + Math.round(d) + "m" + (left ? " §7" + this.left(k, life) + " left" : ""));
         if (beam) BurrowGuesser.beam(ctx, cam, k.pos, c);
      }
      if (b("line", true) && mc.player != null) {
         Mark k = this.marks.get(this.marks.size() - 1);
         Vec3 from = mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(mc.player.getLookAngle());
         WorldBoxes.line(ctx, from, BurrowGuesser.clamp(cam, k.pos, 90.0), 0xFF000000 | (k.mob == null ? 0xFF77DD : colour(k.mob)), 2.5F, true);
      }
   }

   /** Rare mobs are gone 75 seconds after they were dug out. */
   private String left(Mark k, double life) {
      return Diana.time((long)Math.max(0.0, life - (Diana.now() - k.at)));
   }

   private PanelHud.Panel panel(boolean preview) {
      if (preview) {
         return new PanelHud.Panel("Minos Inquisitor").row("From", "Steve").row("Health", "21.4M / 40M", null, 0xFFFF7B7B).row("Loot share", "Done", null, PanelHud.GOOD);
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return null;
      RareMobs.Seen s = RareMobs.nearest(mc.player);
      if (s != null) {
         PanelHud.Panel p = new PanelHud.Panel(s.mob.label);
         if (!s.health.isEmpty()) p.row("Health", s.health, null, 0xFFFF7B7B);
         double d = Math.sqrt(s.body.distanceToSqr(mc.player));
         if (s.own) p.row("Dug out", RareMobHelper.seconds(Diana.now() - s.dugAt) + " ago");
         else if (d > RareMobs.SHARE_RANGE) p.row("Loot share", Math.round(d - RareMobs.SHARE_RANGE) + "m too far", null, PanelHud.WARN);
         else if (s.secured()) p.row("Loot share", "Done", null, PanelHud.GOOD);
         else p.row("Loot share", s.damage > 0.0 ? RareMobHelper.progress(s) + "% there" : "Hit it!", null, PanelHud.WARN);
         return p;
      }
      if (this.marks.isEmpty()) return null;
      Mark k = this.marks.get(this.marks.size() - 1);
      PanelHud.Panel p = new PanelHud.Panel(k.mob == null ? "Rare Mob" : k.mob.label);
      p.row("From", k.sender);
      p.row("Distance", Math.round(k.pos.distanceTo(mc.player.position())) + "m");
      p.row("Gone in", this.left(k, Opts.n(ID, "life", 75) * 1000.0));
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.toggle("alert", "Title when you dig out a rare mob", true)
            .toggle("sound", "Sounds", true)
            .toggle("glow", "Glow on rare mobs", true);
         DianaSounds.options(s, ID, "ownSound", "Your mob sound", DianaSounds.PLING, 1.0);
         DianaSounds.options(s, ID, "otherSound", "Shared mob sound", DianaSounds.PLING, 1.4);
         s.header("Send coordinates for")
            .dropdown("channel", "Send to", CHANNELS, 0)
            .toggle("plain", "2nd line for SkyHanni and SBO", true)
            .toggle("died", "Tell your party when it's dead", true)
            .key("Share last mob key", this.shareKey);
         for (Diana.Mob m : Diana.Mob.values()) s.toggle("send_" + m.key(), m.label, m.rare);
         s.header("Receive coordinates")
            .toggle("receive", "Show other people's coordinates", true)
            .dropdown("from", "Read them from", new String[]{"Every chat", "Party, guild, co-op, messages", "Party only"}, 0);
         for (Diana.Mob m : Diana.Mob.values()) if (m.rare) s.toggle("get_" + m.key(), m.label, true);
         s.toggle("get_other", "Other Diana mobs", true)
            .toggle("get_none", "Coordinates without a mob name", true)
            .toggle("alertOthers", "Title when one comes in", true)
            .toggle("line", "Line to the newest one", true)
            .toggle("beam", "Beacon beam", true)
            .toggle("left", "Show how long it has left", true)
            .toggle("focus", "Hide burrows while one is up", false)
            .slider("life", "Keep waypoints for", 15, 180, 5, 75, v -> Math.round(v) + "s")
            .header("HUD");
         PanelHud.options(s, "raremob", 13);
      });
   }
}
