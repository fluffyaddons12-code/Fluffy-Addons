package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.PanelHud;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/** Pest Plots: which plots have pests, an alert when some spawn, and a key that takes you to the closest one. */
public final class PestPlots extends Feature {
   public static final PestPlots INSTANCE = new PestPlots();
   private static final String ID = "pestplots";
   private static final int ACCENT = 0xFFFF7B7B;
   private static final Pattern SPAWN = Pattern.compile("^\\w+! (A|An|\\d+) (.+?) (?:Pest has appeared|Pests have spawned) in (?:Plot - )?(.+?)!");
   private static KeyMapping key;
   /** The plot of the last spawn, until the tab list shows it. */
   private static int spawned = -1;
   private static long spawnedAt;
   private static long warpedAt;
   private static long lastSpawn;

   private PestPlots() {
      super(ID, "Pest Plots", "Garden: lists the plots with pests, alerts you when pests spawn, and a key that teleports you to them", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "☣";
   }

   @Override
   public int iconColor() {
      return ACCENT;
   }

   /** Plots with pests, the closest one first. */
   private static List<Integer> plots() {
      List<Integer> out = new ArrayList<>(Garden.pestPlots);
      if (spawned >= 0 && System.currentTimeMillis() - spawnedAt < 5000L && !out.contains(spawned)) out.add(spawned);
      return out;
   }

   private static double distance(int plot) {
      var p = net.minecraft.client.Minecraft.getInstance().player;
      int[] c = Garden.corner(plot);
      if (p == null || c == null) return Double.MAX_VALUE;
      double dx = c[0] + 48.0 - p.getX();
      double dz = c[1] + 48.0 - p.getZ();
      return dx * dx + dz * dz;
   }

   private static void warp() {
      List<Integer> all = plots();
      int here = Garden.plotHere();
      long now = System.currentTimeMillis();
      if (now - warpedAt < 1000L) return;
      if (all.size() > 1) all.remove(Integer.valueOf(here));
      if (all.isEmpty()) {
         HudMessage.show("§aNo plots with pests", 2000L);
         return;
      }
      all.sort(java.util.Comparator.comparingDouble(PestPlots::distance));
      int plot = all.get(0);
      if (plot == here && !Opts.b(ID, "same", true)) {
         HudMessage.show("§eThe pests are in this plot", 2000L);
         return;
      }
      warpedAt = now;
      Chat.command("plottp " + (plot == 0 ? "barn" : Garden.plotName(plot)));
   }

   @Override
   public void init() {
      Garden.use(this);
      key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.pestplot", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         boolean pressed = false;
         while (key.consumeClick()) pressed = true;
         if (pressed && Garden.here && this.isEnabled()) warp();
      });
      PanelHud hud = PanelHud.register(this, "Pest Plots", ID, 160, 150, ACCENT, () -> Garden.here && (Garden.pests > 0 || !plots().isEmpty() || !Opts.b(ID, "hide", true)), PestPlots::panel);
      ChatBus.listen((message, overlay) -> {
         if (overlay || !Garden.here || !this.isEnabled()) return;
         String text = PlainText.trimmed(message);
         if (!text.contains("Pest")) return;
         Matcher m = SPAWN.matcher(text);
         if (!m.find()) return;
         lastSpawn = System.currentTimeMillis();
         spawned = Garden.plotByName(m.group(3));
         spawnedAt = lastSpawn;
         hud.refresh();
         if (Opts.b(ID, "title", true)) {
            String n = m.group(1).startsWith("A") ? "1" : m.group(1);
            Garden.alert("§c" + n + (n.equals("1") ? " Pest!" : " Pests!"), "§7Plot §b" + m.group(3) + (key.isUnbound() ? "" : " §7[" + key.getTranslatedKeyMessage().getString() + "]"), 1.2F);
         }
      });
   }

   private static PanelHud.Panel panel(boolean preview) {
      PanelHud.Panel p = new PanelHud.Panel("Pests");
      if (preview) {
         p.badge = "5";
         return p.row("Plot", "4").row("Plot", "12").row("Last spawn", "3m ago");
      }
      if (!Garden.pestWidget) p.note("Turn on the Pests tab widget (/widget)", PanelHud.WARN);
      p.badge = String.valueOf(Garden.pests);
      List<Integer> all = plots();
      all.sort(java.util.Comparator.comparingDouble(PestPlots::distance));
      int here = Garden.plotHere();
      for (int plot : all) p.row(plot == 0 ? "Barn" : "Plot " + Garden.plotName(plot), plot == here ? "here" : Math.round(Math.sqrt(distance(plot))) + "m", null, plot == here ? PanelHud.GOOD : PanelHud.VALUE);
      if (Garden.pests == 0) p.note("No pests", PanelHud.GOOD);
      if (Opts.b(ID, "last", true) && lastSpawn > 0L) p.row("Last spawn", Garden.time((System.currentTimeMillis() - lastSpawn) / 1000.0) + " ago");
      return p;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         s.key("Teleport to the closest pest plot", key)
            .toggle("same", "Also when you're already in that plot", true)
            .toggle("title", "Title when pests spawn", true)
            .header("HUD")
            .toggle("hide", "Hide without pests", true)
            .toggle("last", "Time since the last spawn", true);
         PanelHud.options(s, ID, ACCENT);
      });
   }
}
