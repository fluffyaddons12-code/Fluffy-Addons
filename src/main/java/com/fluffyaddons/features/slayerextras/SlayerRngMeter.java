package com.fluffyaddons.features.slayerextras;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Slayer RNG Meter HUD. The selected drop and the XP it needs come from the RNG Meter menu (or the Slayer menu), the
 * stored XP from the "RNG Meter - 12,345 Stored XP" line after each boss. Kept per slayer.
 */
public final class SlayerRngMeter extends Feature {
   public static final SlayerRngMeter INSTANCE = new SlayerRngMeter();
   private static final Pattern STORED = Pattern.compile("^RNG Meter - ([\\d,.]+[kMB]?) Stored XP$");
   private static final Pattern OF = Pattern.compile("([\\d,.]+[kMB]?)\\s*/\\s*([\\d,.]+[kMB]?)");

   /** One slayer's meter. -1 = not seen yet. */
   static final class Meter {
      String item = "";
      long stored = -1, goal = -1, gain = -1;
   }

   /** Saved to disk (slayerrng.json). */
   public static final class Data {
      public Meter[] meters;
      public HudPos pos = new HudPos(0.01F, 0.62F);

      private static Data instance;

      static Data get() {
         if (instance == null) {
            instance = JsonConfig.load("slayerrng", Data.class, Data::new);
            Meter[] m = new Meter[SlayerQuest.NAMES.length];
            for (int i = 0; i < m.length; i++) {
               m[i] = instance.meters != null && i < instance.meters.length && instance.meters[i] != null ? instance.meters[i] : new Meter();
            }
            instance.meters = m;
         }
         return instance;
      }

      void save() {
         JsonConfig.save("slayerrng", this);
      }
   }

   /** Slayer of the last quest seen: the Stored XP line comes as the quest leaves the sidebar. */
   private int last = -1;
   private boolean active;

   private SlayerRngMeter() {
      super("slayerrngmeter", "Slayer RNG Meter", "Shows your selected slayer drop, the meter's progress and the bosses left. Open the RNG Meter menu once per slayer", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "%";
   }

   @Override
   public void init() {
      TextHud.register("Slayer RNG Meter", "slayer_rng_meter", () -> Data.get().pos, new HudPos(0.01F, 0.62F), this::isEnabled, () -> Data.get().save(),
         () -> Opts.b(this.id, "box", true), () -> Opts.i(this.id, "opacity", 60), this::lines).headed();
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.player == null || Ticks.now() % 10 != 0 || !Skyblock.inSkyblock()) return;
         SlayerQuest q = SlayerQuest.read();
         this.active = q != null;
         if (q != null) this.last = q.type();
         this.readMenu(mc);
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         Matcher m = STORED.matcher(PlainText.trimmed(message));
         if (m.find() && this.last >= 0) this.stored(Data.get().meters[this.last], number(m.group(1)));
      });
   }

   private void stored(Meter m, long now) {
      // It only goes down when the drop was given.
      if (m.stored >= 0 && now > m.stored) m.gain = now - m.stored;
      m.stored = now;
      Data.get().save();
   }

   /** "1,234" or "887.5k". */
   static long number(String s) {
      s = s.replace(",", "");
      double mul = switch (s.charAt(s.length() - 1)) {
         case 'k' -> 1e3;
         case 'M' -> 1e6;
         case 'B' -> 1e9;
         default -> 1;
      };
      if (mul > 1) s = s.substring(0, s.length() - 1);
      try {
         return Math.round(Double.parseDouble(s) * mul);
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   private void readMenu(Minecraft mc) {
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
      String title = PlainText.trimmed(screen.getTitle());
      int slots = screen.getMenu().slots.size() - 36;
      if (title.endsWith(" RNG Meter")) {
         int type = SlayerQuest.type(title);
         if (type < 0) return;
         for (int i = 0; i < slots; i++) {
            ItemStack s = screen.getMenu().slots.get(i).getItem();
            List<String> lore = ItemData.lore(s);
            if (lore.stream().anyMatch(l -> Skyblock.strip(l).trim().equals("SELECTED"))) {
               this.select(Data.get().meters[type], name(s, lore), lore);
               return;
            }
         }
      } else if (title.equals("Slayer") && slots > 35) {
         List<String> lore = ItemData.lore(screen.getMenu().slots.get(35).getItem());
         int type = lore.isEmpty() ? -1 : SlayerQuest.type(Skyblock.strip(lore.getFirst()).trim());
         if (type < 0) return;
         for (int i = 0; i < lore.size() - 1; i++) {
            if (Skyblock.strip(lore.get(i)).trim().equals("Selected Drop")) {
               this.select(Data.get().meters[type], lore.get(i + 1), lore);
               return;
            }
         }
      }
   }

   /** An enchanted book's enchantment is its first lore line, not its name. */
   private static String name(ItemStack s, List<String> lore) {
      String name = ItemData.formatted(s.getHoverName());
      return Skyblock.strip(name).equals("Enchanted Book") && !lore.isEmpty() ? lore.getFirst() : name;
   }

   private void select(Meter m, String item, List<String> lore) {
      long stored = -1, goal = -1;
      for (String l : lore) {
         Matcher x = OF.matcher(Skyblock.strip(l));
         if (x.find()) {
            stored = number(x.group(1));
            goal = number(x.group(2));
         }
      }
      boolean changed = !item.equals(m.item);
      if (changed) {
         m.item = item;
         m.goal = -1;
      }
      // The menu may shorten large numbers ("12.3k"): the exact value from chat is kept while it agrees.
      if (stored >= 0 && (m.stored < 0 || Math.abs(stored - m.stored) > Math.max(1, m.stored / 100))) {
         m.stored = stored;
         changed = true;
      }
      if (goal > 0 && goal != m.goal) {
         m.goal = goal;
         changed = true;
      }
      if (changed) Data.get().save();
   }

   private List<String> lines(boolean preview) {
      if (preview) return lines(sample());
      if (!this.active || this.last < 0 || !Skyblock.inSkyblock()) return List.of();
      return lines(Data.get().meters[this.last]);
   }

   private static Meter sample() {
      Meter m = new Meter();
      m.item = "§6Warden Heart";
      m.stored = 184_500;
      m.goal = 887_000;
      m.gain = 2_500;
      return m;
   }

   static List<String> lines(Meter m) {
      List<String> out = new ArrayList<>(3);
      if (m.item.isEmpty()) {
         out.add("§7Open the RNG Meter menu");
         return out;
      }
      out.add(m.item);
      if (m.stored < 0 || m.goal <= 0) {
         out.add("§7Open the RNG Meter menu");
         return out;
      }
      double done = Math.min(100.0, 100.0 * m.stored / m.goal);
      out.add(Opts.b("slayerrngmeter", "xp", true) ? String.format(Locale.ROOT, "§7XP: §d%,d§7/§d%,d §e(%.1f%%)", m.stored, m.goal, done) : String.format(Locale.ROOT, "§d%.1f%%", done));
      if (m.stored >= m.goal) out.add("§aNext boss drops it");
      else if (m.gain > 0) out.add(String.format(Locale.ROOT, "§7Bosses left: §e%,d", (m.goal - m.stored + m.gain - 1) / m.gain));
      return out;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("xp", "XP numbers", true)
         .toggle("box", "Box behind the text", true)
         .slider("opacity", "Box opacity", 0, 100, 5, 60, v -> (int) v + "%"));
   }
}
