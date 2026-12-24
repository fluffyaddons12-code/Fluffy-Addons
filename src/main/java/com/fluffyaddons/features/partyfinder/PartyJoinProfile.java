package com.fluffyaddons.features.partyfinder;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.partyreqs.PartyRequirements;
import com.fluffyaddons.features.profileviewer.PvItems;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Party Join Profile: when someone joins the party you lead, prints a small profile with their runs and best S and S+
 * time on the floor your party is queued for. Hypixel doesn't name that floor in chat, so it is read from the menus: the
 * Group Builder you list the party with, and your own party in the Party Finder.
 */
public final class PartyJoinProfile extends Feature {
   public static final PartyJoinProfile INSTANCE = new PartyJoinProfile();
   private static final String[] FLOOR = buildFloors();
   /** Rejoining within this time doesn't print the profile again. */
   private static final long AGAIN_MS = 10_000;
   /** Upgrade stars and their colours are left out of the short names; the hover has them. */
   private static final Pattern STARS = Pattern.compile("(?:§.)*[✪➊➋➌➍➎]");
   private final Map<String, Long> shown = new HashMap<>();
   private static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V", "VI", "VII");
   private static final Pattern PICKED = Pattern.compile("Currently Selected: (?:Floor (\\w+)|(Entrance))");
   /** Index into PartyRequirements.FLOORS of the floor your party was last listed for, -1 until a menu showed it. */
   private static int queued = -1;
   private int ticks;

   private static String[] buildFloors() {
      String[] a = new String[PartyRequirements.FLOORS.length + 1];
      a[0] = "Auto (floor you queued)";
      System.arraycopy(PartyRequirements.FLOORS, 0, a, 1, PartyRequirements.FLOORS.length);
      return a;
   }

   private PartyJoinProfile() {
      super("partyjoinprofile", "Party Join Profile", "When someone joins your party and you lead it, shows their level, secrets, Magical Power, best S and S+ time, armor and hotbar", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "☺";
   }

   @Override
   public int iconColor() {
      return 0xFF6FDCF5;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      PartyTracker.register();
      Guard.endTick(mc -> {
         if (this.isEnabled() && ++this.ticks % 5 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s) {
            readQueued(s);
         }
      });
      PartyTracker.onJoin((name, clazz, level) -> {
         if (!this.isEnabled()) {
            return;
         }
         long now = System.currentTimeMillis();
         this.shown.values().removeIf(t -> now - t > AGAIN_MS);
         if (this.shown.putIfAbsent(name, now) == null) {
            PartyTracker.ifLeader(() -> PartyStats.lookup(name, s -> unpack(name, clazz, level, s)));
         }
      });
   }

   /** Remembers the floor shown by the Group Builder, or by your own party in the Party Finder. */
   private static void readQueued(AbstractContainerScreen<?> s) {
      String title = s.getTitle().getString();
      boolean builder = title.equals("Group Builder");
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !builder && !title.equals("Party Finder")) {
         return;
      }
      var slots = s.getMenu().slots;
      for (int i = 0; i < slots.size() - 36; i++) {
         ItemStack st = slots.get(i).getItem();
         if (st.isEmpty()) {
            continue;
         }
         PartyFinderHelper.Party p = PartyFinderHelper.read(st);
         if (!builder && !p.leader().equalsIgnoreCase(mc.player.getName().getString())) {
            continue;
         }
         int floor = p.floor();
         boolean master = p.master();
         // The builder may name the choice as "Currently Selected" on the floor and dungeon buttons instead.
         if (floor < 0 && builder) {
            for (String raw : ItemData.lore(st)) {
               String line = Skyblock.strip(raw).trim();
               Matcher m = PICKED.matcher(line);
               if (m.find()) {
                  floor = m.group(2) != null ? 0 : ROMAN.indexOf(m.group(1)) + 1;
                  floor = floor == 0 && m.group(2) == null ? -1 : floor;
                  master = queued > 7;
               }
            }
         }
         if (floor >= 0 && p.dungeon()) {
            queued = master && floor > 0 ? 7 + floor : floor;
         }
      }
   }

   /** Unpacks the items off the game thread, then prints. */
   private static void unpack(String name, String clazz, int level, PartyStats.Stats s) {
      Config c = Config.get();
      if (s == null || !c.armor && !c.hotbar) {
         show(name, clazz, level, s, List.of(), List.of());
         return;
      }
      CompletableFuture.runAsync(() -> {
         List<ItemStack> armor = c.armor ? PvItems.decode(s.armor()).reversed() : List.of(); // stored boots first
         List<ItemStack> bag = c.hotbar ? PvItems.decode(s.inventory()) : List.of();
         List<ItemStack> hotbar = bag.subList(0, Math.min(9, bag.size()));
         Minecraft.getInstance().execute(() -> show(name, clazz, level, s, armor, hotbar));
      });
   }

