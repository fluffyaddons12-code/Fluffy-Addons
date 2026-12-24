package com.fluffyaddons.features.dungeons;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.features.dungeons.rooms.Floorplan;
import com.fluffyaddons.features.dungeons.rooms.Room;
import com.fluffyaddons.features.dungeons.rooms.RoomState;
import com.fluffyaddons.features.dungeons.rooms.RoomType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvents;

/**
 * Room Alerts: says when the room you are in gets its white checkmark (cleared) and its green one (secrets done). The
 * checkmarks come from the Dungeon Map's room reading, which works with the map itself turned off.
 */
public final class RoomAlerts extends Feature {
   public static final RoomAlerts INSTANCE = new RoomAlerts();
   public static final String ID = "roomalerts";

   private final Bubble bubble = new Bubble("✔", () -> Config.get().bubble, () -> Config.get().bubblePos);
   private Room room;
   private RoomState state;

   private RoomAlerts() {
      super(ID, "Room Alerts", "Alerts when the dungeon room you are in is cleared and when its secrets are done", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✔";
   }

   @Override
   public int iconColor() {
      return 0xFF69DB7C;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      Config c = Config.get();
      return new OptsScreen(parent, this, s -> s
         .toggle("Room cleared", () -> c.cleared, v -> c.cleared = v)
         .toggle("Secrets done", () -> c.secrets, v -> c.secrets = v)
         .toggle("Show the room's name", () -> c.name, v -> c.name = v)
         .toggle("Play a sound", () -> c.sound, v -> c.sound = v)
         .bubble(c.bubble))
         .onSave(c::save)
         .onReset(() -> JsonConfig.assign(c, new Config()));
   }

   @Override
   public void init() {
      this.bubble.register("Room Alerts", "roomalerts_bubble", this::isEnabled, () -> Config.get().save(),
         "§a§lSecrets Done!", "§7Market", new HudPos(0.42F, 0.34F));
      Guard.endTick(this::tick);
   }

   private void tick(Minecraft mc) {
      if (!this.isEnabled() || mc.player == null || !Dungeon.inClear()) {
         this.room = null;
         return;
      }
      Room now = Floorplan.currentRoom();
      if (now == null) return;
      RoomState before = this.state;
      this.state = now.state;
      if (now != this.room) {
         // Walking into a room that is already done is no news.
         this.room = now;
         return;
      }
      if (before != now.state) this.changed(now, before);
   }

   private void changed(Room now, RoomState before) {
      // From "not opened" straight to done is the map catching up, not a clear.
      if (!now.state.isCleared() || before == RoomState.UNOPENED || before == RoomState.UNDISCOVERED) return;
      RoomType type = now.info.type();
      if (type == RoomType.ENTRANCE || type == RoomType.FAIRY) return;
      Config c = Config.get();
      if (now.state == RoomState.GREEN && now.info.secrets() > 0 && c.secrets) this.alert("§a§lSecrets Done!", now);
      else if (c.cleared && before != RoomState.CLEARED) this.alert("§a§lCleared!", now);
   }

   private void alert(String title, Room now) {
      Config c = Config.get();
      this.bubble.show(title, c.name ? "§7" + now.name() : "");
      if (c.sound) ModSounds.play(ID, SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 0.8F);
   }

   public static final class Config {
      private static Config instance;
      public boolean cleared = true;
      public boolean secrets = true;
      public boolean name = true;
      public boolean sound = true;
      public Bubble.Style bubble = style();
      public HudPos bubblePos = new HudPos(0.42F, 0.34F);

      private static Bubble.Style style() {
         Bubble.Style s = new Bubble.Style();
         s.seconds = 2.0F;
         return s;
      }

      static Config get() {
         if (instance == null) {
            instance = JsonConfig.load(ID, Config.class, Config::new);
            if (instance.bubble == null) instance.bubble = style();
            if (instance.bubblePos == null) instance.bubblePos = new Config().bubblePos;
         }
         return instance;
      }

      void save() {
         JsonConfig.save(ID, this);
      }
   }
}
