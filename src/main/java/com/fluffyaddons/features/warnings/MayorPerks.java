package com.fluffyaddons.features.warnings;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Mayor;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;

/** Mayor Perks: who is mayor and minister, their perks and the time to the next mayor on screen; a new mayor's perks in chat. */
public final class MayorPerks extends Feature {
   static final MayorPerks INSTANCE = new MayorPerks();
   private static final List<Mayor.Perk> SAMPLE = List.of(new Mayor.Perk("Marauder", "Dungeon reward chests are §e20% §7cheaper."),
      new Mayor.Perk("EZPZ", "Gain §e10 §7bonus score on dungeon runs."));
   private static final int WRAP = 36;

   /** The HUD's lines, made again once a second. */
   private List<String> lines = List.of();

   private MayorPerks() {
      super("mayorperks", "Mayor Perks", "Shows the current mayor, minister and their perks, and tells you when a new mayor takes over", Category.ALERTS, false);
   }

   @Override
   public String icon() {
      return "♛";
   }

   @Override
   public void init() {
      TextHud.register("Mayor Perks", "mayor_perks", () -> Warnings.Cfg.get().mayor, Warnings.mayorPos(), () -> this.isEnabled() && Opts.b("mayorperks", "hud", true),
         () -> Warnings.Cfg.get().save(), () -> true, () -> 60, preview -> {
            if (!preview) return Skyblock.inSkyblock() ? this.lines : List.of();
            return this.lines.isEmpty() ? hud("Paul", SAMPLE, "Diana", new Mayor.Perk("Mythological Ritual", "")) : this.lines;
         }).headed();
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.player == null || Ticks.now() % 20 != 0 || !Skyblock.inSkyblock()) return;
         String name = Mayor.name();
         this.lines = name.isEmpty() ? List.of() : hud(name, Mayor.perks(), Mayor.minister(), Mayor.ministerPerk());
         if (!name.isEmpty() && Opts.b("mayorperks", "chat", true)) this.announce(name);
      });
   }

   /** Once per term, also when the change happened while the player was away. */
   private void announce(String name) {
      double term = Mayor.termEnds();
      if (Opts.n("mayorperks", "told", 0) == term) return;
      Opts.set("mayorperks", "told", term);
      StringBuilder b = new StringBuilder("§d" + name + " §7is mayor now:");
      for (Mayor.Perk p : Mayor.perks()) line(b, p);
      if (Mayor.ministerPerk() != null) {
         b.append("\n§7Minister §d").append(Mayor.minister()).append("§7:");
         line(b, Mayor.ministerPerk());
      }
      Chat.mod(b.toString());
   }

   private static void line(StringBuilder b, Mayor.Perk p) {
      b.append("\n §8• §e").append(p.name()).append("§8: §7").append(p.description().replace('\n', ' '));
   }

   private static List<String> hud(String name, List<Mayor.Perk> perks, String minister, Mayor.Perk ministerPerk) {
      boolean explain = Opts.b("mayorperks", "explain", false);
      List<String> out = new ArrayList<>();
      out.add("§dMayor " + name);
      for (Mayor.Perk p : perks) perk(out, p, explain);
      if (ministerPerk != null) {
         out.add("§dMinister " + minister);
         perk(out, ministerPerk, explain);
      }
      if (Opts.b("mayorperks", "next", true)) out.add("§7Next mayor: §b" + time(Mayor.termEnds() - System.currentTimeMillis()));
      return out;
   }

   private static void perk(List<String> out, Mayor.Perk p, boolean explain) {
      out.add(" §e" + p.name());
      if (!explain) return;
      StringBuilder line = new StringBuilder();
      int length = 0;
      String color = "§7";
      for (String word : p.description().split("\\s+")) {
         int n = Skyblock.strip(word).length();
         if (length > 0 && length + 1 + n > WRAP) {
            out.add("  " + line);
            line.setLength(0);
            length = 0;
         }
         if (length == 0) line.append(color);
         else {
            line.append(' ');
            length++;
         }
         line.append(word);
         length += n;
         int code = word.lastIndexOf('§');
         if (code >= 0 && code + 1 < word.length()) color = word.substring(code, code + 2);
      }
      if (length > 0) out.add("  " + line);
   }

   private static String time(long ms) {
      long m = Math.max(0L, ms / 60_000L);
      return m >= 1440 ? m / 1440 + "d " + m % 1440 / 60 + "h" : m >= 60 ? m / 60 + "h " + m % 60 + "m" : m + "m";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("hud", "Show on screen", true)
         .toggle("explain", "Explain each perk on screen", false)
         .toggle("next", "Time to the next mayor", true)
         .toggle("chat", "New mayor's perks in chat", true));
   }
}
