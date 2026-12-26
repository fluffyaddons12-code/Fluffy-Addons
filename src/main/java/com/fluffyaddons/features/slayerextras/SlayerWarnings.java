package com.fluffyaddons.features.slayerextras;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.tunnelmaps.Area;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;

/**
 * Slayer Warnings. Wrong quest: you attack a slayer mob in another slayer's area. Broken Hyperion: Wither Impact keeps
 * being cast among mobs while neither the quest nor the Combat XP on the action bar moves (a Hypixel bug that a melee
 * kill fixes).
 */
public final class SlayerWarnings extends Feature {
   public static final SlayerWarnings INSTANCE = new SlayerWarnings();
   private static final Pattern COMBAT_XP = Pattern.compile("\\+[\\d,.]+ Combat \\(");
   private static final long WRONG_EVERY_MS = 10_000L, BROKEN_EVERY_MS = 20_000L, BROKEN_AFTER_MS = 4_000L;

   /** Where each slayer's mobs live, by the sidebar's location line. */
   private static final String[][] AREAS = {
      {"Graveyard", "Coal Mine"}, {"Spider Mound", "Arachne"}, {"Ruins", "Howling Cave"},
      {"The End", "Void Sepulture", "Zealot Bruiser", "Dragon's Nest"}, {"Stronghold", "Smoldering Tomb"}
   };

   public static final class Cfg {
      private static Cfg instance;
      public Bubble.Style bubble = style();
      public HudPos pos = new HudPos(0.40F, 0.20F);

      static Bubble.Style style() {
         Bubble.Style s = new Bubble.Style();
         s.seconds = 4.0F;
         return s;
      }

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("slayerwarnings", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("slayerwarnings", this);
      }
   }

   private final Bubble bubble = new Bubble(() -> Cfg.get().bubble, () -> Cfg.get().pos).withDetail("This is a Revenant area");
   private long wrongAt, brokenAt;
   /** Wither Impact casts since the last sign of XP, and when the first one was. */
   private int casts;
   private long firstCast, lastCast;
   private String progress = "";

   private SlayerWarnings() {
      super("slayerwarnings", "Slayer Warnings", "Warns when your slayer quest does not fit the area you fight in, and when your Hyperion stops giving kills", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "⚠";
   }

   @Override
   public void init() {
      this.bubble.register("Slayer warnings", "slayer_warnings", this::isEnabled, () -> Cfg.get().save(), "Wrong slayer quest", "", new HudPos(0.40F, 0.20F));
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
         if (level.isClientSide() && this.isEnabled()) this.wrongQuest(entity);
         return InteractionResult.PASS;
      });
      UseItemCallback.EVENT.register((player, level, hand) -> {
         if (level.isClientSide() && this.isEnabled() && Skyblock.inSkyblock()
            && ItemData.lore(player.getItemInHand(hand)).stream().anyMatch(l -> l.contains("Wither Impact"))) this.cast();
         return InteractionResult.PASS;
      });
      ChatBus.listen((message, overlay) -> {
         if (!this.isEnabled() || this.casts == 0 && !overlay) return;
         String s = PlainText.trimmed(message);
         // Without mana nothing was cast.
         if (overlay && (COMBAT_XP.matcher(s).find() || s.contains("NOT ENOUGH MANA"))) this.casts = 0;
      });
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.player == null || this.casts == 0 || Ticks.now() % 10 != 0) return;
         this.checkBroken(SlayerQuest.read(), System.currentTimeMillis());
      });
   }

   /** The slayer whose area this is, or -1. */
   static int areaType(String area) {
      for (int i = 0; i < AREAS.length; i++) {
         for (String a : AREAS[i]) {
            if (area.contains(a)) return i;
         }
      }
      return -1;
   }

   /** Whether this is the kind of mob that slayer is fought on. */
   private static boolean isMob(int type, Entity e) {
      return switch (type) {
         case 0 -> e instanceof Zombie;
         case 1 -> e instanceof Spider;
         case 2 -> e instanceof Wolf;
         case 3 -> e instanceof EnderMan;
         case 4 -> e instanceof Blaze;
         default -> false;
      };
   }

   private void wrongQuest(Entity mob) {
      long now = System.currentTimeMillis();
      if (now - this.wrongAt < WRONG_EVERY_MS || !Opts.b(this.id, "wrong", true) || !Skyblock.inSkyblock()) return;
      int here = areaType(Area.current());
      if (here < 0 || !isMob(here, mob)) return;
      SlayerQuest q = SlayerQuest.read();
      if (q == null || q.type() == here) return;
      this.wrongAt = now;
      String mine = SlayerQuest.NAMES[q.type()], theirs = SlayerQuest.NAMES[here];
      this.warn("Wrong slayer quest", Cfg.get().bubble.details ? "This is a " + theirs + " area" : "", "§cWrong slayer quest: you have §e" + mine + "§c, this is a §e" + theirs + "§c area.");
   }

   private void cast() {
      Minecraft mc = Minecraft.getInstance();
      // Wrong quest also counts for mage fighters, who never hit anything.
      Entity target = null;
      int here = areaType(Area.current());
      boolean mobs = false;
      for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(10.0),
         e -> e instanceof LivingEntity l && l.isAlive() && !(e instanceof ArmorStand) && !(e instanceof Player))) {
         mobs = true;
         if (isMob(here, e)) {
            target = e;
            break;
         }
      }
      if (target != null) this.wrongQuest(target);
      if (!mobs || !Opts.b(this.id, "broken", true)) return;
      long now = System.currentTimeMillis();
      // A pause in casting starts the count again.
      if (this.casts == 0 || now - this.lastCast > 8_000L) {
         this.casts = 0;
         this.firstCast = now;
         SlayerQuest q = SlayerQuest.read();
         this.progress = q == null ? "" : q.progress();
      }
      this.lastCast = now;
      this.casts++;
   }

   private void checkBroken(SlayerQuest q, long now) {
      // Only while grinding: a boss gives nothing until it dies.
      if (q == null || q.boss() || q.progress().isEmpty() || !q.progress().equals(this.progress)) {
         this.casts = 0;
         return;
      }
      if (this.casts < Opts.i(this.id, "casts", 6) || now - this.firstCast < BROKEN_AFTER_MS || now - this.brokenAt < BROKEN_EVERY_MS) return;
      this.brokenAt = now;
      this.casts = 0;
      this.warn("Hyperion may be broken", "Kill a mob with a melee hit",
         "§cYour Hyperion may be broken: no slayer XP from the last casts. Kill a mob with a melee hit.");
   }

   private void warn(String title, String sub, String chat) {
      this.bubble.show(title, sub);
      if (Opts.b(this.id, "chat", true)) Chat.mod(chat);
      ModSounds.play(this.id, SoundEvents.NOTE_BLOCK_PLING.value(), 0.6F, 1.0F);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
            .toggle("wrong", "Wrong slayer quest", true)
            .toggle("broken", "Broken Hyperion", true)
            .slider("casts", "Casts without XP before warning", 3, 15, 1, 6, v -> String.valueOf((int) v))
            .toggle("chat", "Also write it in chat", true)
            .button("Test", "Show", () -> this.bubble.show("Hyperion may be broken", "Kill a mob with a melee hit"))
            .toggle("Say which area you are in", () -> Cfg.get().bubble.details, v -> Cfg.get().bubble.details = v)
            .bubble(Cfg.get().bubble))
         .onSave(() -> Cfg.get().save()).onReset(() -> Cfg.get().bubble = Cfg.style());
   }
}
