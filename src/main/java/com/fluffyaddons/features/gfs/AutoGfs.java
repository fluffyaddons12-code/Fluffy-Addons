package com.fluffyaddons.features.gfs;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** GFS: tops dungeon consumables up from your sacks with Hypixel's /gfs when a run starts. */
public final class AutoGfs extends Feature {
   public static final AutoGfs INSTANCE = new AutoGfs();
   private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
   private static int cooldown = 0;
   private static int startDelay = -1;

   private AutoGfs() {
      super("autogfs", "GFS", "Automatically gets items from your sacks (/gfs) when a dungeon starts, up to the amounts you set", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⇩";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Cfg.get();
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String s = PlainText.trimmed(message);
         Cfg c = Cfg.get();
         if (c.onStart && s.startsWith("[NPC] Mort: Here, I found this map")) startDelay = 20;
         else if (c.onEnd && s.contains("> EXTRA STATS <")) startDelay = 40;
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (startDelay > 0 && --startDelay == 0) {
            startDelay = -1;
            refill(false);
         }
         if (cooldown > 0) {
            cooldown--;
         } else if (!QUEUE.isEmpty() && mc.getConnection() != null) {
            mc.getConnection().sendCommand(QUEUE.poll());
            cooldown = 30;
         }
      });
   }

   /** Queues one /gfs per item that is below its target. */
   public static void refill(boolean manual) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) return;
      Map<String, Integer> want = Cfg.get().targets();
      Map<String, Integer> have = new LinkedHashMap<>();
      for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
         ItemStack st = mc.player.getInventory().getItem(i);
         if (st.isEmpty()) continue;
         String id = ItemData.id(st);
         if (id != null) have.merge(id.toUpperCase(Locale.ROOT), st.getCount(), Integer::sum);
      }
      int queued = 0;
      for (Map.Entry<String, Integer> e : want.entrySet()) {
         int missing = e.getValue() - have.getOrDefault(e.getKey(), 0);
         if (missing > 0) {
            QUEUE.add("gfs " + e.getKey() + " " + missing);
            queued++;
         }
      }
      if (manual && queued == 0) mc.player.sendSystemMessage(Component.literal("§dGFS: §7everything is already topped up."));
   }

   public static final class Cfg {
      private static Cfg instance;
      public boolean onStart = true;
      public boolean onEnd = false;
      public int pearls = 16;
      public int superboom = 64;
      public int leaps = 16;
      public int decoys = 0;
      public int jerry = 0;
      /** Extra items: "ID:amount, ID:amount". */
      public String extra = "";

      public static Cfg get() {
         if (instance == null) instance = JsonConfig.load("autogfs", Cfg.class, Cfg::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("autogfs", this);
      }

      Map<String, Integer> targets() {
         Map<String, Integer> m = new LinkedHashMap<>();
         if (pearls > 0) m.put("ENDER_PEARL", pearls);
         if (superboom > 0) m.put("SUPERBOOM_TNT", superboom);
         if (leaps > 0) m.put("SPIRIT_LEAP", leaps);
         if (decoys > 0) m.put("DUNGEON_DECOY", decoys);
         if (jerry > 0) m.put("INFLATABLE_JERRY", jerry);
         for (String part : extra.split(",")) {
            String[] kv = part.trim().split(":");
            if (kv.length != 2 || kv[0].isBlank()) continue;
            try {
               int n = Integer.parseInt(kv[1].trim());
               if (n > 0) m.put(kv[0].trim().toUpperCase(Locale.ROOT).replace(' ', '_'), n);
            } catch (NumberFormatException ignored) {
            }
         }
         return m;
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("GFS", parent);
      }

      @Override
      protected void buildRows() {
         Cfg c = Cfg.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Refill when a dungeon starts", () -> c.onStart, v -> c.onStart = v));
         this.rows.add(new Toggle("Refill when a run ends", () -> c.onEnd, v -> c.onEnd = v));
         this.rows.add(new Action("Refill now", () -> {
            this.save();
            AutoGfs.refill(true);
         }));
         this.rows.add(new Header("Keep this many (0 = off)"));
         this.rows.add(slider("Ender Pearls", 16, () -> c.pearls, v -> c.pearls = v));
         this.rows.add(slider("Superboom TNT", 64, () -> c.superboom, v -> c.superboom = v));
         this.rows.add(slider("Spirit Leaps", 64, () -> c.leaps, v -> c.leaps = v));
         this.rows.add(slider("Decoys", 64, () -> c.decoys, v -> c.decoys = v));
         this.rows.add(slider("Inflatable Jerry", 64, () -> c.jerry, v -> c.jerry = v));
         this.rows.add(new TextInput("Other items (ID:amount, comma)", "TRAP:5, ARROW:64", 300, () -> c.extra, v -> c.extra = v));
      }

      private Slider slider(String name, int max, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
         return new Slider(name, 0, max, 1, () -> get.getAsInt(), v -> set.accept((int) Math.round(v)), v -> Math.round(v) == 0 ? "off" : String.valueOf(Math.round(v)));
      }

      @Override
      protected void save() {
         Cfg.get().save();
      }
   }
}
