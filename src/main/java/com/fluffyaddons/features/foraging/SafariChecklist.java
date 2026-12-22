package com.fluffyaddons.features.foraging;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;

/** Safari Checklist: which critter shards you caught this Critter Safari, per biome. Critter list from SkyHanni (LGPL-2.1). */
public final class SafariChecklist extends Feature {
   public static final SafariChecklist INSTANCE = new SafariChecklist();
   private static final String ID = "safarichecklist";
   private static final String[] SHOW = {"Every biome", "The biome you're in"};
   private static final String[] BIOMES = {"Cavern", "Forest", "Haunted", "Icy"};
   private static final String[] COLORS = {"§6", "§2", "§5", "§9"};
   private static final String[][] CRITTERS = {
      {"Cavernfish", "Flitter", "Shyworm", "Driftling", "Chuckwalla", "Rockmite", "Scrappy", "Snoozle", "Gemzie"},
      {"Foxtrot", "Honeybug", "Hideonfloor", "Treefrog", "Woodchucker", "Fluffling", "Bluebird", "Parakeet", "Macaw"},
      {"Solsnatcher", "Bloodbat", "Litterbug", "Areita", "Duplico", "Gazer", "Hideonwall", "Gimmiegold", "Hideyho", "Doomspiral"},
      {"Strongarm", "Polaris", "Billygoat", "Tepid", "Nozzlenose", "Mantis Shrimp", "Shuddersquid", "Troodon", "Wumpa"}
   };
   private final Set<String> caught = new HashSet<>();
   private ClientLevel level;
   private List<String> cache = List.of();
   private long cachedAt;

   private SafariChecklist() {
      super(ID, "Safari Checklist", "Lists the critter shards of the Critter Safari and ticks off the ones you caught this run", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "✔";
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != this.level) {
            this.level = mc.level;
            this.caught.clear();
         }
      });
      Shards.listen(this::isEnabled, (name, amount, source) -> {
         if ((source == Shards.Source.HUNT || source == Shards.Source.CAPTURE) && Forest.safari()) {
            this.caught.add(name);
            this.cachedAt = 0L;
         }
      });
      Forest.hud(this, "Safari Checklist", 0.01F, 0.2F, preview -> {
         if (preview) return this.build(1);
         if (!Forest.safari()) return List.of();
         long now = System.currentTimeMillis();
         if (now - this.cachedAt > 500L) {
            this.cachedAt = now;
            this.cache = this.build(biome());
         }
         return this.cache;
      });
   }

   private static int biome() {
      String a = Skyblock.area();
      for (int i = 0; i < BIOMES.length; i++) if (a.contains(BIOMES[i] + " Biome")) return i;
      return -1;
   }

   private List<String> build(int here) {
      List<String> out = new ArrayList<>();
      boolean only = Opts.i(ID, "show", 1) == 1;
      boolean hide = Opts.b(ID, "hide", false);
      if (here >= 0) this.biome(out, here, true, hide);
      for (int i = 0; i < BIOMES.length; i++) if (i != here) this.biome(out, i, !only, hide);
      return out;
   }

   private void biome(List<String> out, int b, boolean list, boolean hide) {
      int n = 0;
      for (String c : CRITTERS[b]) if (this.caught.contains(c)) n++;
      out.add(COLORS[b] + BIOMES[b] + "§7: " + (n == CRITTERS[b].length ? "§a" : "§c") + n + "/" + CRITTERS[b].length);
      if (!list) return;
      for (String c : CRITTERS[b]) {
         boolean got = this.caught.contains(c);
         if (!got) out.add(" §c✖ §f" + c);
         else if (!hide) out.add(" §a✔ §7" + c);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.dropdown("show", "List the critters of", SHOW, 1)
         .toggle("hide", "Hide the ones you caught", false));
   }
}
