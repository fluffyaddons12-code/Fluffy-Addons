package com.fluffyaddons.features.reminders;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.hud.HudPos;
import com.fluffyaddons.core.hud.TextHud;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.ModSounds;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.core.util.TabLines;
import com.fluffyaddons.core.util.Ticks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Forge items, Kat pet upgrades and Century Cake buffs. Their end times are saved, so the warning also comes on
 * islands that show nothing about them, and after a restart. Read from the Forge and Pet Sitter menus, the "Forges"
 * and "Pet Sitter" tab widgets, and chat.
 */
public final class Reminders extends Feature {
   public static final Reminders INSTANCE = new Reminders();
   private static final Pattern PART = Pattern.compile("(\\d+)\\s*([dhms])");
   private static final Pattern MENU_TIME = Pattern.compile("^Time (?:Remaining|Left): (.+)");
   private static final Pattern TAB_FORGE = Pattern.compile("^(\\d)\\) (.+)");
   private static final Pattern CAKE = Pattern.compile("^(?:Big )?Yum! You (?:gain|refresh) \\+?[\\d,.]+(.+?) for (\\d+) hours!");
   private static final String KAT = "kat";

   private final Bubble bubble = new Bubble("⏰", () -> Cfg.get().bubble, () -> Cfg.get().alert);

   private Reminders() {
      super("reminders", "Forge & Daily Reminders", "Tells you when forge items and Kat upgrades are ready and cake buffs run out, on any island",
         Category.ALERTS, false);
   }

   @Override
   public String icon() {
      return "⏰";
   }

   /** One saved timer. */
   public static final class Entry {
      public String name = "";
      public long end;
      /** The "ends soon" warning of a cake was given. */
      public boolean soon;
      /** When the ready or ran out warning was last given, 0 for never. */
      public long told;
   }

   /** Saved timers, HUD positions and the bubble look. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos list = new HudPos(0.01F, 0.45F);
      public HudPos alert = new HudPos(0.40F, 0.24F);
      public Bubble.Style bubble = style();
      /** Keys: forge1..forge7, kat, cake:stat. */
      public Map<String, Entry> timers = new TreeMap<>();

