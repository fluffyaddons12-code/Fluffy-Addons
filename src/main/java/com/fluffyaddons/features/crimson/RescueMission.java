package com.fluffyaddons.features.crimson;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Skyblock;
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
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Rescue Mission Pathfinder for the Crimson Isle daily quest. Based on SkyHanni's RescueMissionWaypoints (LGPL-2.1),
 * route data from SkyHanni-REPO (MIT). Reads the quest tier from the Rescue menu, then when the Undercover Agent
 * explains the mission it shows the hidden path to the hostage a few steps ahead.
 */
public final class RescueMission extends Feature {
   public static final RescueMission INSTANCE = new RescueMission();
   private final Map<String, List<Vec3>> mage = new HashMap<>(), barb = new HashMap<>();
   private String tier;
   private boolean tierWasUnknown;
   private List<Vec3> route;
   private int progress = -1;

   private RescueMission() {
      super("rescuemission", "Rescue Mission Pathfinder", "Crimson Isle daily quest: shows the sneaky path to the hostage for your quest rank. Open the Rescue quest menu first so the rank is known", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.slider("ahead", "Look ahead", 1, 10, 1, 2, v -> String.valueOf((int) v))
         .dropdown("variant", "Barbarian S path variant", new String[]{"1", "2"}, 0)
         .color("color", "Path colour", 0xFF5555FF));
   }

   private static void load(JsonObject o, Map<String, List<Vec3>> out) {
      if (o == null) return;
      for (Map.Entry<String, JsonElement> e : o.entrySet()) {
         List<Vec3> l = new ArrayList<>();
         for (JsonElement p : e.getValue().getAsJsonArray()) {
            String[] s = p.getAsString().split(":");
            l.add(new Vec3(Double.parseDouble(s[0]), Double.parseDouble(s[1]), Double.parseDouble(s[2])));
         }
         out.put(e.getKey(), l);
      }
   }

   private static boolean inCrimson() {
      return Skyblock.island().contains("Crimson") || Skyblock.area().contains("Crimson");
   }

   private static void msg(String s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§d[Fluffy] §r" + s));
   }

   private static String letter(String name) {
      for (char c : name.toCharArray()) switch (c) {
         case 'Ⓢ': return "S";
         case 'Ⓐ': return "A";
         case 'Ⓑ': return "B";
         case 'Ⓒ': return "C";
         case 'Ⓓ': return "D";
         default:
      }
      return null;
   }

   private void stop() {
      this.route = null;
      this.progress = -1;
   }