   private static void show(String name, String clazz, int level, PartyStats.Stats s, List<ItemStack> armor, List<ItemStack> hotbar) {
      int ci = PartyFinderHelper.classIndex(clazz);
      MutableComponent head = Component.literal("§b§l" + name);
      if (ci >= 0) {
         head.append(Component.literal(" §8- ")).append(Component.literal(clazz + " " + level).withColor(PartyFinderHelper.COLORS[ci] & 0xFFFFFF));
      }
      head.append(button(" §8[§aProfile§8]", "/pv " + name, "§7Open the full profile"));
      if (Config.get().kick) {
         head.append(button(" §8[§cKick§8]", "/party kick " + name, "§7Kick " + name + " from the party"));
      }
      if (s == null) {
         Chat.mod(head.append(Component.literal("\n§8 No stats (API off or server busy)")));
         return;
      }
      String secrets = s.secrets() >= 1000 ? String.format(Locale.ROOT, "%.1fk", s.secrets() / 1000.0) : String.valueOf((int)s.secrets());
      head.append(Component.literal("\n §7Cata §b" + s.cata() + " §8| §7Secrets §a" + secrets + " §8(§a" + String.format(Locale.ROOT, "%.1f", s.perRun())
         + "§8/run) | §7MP §d" + s.mp()));
      int f = floor(s);
      head.append(Component.literal("\n §7" + PartyRequirements.FLOORS[f] + ": §f" + s.runs()[slot(f)] + " §7runs §8| §7best §eS " + time(s.sTimes()[slot(f)]) + " §8| §bS+ " + time(s.pbs()[slot(f)]) + " §8(hover: all floors)")
         .withStyle(st -> st.withHoverEvent(new HoverEvent.ShowText(Component.literal(all(s))))));
      if (Config.get().armor) {
         items(head, "Armor", armor, s.armor().isEmpty());
      }
      if (Config.get().hotbar) {
         items(head, "Hotbar", hotbar, s.inventory().isEmpty());
      }
      Chat.mod(head);
   }

   /** One line of item names; each shows the whole item when hovered. */
   private static void items(MutableComponent to, String label, List<ItemStack> items, boolean hidden) {
      to.append(Component.literal("\n §7" + label + ": "));
      boolean any = false;
      for (ItemStack st : items) {
         // Everyone has the SkyBlock Menu in their last slot.
         if (st.isEmpty() || Skyblock.strip(st.getHoverName().getString()).startsWith("SkyBlock Menu")) {
            continue;
         }
         MutableComponent tip = st.getHoverName().copy();
         ItemLore lore = st.get(DataComponents.LORE);
         if (lore != null) {
            lore.lines().forEach(l -> tip.append("\n").append(l));
         }
         String name = STARS.matcher(st.getHoverName().getString()).replaceAll("").trim();
         to.append(Component.literal(any ? "§8, " : ""))
            .append(Component.literal(name + (st.getCount() > 1 ? " §8x" + st.getCount() : "")).withStyle(x -> x.withHoverEvent(new HoverEvent.ShowText(tip))));
         any = true;
      }
      if (!any) {
         to.append(Component.literal(hidden ? "§8hidden (API off)" : "§8nothing"));
      }
   }

   /** The chosen floor, else the queued one, else the last one you played, else the highest one they have an S or S+ on. */
   private static int floor(PartyStats.Stats s) {
      int picked = Config.get().floor - 1;
      if (picked < 0) {
         picked = queued;
      }
      if (picked < 0) {
         picked = PartyRequirements.floorIndex();
      }
      if (picked >= 0) {
         return picked;
      }
      for (int f = PartyRequirements.FLOORS.length - 1; f > 0; f--) {
         if (s.sTimes()[slot(f)] > 0 || s.pbs()[slot(f)] > 0) {
            return f;
         }
      }
      return 7;
   }

   /** FLOORS goes E, F1-F7, M1-M7; the stats have an unused master floor 0 in between. */
   private static int slot(int floor) {
      return floor < 8 ? floor : floor + 1;
   }

   private static String all(PartyStats.Stats s) {
      StringBuilder b = new StringBuilder("§7Best §eS §8| §bS+");
      for (int f = 1; f < PartyRequirements.FLOORS.length; f++) {
         b.append("\n§7").append(PartyRequirements.FLOORS[f]).append(" §e").append(time(s.sTimes()[slot(f)])).append(" §8| §b").append(time(s.pbs()[slot(f)]));
      }
      return b.toString();
   }

   private static String time(int sec) {
      return sec <= 0 ? "none" : sec / 60 + ":" + String.format(Locale.ROOT, "%02d", sec % 60);
   }

   private static Component button(String label, String command, String tip) {
      return Component.literal(label).withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal(tip))));
   }

   public static final class Config {
      private static Config instance;
      /** 0 = the floor you queued, else an index into PartyRequirements.FLOORS plus one. */
      public int floor = 0;
      public boolean kick = true;
      public boolean armor = true;
      public boolean hotbar = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyjoinprofile", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("partyjoinprofile", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Party Join Profile", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Floor to show times for", FLOOR, () -> c.floor, v -> c.floor = v));
         this.rows.add(new Toggle("Armor they wear", () -> c.armor, v -> c.armor = v));
         this.rows.add(new Toggle("Hotbar", () -> c.hotbar, v -> c.hotbar = v));
         this.rows.add(new Toggle("Kick button", () -> c.kick, v -> c.kick = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
