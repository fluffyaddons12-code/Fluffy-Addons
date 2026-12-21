package com.fluffyaddons.features.bobber;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Items;

/** Nearby Counter: players in Legion range and fishing hooks in Bobbin' Time range, with the bonus your armor gets from them. */
public final class NearbyCounter extends Feature {
   public static final NearbyCounter INSTANCE = new NearbyCounter();
   private static final String ID = "nearbycounter";
   private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final String[] WHEN = {"Always", "Rod in hotbar", "Wearing the enchant"};
   /** Both enchants reach 30 blocks. */
   private static final double RANGE_SQ = 30.0 * 30.0;
   private static final int MAX_PLAYERS = 20;
   private static final int MAX_HOOKS = 5;
   /** Legion gives 0.07% per level and player, Bobbin' Time 0.2% per level and hook, on each armor piece. */
   private static final double LEGION_PER_LEVEL = 0.07;
   private static final double BOBBIN_PER_LEVEL = 0.2;
   private static final int SCAN_TICKS = 10;

   private int ticks;
   /** Rebuilt by each scan, so drawing does no work. Empty = hidden. */
   private List<String> lines = List.of();

   private NearbyCounter() {
      super(ID, "Nearby Counter", "Counts the players (Legion) and fishing hooks (Bobbin' Time) within 30 blocks, and shows the bonus you get", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "⚓";
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos pos = new HudPos(0.01F, 0.45F);

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load(ID, Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (++this.ticks < SCAN_TICKS) return;
         this.ticks = 0;
         this.lines = this.isEnabled() && mc.player != null && mc.level != null && Skyblock.inSkyblock() ? scan(mc) : List.of();
      });
      TextHud.register("Nearby Counter", ID, () -> Cfg.get().pos, new HudPos(0.01F, 0.45F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 60,
         preview -> preview ? build(12, 3, 20, 20, true, true) : this.lines);
   }

   private static List<String> scan(Minecraft mc) {
      int legion = 0;
      int bobbin = 0;
      for (EquipmentSlot slot : ARMOR) {
         CompoundTag ench = ItemData.tag(mc.player.getItemBySlot(slot)).getCompoundOrEmpty("enchantments");
         legion += ench.getIntOr("ultimate_legion", 0);
         bobbin += ench.getIntOr("ultimate_bobbin_time", 0);
      }
      int when = Opts.i(ID, "when", 0);
      if (when == 1 && !rodInHotbar(mc)) return List.of();
      boolean showPlayers = Opts.b(ID, "players", true) && (when != 2 || legion > 0);
      boolean showHooks = Opts.b(ID, "hooks", true) && (when != 2 || bobbin > 0);
      return build(showPlayers ? players(mc) : 0, showHooks ? hooks(mc) : 0, legion, bobbin, showPlayers, showHooks);
   }

   private static boolean rodInHotbar(Minecraft mc) {
      for (int i = 0; i < 9; i++) {
         if (mc.player.getInventory().getItem(i).is(Items.FISHING_ROD)) return true;
      }
      return false;
   }

   /** Other real players in range. */
   private static int players(Minecraft mc) {
      int n = 0;
      for (Player p : mc.level.players()) {
         if (p != mc.player && p.distanceToSqr(mc.player) <= RANGE_SQ && real(p)) {
            // Watchdog and leftover ghost players have no ping.
            PlayerInfo info = mc.player.connection.getPlayerInfo(p.getUUID());
            if (info != null && info.getLatency() > 0) n++;
         }
      }
      return n;
   }

   /** Hooks in range, yours included. Rods held by NPCs and sea creatures don't count. */
   private static int hooks(Minecraft mc) {
      int n = 0;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof FishingHook hook && hook.distanceToSqr(mc.player) <= RANGE_SQ) {
            Entity owner = hook.getOwner();
            if (owner == null || owner == mc.player || owner instanceof Player p && real(p)) n++;
         }
      }
      return n;
   }

   /** Hypixel gives real players UUID version 4 (nicked ones 1) and NPCs version 2. */
   private static boolean real(Player p) {
      int v = p.getUUID().version();
      return v == 4 || v == 1;
   }

   private static List<String> build(int players, int hooks, int legion, int bobbin, boolean showPlayers, boolean showHooks) {
      boolean bonus = Opts.b(ID, "bonus", true);
      List<String> out = new ArrayList<>(2);
      if (showPlayers) out.add(line("Legion", players, MAX_PLAYERS, "players", bonus ? legion * LEGION_PER_LEVEL : 0));
      if (showHooks) out.add(line("Bobbin' Time", hooks, MAX_HOOKS, "hooks", bonus ? bobbin * BOBBIN_PER_LEVEL : 0));
      return out;
   }

   /** each = bonus in percent per player or hook, 0 to leave it out. */
   private static String line(String name, int count, int max, String unit, double each) {
      String s = "§d" + name + ": " + (count >= max ? "§a" : "§f") + count + "§7/" + max + " " + unit;
      return each <= 0 ? s : s + String.format(Locale.ROOT, " §b+%.1f%%", Math.min(count, max) * each);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.toggle("players", "Count players (Legion)", true)
         .toggle("hooks", "Count fishing hooks (Bobbin' Time)", true)
         .toggle("bonus", "Show the bonus from your armor", true)
         .dropdown("when", "When to show", WHEN, 0));
   }
}