   private void start() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || this.tier == null) return;
      Vec3 me = mc.player.position();
      // Pick the faction by whichever route starts nearest the Undercover Agent you just talked to.
      List<Vec3> m = this.mage.get(this.tier.equals("S") ? "A" : this.tier);
      List<Vec3> b = this.barb.get(this.tier.equals("S") ? "S" + (Opts.i(this.id, "variant", 0) + 1) : this.tier);
      boolean isMage = m != null && (b == null || m.get(0).distanceToSqr(me) < b.get(0).distanceToSqr(me));
      if (isMage && this.tier.equals("S")) {
         msg("§cNo path is known for the Mage S rank Rescue Mission yet.");
         return;
      }
      this.route = isMage ? m : b;
      this.progress = -1;
      if (this.route != null) msg("§aRescue path loaded (" + (isMage ? "Mage" : "Barbarian") + " " + this.tier + " rank). Follow the waypoints!");
   }

   @Override
   public void init() {
      try (InputStream in = RescueMission.class.getResourceAsStream("/assets/fluffyaddons/crimson/RescueMissionWaypoints.json")) {
         JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         load(o.getAsJsonObject("mage"), this.mage);
         load(o.getAsJsonObject("barb"), this.barb);
      } catch (Throwable ignored) {
      }

      ChatBus.listen((m, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String t = Skyblock.strip(m.getString());
         if (t.equals("[NPC] Undercover Agent: Here's what you need to do.")) {
            if (this.tier == null) msg("§cRescue mission rank still unknown! Open the Rescue quest on the Quest Board first.");
            else start();
         } else if (t.startsWith("[NPC] Rescue Recruiter: You want to help us rescue a hostage")) {
            if (this.tier == null) {
               this.tierWasUnknown = true;
               msg("§cRescue mission rank not known! Open the Rescue quest on the Quest Board first.");
            } else msg("§eRank " + this.tier + " known. Talk to the Undercover Agent to get your path.");
         } else if (t.equals("The guards captured you and threw you out.")) {
            this.progress = -1;
            if (this.route != null) msg("§eCaught! Go back to the yellow start of the path.");
         } else if (this.route != null && (t.startsWith("[NPC] Undercover Agent: It's too dangerous for you?")
            || t.equals("You left the area and failed your rescue mission.") || t.equals("You took too long and the agents found someone else."))) {
            stop();
         }
      });

      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null) return;
         if (mc.gui.screen() instanceof AbstractContainerScreen<?> s && Skyblock.strip(s.getTitle().getString()).equals("Rescue")) {
            List<Slot> slots = s.getMenu().slots;
            if (slots.size() > 22 && slots.get(22).hasItem()) {
               String name = slots.get(22).getItem().getHoverName().getString();
               if (Skyblock.strip(name).contains("Rescue Mission")) {
                  String l = letter(name);
                  if (l != null) {
                     this.tier = l;
                     if (this.tierWasUnknown) {
                        this.tierWasUnknown = false;
                        msg("§aRescue rank is now known: " + l);
                     }
                  }
               }
            }
         }
         if (this.route == null) return;
         if (!inCrimson()) {
            stop();
            return;
         }
         Vec3 me = mc.player.position();
         for (int i = this.route.size() - 1; i > this.progress; i--) {
            if (i > this.progress + 3) continue;
            if (this.route.get(i).add(0.5, 1, 0.5).distanceToSqr(me) < 3.5 * 3.5) {
               this.progress = i;
               break;
            }
         }
         if (this.progress >= this.route.size() - 1) {
            msg("§aYou reached the hostage!");
            stop();
         }
      });

      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         Minecraft mc = Minecraft.getInstance();
         List<Vec3> r = this.route;
         if (!this.isEnabled() || mc.player == null || r == null) return;
         try {
            int col = Palette.argb(Opts.color(this.id, "color", 0xFF5555FF));
            int ahead = (int) Opts.n(this.id, "ahead", 2) + 1;
            if (this.progress < 0) {
               Vec3 s = r.get(0);
               WorldBoxes.outline(ctx, new AABB(s.x, s.y, s.z, s.x + 1, s.y + 1, s.z + 1), 0xFFFFFF55, 2.0F, true);
               WorldBoxes.text(ctx, s.add(0.5, 1.6, 0.5), "§eStart of parkour §7" + (int) Math.sqrt(s.distanceToSqr(mc.player.position())) + "m", 1.0F, true);
               WorldBoxes.line(ctx, mc.player.getEyePosition().add(mc.player.getLookAngle()), s.add(0.5, 0.5, 0.5), 0xFFFFFF55, 2.0F, true);
            }
            int from = Math.max(0, this.progress), to = Math.min(r.size(), Math.max(0, this.progress) + ahead + 1);
            for (int i = from; i < to; i++) {
               Vec3 p = r.get(i);
               boolean last = i == r.size() - 1;
               WorldBoxes.outline(ctx, new AABB(p.x, p.y, p.z, p.x + 1, p.y + 1, p.z + 1), last ? 0xFF55FF55 : col, 2.0F, true);
               if (last) WorldBoxes.text(ctx, p.add(0.5, 1.6, 0.5), "§aHostage", 1.0F, true);
               if (i + 1 < to) WorldBoxes.line(ctx, p.add(0.5, 1, 0.5), r.get(i + 1).add(0.5, 1, 0.5), col, 2.0F, true);
            }
         } catch (Throwable ignored) {
         }
      });
   }
}
