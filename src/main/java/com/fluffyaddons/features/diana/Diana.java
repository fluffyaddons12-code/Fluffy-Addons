package com.fluffyaddons.features.diana;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/**
 * What every Mythological Ritual module shares: whether you are doing Diana right now, which burrow you clicked last, and
 * one reading of each chat message handed out as events. Everything is skipped while no Diana module is on.
 */
final class Diana {
   enum Mob {
      INQUISITOR("Minos Inquisitor", 'd', true, "inquisitor", "inquis", "inq"),
      KING("King Minos", '6', true, "king", "minos king"),
      MANTICORE("Manticore", '2', true, "manti", "core"),
      SPHINX("Sphinx", 'b', true, "sphynx"),
      CHAMPION("Minos Champion", '5', false, "champion", "champ"),
      MINOTAUR("Minotaur", 'c', false, "mino"),
      GAIA("Gaia Construct", 'a', false, "gaia"),
      LYNX("Siamese Lynxes", '3', false, "siamese lynx", "lynx", "lynxes", "bagheera", "azrael"),
      HUNTER("Minos Hunter", '9', false, "hunter"),
      BULL("Cretan Bull", 'e', false, "bull"),
      HARPY("Harpy", '7', false),
      NYMPH("Stranded Nymph", 'f', false, "nymph");

      final String label;
      final char code;
      final boolean rare;
      private final String[] aliases;

      Mob(String label, char code, boolean rare, String... aliases) {
         this.label = label;
         this.code = code;
         this.rare = rare;
         this.aliases = aliases;
      }

      String coloured() {
         return "§" + this.code + this.label;
      }

      /** Key of this mob's send / receive settings. */
      String key() {
         return this.name().toLowerCase(Locale.ROOT);
      }

      static Mob of(String name) {
         String n = name.trim().toLowerCase(Locale.ROOT);
         for (Mob m : values()) {
            if (n.equals(m.label.toLowerCase(Locale.ROOT))) return m;
            for (String a : m.aliases) if (n.equals(a)) return m;
         }
         return null;
      }

      /** The mob named somewhere in a longer text ("Minos Inquisitor!" or "[Lv750] King Minos"), or null. */
      static Mob in(String text) {
         String n = text.toLowerCase(Locale.ROOT);
         for (Mob m : values()) if (n.contains(m.label.toLowerCase(Locale.ROOT))) return m;
         return null;
      }
   }

   /** Diana chat events. {@code pos} is the burrow block you clicked, or null if it isn't known. */
   interface Listener {
      /** A burrow was finished: step k of n (k == n ends the chain). */
      default void burrow(int k, int n, BlockPos pos) {
      }

      default void mob(Mob mob, BlockPos pos) {
      }

      /** Coins (item null) or an item dug out of a treasure burrow. */
      default void treasure(String item, long coins, BlockPos pos) {
      }

      /** A mob's drop: its plain name and the whole message. */
      default void drop(String name, Component message, boolean lootShare) {
      }

      /** You cocooned a Diana mob: the same one hatches again a little later. */
      default void cocoon(Mob mob) {
      }

      /** A rare mob near you died, yours or somebody else's. */
      default void rareDied(RareMobs.Seen mob) {
      }

      default void death() {
      }

      /** "Poof! You have cleared your griffin burrows!" */
      default void cleared() {
      }

      default void world() {
      }

      default void chat(String plain, Component message) {
      }
   }

   static final List<Listener> LISTENERS = new ArrayList<>();
   private static final List<Feature> MODULES = new ArrayList<>();
   private static final Pattern STEP = Pattern.compile("\\((\\d+)/(\\d+)\\)");
   private static final Pattern MOB = Pattern.compile("^[A-Z][A-Za-z ]{1,14}! You dug out (?:an? )?(.+?)!$");
   private static final Pattern COINS = Pattern.compile("^Wow! You dug out ([\\d,]+) coins!$");
   private static final Pattern DUG_ITEM = Pattern.compile("^RARE DROP! You dug out (?:an? )?(.+?)!$");
   private static final Pattern DROP = Pattern.compile("^(?:[A-Z]+ )*DROP! (.+?)(?: \\(\\+[^)]*Magic Find\\))?$");
   /** Clicks stay the dig's origin for this long: the answer can be late. */
   private static final long CLICK_MS = 4000L;