      static Bubble.Style style() {
         Bubble.Style s = new Bubble.Style();
         s.slideFrom = 2;
         s.seconds = 5.0F;
         return s;
      }

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("reminders", Cfg.class, Cfg::new);
            if (instance.timers == null) instance.timers = new TreeMap<>();
         }
         return instance;
      }

      void save() {
         JsonConfig.save("reminders", this);
      }
   }

   private static boolean on(String key) {
      return Opts.b("reminders", key, true);
   }

   @Override
   public void init() {
      this.bubble.register("Reminder alert", "reminder_alert", this::isEnabled, () -> Cfg.get().save(), "Forge ready", "Refined Diamond",
         new HudPos(0.40F, 0.24F));
      TextHud.register("Reminders", "reminders", () -> Cfg.get().list, new HudPos(0.01F, 0.45F), this::isEnabled, () -> Cfg.get().save(),
         () -> true, () -> 60, this::hud);
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.chat(PlainText.trimmed(message));
      });
      Guard.endTick(mc -> {
         if (!this.isEnabled() || mc.player == null || !Skyblock.inSkyblock()) return;
         long t = Ticks.now();
         if (t % 10 == 0) this.menu(mc);
         if (t % 20 == 5) {
            this.tab();
            this.check();
         }
      });
   }

   /** Milliseconds in a text like "1d 2h 30m" or "1 day 2 hours", 0 for "Completed!" or "Ready!", -1 for anything else. */
   private static long duration(String text) {
      Matcher m = PART.matcher(text);
      long secs = 0;
      boolean any = false;
      while (m.find()) {
         any = true;
         secs += Long.parseLong(m.group(1)) * unit(m.group(2).charAt(0));
      }
      if (any) return secs * 1000L;
      return text.contains("Completed") || text.contains("Ready") || text.contains("READY") ? 0 : -1;
   }

   private static long unit(char c) {
      return switch (c) {
         case 'd' -> 86400L;
         case 'h' -> 3600L;
         case 'm' -> 60L;
         default -> 1L;
      };
   }

   /** How far off the game's rounded text can be: its smallest unit, and a little more. */
   private static long slack(String text) {
      Matcher m = PART.matcher(text);
      long last = 0;
      while (m.find()) last = unit(m.group(2).charAt(0));
      return (last + 90L) * 1000L;
   }

   /** Saves a timer read from the game. The same one seen again keeps its end time and its warnings. */
   private void set(String key, String name, String text) {
      long left = duration(text);
      if (left < 0) return;
      long now = System.currentTimeMillis();
      Cfg c = Cfg.get();
      Entry e = c.timers.get(key);
      if (e != null && e.name.equals(name)) {
         if (left == 0 ? e.end <= now : Math.abs(e.end - now - left) <= slack(text)) return;
      }
      e = new Entry();
      e.name = name;
      e.end = now + left;
      c.timers.put(key, e);
      c.save();
   }

   private void remove(String key) {
      if (Cfg.get().timers.remove(key) != null) Cfg.get().save();
   }

   private void chat(String line) {
      if (line.startsWith("[NPC] Kat:")) {
         // "...you can pick it up in 1 day 2 hours": only lines that say how long.
         String said = line.substring(10);
         if (duration(said) > 0) this.set(KAT, "Pet upgrade", said);
         return;
      }
      if (!line.contains("Yum!")) return;
      Matcher m = CAKE.matcher(line);
      if (!m.find()) return;
      String stat = m.group(1).trim();
      Entry e = new Entry();
      e.name = stat;
      e.end = System.currentTimeMillis() + Long.parseLong(m.group(2)) * 3_600_000L;
      Cfg.get().timers.put("cake:" + stat, e);
      Cfg.get().save();
   }

   private void menu(Minecraft mc) {
      if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
      String title = PlainText.trimmed(screen.getTitle());
      boolean forge = title.equals("The Forge");
      if (!forge && !title.equals("Pet Sitter")) return;
      List<Slot> slots = screen.getMenu().slots;
      int top = slots.size() - 36;
      // The menu's items arrive after it opens: wait for the bottom row.
      if (top < 27 || slots.get(top - 5).getItem().isEmpty()) return;
      if (forge) {
         // Forge slots 1 to 7 are the second row of the menu.
         for (int n = 1; n <= 7; n++) {
            ItemStack stack = slots.get(9 + n).getItem();
            if (stack.isEmpty()) continue;
            String time = menuTime(stack);
            if (time == null) this.remove("forge" + n);
            else this.set("forge" + n, PlainText.trimmed(stack.getHoverName()), time);
         }
         return;
      }
      for (int i = 0; i < top; i++) {
         ItemStack stack = slots.get(i).getItem();
         String time = stack.isEmpty() ? null : menuTime(stack);
         if (time != null) {
            this.set(KAT, PlainText.trimmed(stack.getHoverName()), time);
            return;
         }
      }
      Entry e = Cfg.get().timers.get(KAT);
      if (e != null && e.end <= System.currentTimeMillis()) this.remove(KAT);
   }

   private static String menuTime(ItemStack stack) {
      for (String line : ItemData.lore(stack)) {
         Matcher m = MENU_TIME.matcher(Skyblock.strip(line).trim());
         if (m.find()) return m.group(1);
      }
      return null;
   }

   private void tab() {
      List<String> forges = TabLines.widget("Forges");
      for (int i = 1; i < forges.size(); i++) {
         Matcher m = TAB_FORGE.matcher(Skyblock.strip(forges.get(i)).trim());
         if (!m.find()) continue;
         String key = "forge" + m.group(1);
         String rest = m.group(2);
         int colon = rest.lastIndexOf(": ");
         if (colon > 0) this.set(key, rest.substring(0, colon), rest.substring(colon + 2));
         else if (rest.startsWith("EMPTY")) this.remove(key);
      }
      List<String> sitter = TabLines.widget("Pet Sitter:");
      if (sitter.isEmpty()) return;
      String all = Skyblock.strip(String.join(" ", sitter)).substring("Pet Sitter:".length()).trim();
      if (all.equals("N/A")) {
         this.remove(KAT);
      } else {
         Entry e = Cfg.get().timers.get(KAT);
         this.set(KAT, e == null ? "Pet upgrade" : e.name, all);
      }
   }

   private void check() {
      Cfg c = Cfg.get();
      long now = System.currentTimeMillis();
      long soonAt = Opts.i("reminders", "cakeHours", 2) * 3_600_000L;
      long again = Opts.i("reminders", "repeat", 0) * 60_000L;
      List<String> forge = new ArrayList<>(), soon = new ArrayList<>(), ended = new ArrayList<>();
      String kat = null;
      boolean changed = false;
      for (var it = c.timers.entrySet().iterator(); it.hasNext(); ) {
         Map.Entry<String, Entry> pair = it.next();
         String key = pair.getKey();
         Entry e = pair.getValue();
         if (key.startsWith("cake:")) {
            if (!on("cakes")) continue;
            if (e.end <= now) {
               ended.add(e.name);
               it.remove();
               changed = true;
            } else if (soonAt > 0 && !e.soon && e.end - now <= soonAt) {
               soon.add(e.name);
               e.soon = true;
               changed = true;
            }
            continue;
         }
         boolean isKat = key.equals(KAT);
         if (!on(isKat ? "katAlert" : "forge") || e.end > now || e.told != 0 && (again == 0 || now - e.told < again)) continue;
         e.told = now;
         changed = true;
         if (isKat) kat = e.name;
         else forge.add(e.name);
      }
      if (!changed) return;
      c.save();
      if (!forge.isEmpty()) this.warn("Forge ready", String.join(", ", forge), "§aForge ready: §f" + String.join("§7, §f", forge));
      if (kat != null) this.warn("Kat is done", kat, "§aKat is done: §f" + kat);
      if (!soon.isEmpty()) {
         this.warn("Cakes running out", String.join(", ", soon), "§eCake buffs running out soon: §f" + String.join("§7, §f", soon));
      }
      if (!ended.isEmpty()) {
         this.warn("Cakes ran out", String.join(", ", ended), "§cCake buffs ran out: §f" + String.join("§7, §f", ended));
      }
   }

   private void warn(String title, String sub, String chat) {
      this.bubble.show(title, sub.length() > 60 ? sub.substring(0, 58) + "..." : sub);
      if (on("chat")) Chat.mod(chat);
      ModSounds.play("reminders", SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 1.2F);
   }

   private List<String> hud(boolean preview) {
      if (preview) return List.of("§dReminders", "§7Refined Diamond: §e1h 20m", "§7Kat: §aReady", "§7Cakes (3): §e1d 4h");
      if (!on("list") || !Skyblock.inSkyblock()) return List.of();
      long now = System.currentTimeMillis();
      List<String> out = new ArrayList<>();
      out.add("§dReminders");
      int cakes = 0;
      long first = Long.MAX_VALUE;
      Map<String, Integer> ready = new LinkedHashMap<>();
      for (Map.Entry<String, Entry> pair : Cfg.get().timers.entrySet()) {
         String key = pair.getKey();
         Entry e = pair.getValue();
         if (key.startsWith("cake:")) {
            if (on("cakes") && e.end > now) {
               cakes++;
               first = Math.min(first, e.end);
            }
            continue;
         }
         boolean isKat = key.equals(KAT);
         if (!on(isKat ? "katAlert" : "forge")) continue;
         String label = isKat ? "Kat" : e.name;
         // Several slots of the same item that are done take one line.
         if (e.end <= now) ready.merge(label, 1, Integer::sum);
         else out.add("§7" + label + ": §e" + left(e.end - now));
      }
      ready.forEach((label, n) -> out.add("§7" + label + (n > 1 ? " x" + n : "") + ": §aReady"));
      if (cakes > 0) out.add("§7Cakes (" + cakes + "): §e" + left(first - now));
      return out.size() == 1 ? List.of() : out;
   }

   private static String left(long ms) {
      long s = ms / 1000;
      if (s >= 86400) return s / 86400 + "d " + s % 86400 / 3600 + "h";
      if (s >= 3600) return s / 3600 + "h " + s % 3600 / 60 + "m";
      return s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
            .toggle("forge", "Forge items", true)
            .toggle("katAlert", "Kat pet upgrades", true)
            .toggle("cakes", "Century Cake buffs", true)
            .slider("cakeHours", "Warn for cakes this early", 0, 24, 1, 2, v -> (int) v == 0 ? "Only when gone" : (int) v + " h")
            .slider("repeat", "Remind again while not collected", 0, 60, 5, 0, v -> (int) v == 0 ? "Off" : "Every " + (int) v + " min")
            .toggle("list", "Show the timer list on screen", true)
            .toggle("chat", "Also write it in chat", true)
            .button("Test", "Show", () -> this.bubble.show("Forge ready", "Refined Diamond"))
            .button("Forget all timers", "Clear", () -> {
               Cfg.get().timers.clear();
               Cfg.get().save();
            })
            .bubble(Cfg.get().bubble))
         .onSave(() -> Cfg.get().save()).onReset(() -> Cfg.get().bubble = Cfg.style());
   }
}
