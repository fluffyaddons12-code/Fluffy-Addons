package com.fluffyaddons.features.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** The keys in the Controls menu. Their names are the ones people's options file already has. */
final class Keys {
   private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("waypointer", "main"));

   private final Waypoints feature;
   private final KeyMapping open = key("open_editor", InputConstants.KEY_U);
   private final KeyMapping add = key("add_waypoint_here");
   private final KeyMapping addNamed = key("add_named_waypoint_here");
   private final KeyMapping addTemp = key("add_temp_waypoint_here");
   private final KeyMapping skip = key("skip_waypoint");
   private final KeyMapping back = key("previous_waypoint");
   private final KeyMapping editOn = key("enter_edit_mode");
   private final KeyMapping editOff = key("exit_edit_mode");
   private final KeyMapping edit = key("toggle_edit_mode");
   private final KeyMapping addLooking = key("reposition_add_waypoint");
   private final KeyMapping hide = key("toggle_waypoints");
   private final KeyMapping more = key("show_more_next");
   private final KeyMapping fewer = key("show_fewer_next");
   private final List<KeyMapping> all = List.of(this.open, this.add, this.addNamed, this.addTemp, this.skip, this.back, this.editOn, this.editOff,
      this.edit, this.addLooking, this.hide, this.more, this.fewer);
   private final boolean[] held = new boolean[this.all.size()];

   Keys(Waypoints feature) {
      this.feature = feature;
   }

   private static KeyMapping key(String name) {
      return key(name, InputConstants.UNKNOWN.getValue());
   }

   private static KeyMapping key(String name, int key) {
      return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.waypointer." + name, InputConstants.Type.KEYSYM, key, CATEGORY));
   }

   /** Whether a key pressed in one of our menus is the one that opens and closes them. */
   boolean opens(net.minecraft.client.input.KeyEvent e) {
      return this.open.matches(e);
   }

   private int clicks(KeyMapping key) {
      int n = 0;
      while (key.consumeClick()) {
         n++;
      }
      this.held[this.all.indexOf(key)] = key.isDown();
      return n;
   }

   /** Pressed now; repeats while it is held don't count. */
   private boolean pressed(KeyMapping key) {
      boolean before = this.held[this.all.indexOf(key)];
      return this.clicks(key) > 0 && !before;
   }

   private void drop() {
      this.all.forEach(this::clicks);
   }

   void tick(Minecraft mc) {
      if (mc.gui.screen() != null || mc.player == null) {
         this.drop();
         return;
      }
      Look look = this.feature.prefs.all;
      if (this.pressed(this.open)) {
         this.feature.toggleMenu();
         this.drop();
         return;
      }
      if (this.pressed(this.add)) {
         BlockPos at = Waypoints.under(mc);
         Route r = this.feature.library.targetOrNew(look.skipAheadMechanicEnabled);
         Waypoints.add(r, at.getX(), at.getY(), at.getZ(), "", Editing.newFlags(mc, r, null), true);
      }
      if (this.pressed(this.addNamed)) {
         this.feature.addNamed(Waypoints.under(mc), null);
         this.drop();
         return;
      }
      if (this.pressed(this.addTemp)) {
         this.addTemporary(mc);
      }
      if (this.pressed(this.skip)) {
         this.feature.skip();
      }
      if (this.pressed(this.back)) {
         this.feature.back();
      }
      if (this.pressed(this.editOn)) {
         this.feature.editing.set(true, null);
      } else if (this.pressed(this.editOff)) {
         this.feature.editing.set(false, null);
      } else if (this.pressed(this.edit)) {
         this.feature.editing.toggle(null);
      } else if (this.pressed(this.addLooking)) {
         var hit = this.feature.editing.aim(mc);
         if (hit == null) {
            Editing.status("No block under crosshair.", ChatFormatting.YELLOW);
         } else {
            this.feature.addNamed(Editing.block(hit), hit.getLocation());
         }
      } else {
         if (this.pressed(this.hide)) {
            Library library = this.feature.library;
            library.hidden = !library.hidden;
            library.refresh();
            mc.gui.hud.setOverlayMessage(Component.literal(library.hidden ? "Waypoints hidden" : "Waypoints shown"), false);
         }
         // Holding these goes on counting.
         int by = this.clicks(this.more) - this.clicks(this.fewer);
         if (by != 0) {
            this.feature.showNext(look.sequenceNextWaypointCount + by);
            mc.gui.hud.setOverlayMessage(Component.literal(this.feature.shownText(true)), false);
         }
         return;
      }
      this.drop();
   }

   private void addTemporary(Minecraft mc) {
      BlockPos at = Waypoints.under(mc);
      Route temp = this.feature.library.temporary(false);
      if (temp == null || temp.size() == 0 || !temp.get(temp.size() - 1).at(at.getX(), at.getY(), at.getZ())) {
         this.feature.addTemporary(at.getX(), at.getY(), at.getZ(), "", "");
      }
   }

   /** Typing in a text box: letters belong to the box. */
   static boolean typing(Screen screen) {
      return screen.getFocused() instanceof EditBox box && box.isFocused();
   }
}