   /** On the Hub with at least one Diana module on. */
   static boolean hub;
   /** On the Hub with a spade in your hotbar: you are doing Diana. */
   static boolean doing;
   /** When the spade came into your hand, or 0 while you hold something else. */
   static long heldSince;
   static BlockPos clicked;
   static long clickedAt;
   /** When you last got loot share, from chat or from a mob you did enough damage to. */
   private static long lootShareAt;
   private static final List<Object[]> CLICKS = new ArrayList<>();
   private static ClientLevel level;
   private static boolean ready;
   private static int tick;

   private Diana() {
   }

   /** Registers the shared hooks once; each module calls this from init. */
   static void init(Feature module) {
      MODULES.add(module);
      if (ready) return;
      ready = true;
      ClientTickEvents.END_CLIENT_TICK.register(Diana::onTick);
      ChatBus.listen((message, overlay) -> {
         if (!overlay && hub) onChat(message);
      });
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !doing || !hidden(message));
      AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
         click(pos);
         return InteractionResult.PASS;
      });
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         click(hit.getBlockPos());
         return InteractionResult.PASS;
      });
   }

   static boolean isSpade(ItemStack s) {
      if (s == null || s.isEmpty()) return false;
      String id = ItemData.id(s);
      return id.equals("ANCESTRAL_SPADE") || id.equals("ARCHAIC_SPADE") || id.equals("DEIFIC_SPADE");
   }

   private static void onTick(Minecraft mc) {
      if (mc.level != level) {
         level = mc.level;
         hub = false;
         doing = false;
         heldSince = 0L;
         CLICKS.clear();
         for (Listener l : LISTENERS) l.world();
      }
      if (mc.player == null || mc.level == null) return;
      if (++tick % 10 == 0) {
         boolean any = false;
         for (Feature f : MODULES) {
            if (f.isEnabled()) {
               any = true;
               break;
            }
         }
         hub = any && Skyblock.inSkyblock() && Skyblock.island().equals("Hub");
         boolean spade = false;
         for (int i = 0; hub && i < 9 && !spade; i++) spade = isSpade(mc.player.getInventory().getItem(i));
         doing = spade;
      }
      if (!doing) {
         heldSince = 0L;
      } else if (!isSpade(mc.player.getMainHandItem())) {
         heldSince = 0L;
      } else if (heldSince == 0L) {
         heldSince = System.currentTimeMillis();
      }
   }

   private static void click(BlockPos pos) {
      if (!doing || heldSince == 0L) return;
      long now = System.currentTimeMillis();
      clicked = pos.immutable();
      clickedAt = now;
      CLICKS.removeIf(c -> now - (long)c[1] > CLICK_MS || c[0].equals(clicked));
      CLICKS.add(new Object[]{clicked, now});
   }

   /** Blocks you hit with the spade in the last few seconds: the ones a new arrow can start at. */
   static List<BlockPos> recentClicks() {
      long now = System.currentTimeMillis();
      List<BlockPos> out = new ArrayList<>(CLICKS.size());
      for (Object[] c : CLICKS) if (now - (long)c[1] <= CLICK_MS) out.add((BlockPos)c[0]);
      return out;
   }

   /** The burrow a dig message is about: the last block you hit that is known to be one, else simply the last block. */
   static BlockPos dug() {
      if (clicked == null || System.currentTimeMillis() - clickedAt > CLICK_MS) return null;
      List<BlockPos> clicks = recentClicks();
      for (int i = clicks.size() - 1; i >= 0; i--) if (BurrowGuesser.isBurrow(clicks.get(i))) return clicks.get(i);
      return clicked;
   }

   private static void onChat(Component message) {
      // One message can hold several lines; Diana's own are always single.
      String s = PlainText.of(message);
      String t = s.trim();
      if (t.startsWith("LOOT SHARE") && t.contains(" for assisting ")) lootShared();
      for (Listener l : LISTENERS) l.chat(t, message);
      if (t.startsWith("CAUGHT!") && t.contains("You cocooned")) {
         Mob mob = Mob.in(t);
         if (mob != null) for (Listener l : LISTENERS) l.cocoon(mob);
         return;
      }
      if (s.startsWith(" ☠ You ")) {
         for (Listener l : LISTENERS) l.death();
         return;
      }
      if (t.startsWith("Poof! You have cleared your griffin burrows")) {
         for (Listener l : LISTENERS) l.cleared();
         return;
      }
      if (t.startsWith("You dug out a Griffin Burrow!") || t.startsWith("You finished the Griffin burrow chain!")) {
         Matcher m = STEP.matcher(t);
         boolean end = t.startsWith("You finished");
         int k = 1;
         int n = end ? 1 : 4;
         if (m.find()) {
            k = Integer.parseInt(m.group(1));
            n = Integer.parseInt(m.group(2));
         }
         if (end) k = n;
         BlockPos pos = dug();
         for (Listener l : LISTENERS) l.burrow(k, n, pos);
         return;
      }
      Matcher m = COINS.matcher(t);
      if (m.matches()) {
         long coins = Long.parseLong(m.group(1).replace(",", ""));
         for (Listener l : LISTENERS) l.treasure(null, coins, dug());
         return;
      }
      m = DUG_ITEM.matcher(t);
      if (m.matches()) {
         for (Listener l : LISTENERS) l.treasure(m.group(1), 0L, dug());
         return;
      }
      m = MOB.matcher(t);
      if (m.matches()) {
         Mob mob = Mob.of(m.group(1));
         if (mob != null) for (Listener l : LISTENERS) l.mob(mob, dug());
         return;
      }
      m = DROP.matcher(t);
      if (!m.matches()) return;
      RareMobs.update();
      for (Listener l : LISTENERS) l.drop(m.group(1).trim(), message, gotShare());
   }

   static boolean gotShare() {
      return now() - lootShareAt < 2500L;
   }

   static void lootShared() {
      lootShareAt = now();
   }

   /** Chat lines you turned off in the settings of the module they belong to. The modules still read them. */
   private static boolean hidden(Component message) {
      String t = PlainText.trimmed(message);
      if (BurrowGuesser.INSTANCE.isEnabled()) {
         if (Opts.b("dianaburrows", "hideBurrows", false)
            && (t.startsWith("You dug out a Griffin Burrow!") || t.startsWith("You finished the Griffin burrow chain!") || t.startsWith("Defeat all the burrow defenders"))) return true;
         if (Opts.b("dianaburrows", "hideSpade", false)
            && (t.startsWith("Follow the arrows") || t.equals("There are blocks in the way!") || t.startsWith("Couldn't find an appropriate burrow") || (heldSince != 0L && t.startsWith("This ability is on cooldown")))) return true;
      }
      if (DianaMobs.INSTANCE.isEnabled() && Opts.b("dianamobs", "hideMobs", false)
         && (MOB.matcher(t).matches() || (t.startsWith("Your ") && t.contains("strayed too far from it's burrow")))) return true;
      if (DianaProfit.INSTANCE.isEnabled()) {
         boolean small = Opts.b("dianaprofit", "hideSmall", false);
         boolean drops = Opts.b("dianaprofit", "hideDrops", false);
         if (!small && !drops) return false;
         if (small && COINS.matcher(t).matches()) return true;
         DianaDrops.Drop d = DianaDrops.read(t);
         if (d == null) return false;
         boolean common = d.id().equals("GRIFFIN_FEATHER") || d.id().equals("MYTHOS_FRAGMENT");
         return common ? small : drops && t.contains("DROP! ");
      }
      return false;
   }

   // ---------------------------------------------------------------- small helpers

   static long now() {
      return System.currentTimeMillis();
   }

   /** A big title in the middle of the screen with an optional second line. */
   static void title(String title, String subtitle, int ticks) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         mc.gui.hud.setTimes(0, ticks, 10);
         mc.gui.hud.setSubtitle(Component.literal(subtitle));
         mc.gui.hud.setTitle(Component.literal(title));
      });
   }

   static void ding(float pitch) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch)));
   }

   /** 5780 -> 5.8k, 950 -> 950, 1200000000 -> 1.2B. */
   static String num(double v) {
      String sign = v < 0 ? "-" : "";
      v = Math.abs(v);
      if (v < 1000.0) return sign + String.format(Locale.ROOT, "%.0f", v);
      String[] unit = {"k", "m", "B", "T"};
      int i = -1;
      while (v >= 999.95 && i < unit.length - 1) {
         v /= 1000.0;
         i++;
      }
      String s = String.format(Locale.ROOT, i >= 2 ? "%.2f" : "%.1f", v);
      if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
      return sign + s + unit[i];
   }

   static String time(long ms) {
      long s = Math.max(0L, ms / 1000L);
      if (s >= 86400L) return s / 86400L + "d " + s / 3600L % 24L + "h " + s / 60L % 60L + "m";
      if (s >= 3600L) return s / 3600L + "h " + s / 60L % 60L + "m";
      if (s >= 60L) return s / 60L + "m " + s % 60L + "s";
      return s + "s";
   }
}
