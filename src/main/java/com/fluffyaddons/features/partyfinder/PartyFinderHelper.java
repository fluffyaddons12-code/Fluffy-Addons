package com.fluffyaddons.features.partyfinder;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Palette;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Party Finder helper, ported from NoammAddons (https://github.com/Noamm9/NoammAddons, CC0): missing class letters
 * and the level requirement on each party head, members recoloured by class level and a "Missing:" line in the
 * tooltip, your class read from the Catacombs Gate menu. On top: parties that need your class and that you can join
 * are highlighted, and ones you can't join are dimmed. {@link PartyFinderScreen} is the custom overlay.
 */
public final class PartyFinderHelper extends Feature {
   public static final PartyFinderHelper INSTANCE = new PartyFinderHelper();
   /** NA's order: Archer, Tank, Berserk, Healer, Mage. */
   public static final String[] CLASSES = {"Archer", "Tank", "Berserk", "Healer", "Mage"};
   /** Class colours of the drawn marks, same order: the chat colours, lightened to read on dark cards. */
   static final int[] COLORS = {0xFFFFB454, 0xFF5FD38D, 0xFFFF6B6B, 0xFFF59BEF, 0xFF6FDCF5};
   private static final String[] CODES = {"§6", "§2", "§4", "§d", "§b"};
   private static final Pattern MEMBER = Pattern.compile("^\\s*(\\w{1,16}):?\\s+(Archer|Tank|Berserk|Healer|Mage)\\s*\\((\\d+)\\)\\s*$");
   private static final Pattern LEVEL_REQ = Pattern.compile("Dungeon Level Required:\\s*(\\d+)");
   private static final Pattern SELECTED = Pattern.compile("Currently Selected: (\\w+)");
   private static final Set<Integer> HEAD_SLOTS = Set.of(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 44);

   private PartyFinderHelper() {
      super("partyfinderhelper", "Party Finder Helper", "A custom Party Finder overlay: open classes, level requirement and player stats, highlights parties that need you", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   /** One listed party, read from its head. clazz is empty for groups without dungeon classes (Kuudra). */
   record Member(String name, String clazz, int level, String raw) {
   }

   record Party(String leader, boolean dungeon, boolean master, int floor, String place, String note, List<Member> members,
                List<String> missing, int levelReq, boolean refused) {
      boolean full() {
         return this.members.size() >= 5;
      }

      boolean blocked() {
         int mine = c().catacombsLevel;
         return this.refused || this.full() || this.dungeon && mine > 0 && this.levelReq > mine;
      }

      boolean needsMe() {
         return this.dungeon && !this.blocked() && this.missing.contains(myClass());
      }

      /** "M7", "F5", "E", or "" when the floor isn't known. */
      String badge() {
         return this.floor < 0 ? "" : this.floor == 0 ? "E" : (this.master ? "M" : "F") + this.floor;
      }
   }

   private static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V", "VI", "VII");
   private static final ItemLore[] READ_FROM = new ItemLore[90];
   private static final Party[] READ = new Party[90];

   static String myClass() {
      return CLASSES[Math.max(0, Math.min(4, c().myClass))];
   }

   /** The three rows of seven slots that parties are listed in. */
   static boolean inPartyArea(int slot) {
      return slot != 44 && HEAD_SLOTS.contains(slot);
   }

   static boolean isParty(int slot, ItemStack st) {
      return HEAD_SLOTS.contains(slot) && st.is(Items.PLAYER_HEAD);
   }

   /** The party in a slot, read again only when its item changed. */
   static Party party(int slot, ItemStack st) {
      ItemLore lore = st.get(DataComponents.LORE);
      if (READ[slot] == null || READ_FROM[slot] != lore || lore == null) {
         READ_FROM[slot] = lore;
         READ[slot] = read(st);
      }
      return READ[slot];
   }

   static Party read(ItemStack st) {
      List<Member> members = new ArrayList<>();
      StringBuilder note = new StringBuilder();
      String place = "";
      int req = 0;
      int floor = -1;
      boolean refused = false;
      boolean dungeon = true;
      boolean master = false;
      boolean inNote = false;
      boolean inMembers = false;
      for (String raw : ItemData.lore(st)) {
         String s = Skyblock.strip(raw).trim();
         if (s.isEmpty()) {
            inNote = false;
            inMembers = false;
            continue;
         }
         Matcher m = LEVEL_REQ.matcher(s);
         if (m.find()) {
            req = Integer.parseInt(m.group(1));
            inNote = false;
            continue;
         }
         m = MEMBER.matcher(s);
         if (m.matches()) {
            members.add(new Member(m.group(1), m.group(2), Integer.parseInt(m.group(3)), s));
         } else if (s.startsWith("Dungeon: ")) {
            master = s.contains("Master");
            place = master ? "Master Mode" : "Catacombs";
         } else if (s.startsWith("Floor: ")) {
            String f = s.substring(7);
            place = place.isEmpty() ? f : place;
            floor = f.contains("Entrance") ? 0 : ROMAN.indexOf(f.substring(f.lastIndexOf(' ') + 1)) + 1;
            if (floor == 0 && !f.contains("Entrance")) {
               floor = -1;
            }
         } else if (s.startsWith("Tier: ")) {
            place = s.substring(6);
            dungeon = false;
         } else if (s.startsWith("Note: ")) {
            note.append(s.substring(6));
            inNote = true;
         } else if (s.startsWith("Members:")) {
            inMembers = true;
            inNote = false;
         } else if (inMembers && !s.equals("Empty")) {
            int colon = s.indexOf(':');
            members.add(new Member(colon > 0 ? s.substring(0, colon) : s, "", 0, s));
         } else if (inNote) {
            note.append(' ').append(s);
         }
         if (s.startsWith("Requires ") || s.contains("You do not meet") || s.contains("don't meet the requirements")) {
            refused = true;
         }
      }
      List<String> missing = new ArrayList<>();
      if (dungeon) {
         for (String cl : CLASSES) {
            if (members.stream().noneMatch(m -> m.clazz().equals(cl))) {
               missing.add(cl);
            }
         }
      }
      String name = Skyblock.strip(st.getHoverName().getString()).trim();
      int end = name.indexOf("'s Party");
      return new Party(end > 0 ? name.substring(0, end) : name, dungeon, master, floor, place, note.toString(), members, missing, req, refused);
   }

   static boolean inFinder(AbstractContainerScreen<?> s) {
      return s.getTitle().getString().equals("Party Finder");
   }

   /** Whether the custom overlay draws this screen instead of the chest. */
   public boolean takesOver(Screen screen) {
      return this.isEnabled() && c().overlay && screen instanceof AbstractContainerScreen<?> s && inFinder(s);
   }

   static String levelColor(int l) {
      return l >= 50 ? "§c§l" : l >= 45 ? "§c" : l >= 40 ? "§6" : l >= 35 ? "§d" : l >= 30 ? "§9" : l >= 25 ? "§b" : l >= 20 ? "§2" : l >= 15 ? "§a" : l >= 10 ? "§e" : l >= 5 ? "§f" : "§7";
   }

   static int classIndex(String name) {
      for (int i = 0; i < CLASSES.length; i++) {
         if (CLASSES[i].equalsIgnoreCase(name)) {
            return i;
         }
      }
      return -1;
   }

   @Override
   public void init() {
      Config.get();
      PartyFinderScreen.register();
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || !inFinder(screen) || !isParty(slot.index, slot.getItem())) {
            return;
         }
         Config c = c();
         Party p = party(slot.index, slot.getItem());
         if (c.highlight && p.needsMe()) {
            int rgb = Palette.rgb(c.color, 0.0F);
            Draw.roundFill(g, slot.x, slot.y, 16, 16, 3, Math.round(c.alpha * 2.55F) << 24 | rgb);
            Draw.roundOutline(g, slot.x - 1, slot.y - 1, 18, 18, 4, 0xFF000000 | rgb);
         } else if (c.dimBlocked && p.blocked()) {
            Draw.roundFill(g, slot.x, slot.y, 16, 16, 3, 0xA0100D19);
         }
         var font = Minecraft.getInstance().font;
         g.pose().pushMatrix();
         g.pose().translate(slot.x, slot.y);
         if (c.levelReq && p.levelReq() > 0) {
            String s = "§c" + p.levelReq();
            g.pose().pushMatrix();
            g.pose().translate(16.0F - font.width(s) * 0.6F, 0.0F);
            g.pose().scale(0.6F, 0.6F);
            g.text(font, s, 0, 0, 0xFFFFFFFF, true);
            g.pose().popMatrix();
         }
         if (c.missingLetters) {
            List<String> rows = new ArrayList<>();
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (String m : p.missing()) {
               b.append(CODES[classIndex(m)]).append("§l").append(m.charAt(0));
               if (++n % 2 == 0) {
                  rows.add(b.toString());
                  b.setLength(0);
               }
            }
            if (b.length() > 0) {
               rows.add(b.toString());
            }
            for (int i = 0; i < Math.min(2, rows.size()); i++) {
               g.pose().pushMatrix();
               g.pose().translate(0.0F, i == 1 ? 4.0F : 10.0F);
               g.pose().scale(0.65F, 0.65F);
               g.text(font, rows.get(i), 0, 0, 0xFFFFFFFF, true);
               g.pose().popMatrix();
            }
         }
         g.pose().popMatrix();
      });
      ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || !(mc.gui.screen() instanceof AbstractContainerScreen<?> s)) {
            return;
         }
         String title = s.getTitle().getString();
         if (title.equals("Catacombs Gate")) {
            for (Component l : lines) {
               Matcher m = SELECTED.matcher(Skyblock.strip(l.getString()));
               if (m.find() && classIndex(m.group(1)) >= 0 && c().autoClass) {
                  c().myClass = classIndex(m.group(1));
                  c().save();
               }
            }
            return;
         }
         if (!title.equals("Party Finder") || !stack.is(Items.PLAYER_HEAD)) {
            return;
         }
         boolean stats = c().stats;
         Party p = stats ? read(stack) : null;
         if (stats) {
            PartyStats.want(p);
         }
         boolean classes = false;
         List<String> left = new ArrayList<>(List.of(CLASSES));
         for (int i = 0; i < lines.size(); i++) {
            Matcher m = MEMBER.matcher(Skyblock.strip(lines.get(i).getString()));
            if (m.matches()) {
               int lvl = Integer.parseInt(m.group(3));
               left.remove(m.group(2));
               classes = true;
               if (c().recolor) {
                  int ci = classIndex(m.group(2));
                  lines.set(i, Component.literal(" §b" + m.group(1) + ": " + CODES[ci] + m.group(2) + " " + levelColor(lvl) + lvl));
               }
               if (stats) {
                  lines.set(i, lines.get(i).copy().append(Component.literal("  " + PartyStats.line(m.group(1), p.master(), p.floor()))));
               }
            }
         }
         if (c().missingTooltip && classes && !left.isEmpty()) {
            StringBuilder b = new StringBuilder("§cMissing: §7");
            String mine = myClass();
            for (int i = 0; i < left.size(); i++) {
               String cl = left.get(i);
               b.append(cl.equals(mine) ? CODES[classIndex(cl)] + "§l" + cl : "§7" + cl);
               if (i < left.size() - 1) {
                  b.append("§7, ");
               }
            }
            lines.add(Component.literal(b.toString()));
         }
      });
   }

   public static final class Config {
      private static Config instance;
      /** The custom overlay instead of the chest menu. */
      public boolean overlay = true;
      /** Look up members' Catacombs level, secrets, Magical Power and PB when the mouse rests on a party. */
      public boolean stats = true;
      public int myClass = 4;
      public boolean autoClass = true;
      public int catacombsLevel = 0;
      public boolean levelReq = true;
      public boolean missingLetters = true;
      public boolean missingTooltip = true;
      public boolean recolor = true;
      public boolean highlight = true;
      public int color = 10;
      public int alpha = 45;
      public boolean dimBlocked = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyfinderhelper2", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("partyfinderhelper2", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      SettingsScreen(Screen parent) {
         super("Party Finder Helper", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Custom overlay", () -> c.overlay, v -> c.overlay = v));
         this.rows.add(new Toggle("Player stats (level, secrets, MP, PB)", () -> c.stats, v -> c.stats = v));
         this.rows.add(new Header("You"));
         this.rows.add(new Dropdown("Your class", CLASSES, () -> c.myClass, v -> c.myClass = v));
         this.rows.add(new Toggle("Read class from Catacombs Gate", () -> c.autoClass, v -> c.autoClass = v));
         this.rows.add(new Slider("Your Catacombs level (0 = ignore)", 0, 60, 1, () -> c.catacombsLevel, v -> c.catacombsLevel = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Header("Party marks"));
         this.rows.add(new Toggle("Level requirement", () -> c.levelReq, v -> c.levelReq = v));
         this.rows.add(new Toggle("Class letters", () -> c.missingLetters, v -> c.missingLetters = v));
         this.rows.add(new Toggle("Highlight parties that need you", () -> c.highlight, v -> c.highlight = v));
         this.rows.add(new ColorPicker("Highlight colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Highlight opacity", 0, 100, 1, () -> c.alpha, v -> c.alpha = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Dim parties you can't join", () -> c.dimBlocked, v -> c.dimBlocked = v));
         this.rows.add(new Header("Normal menu tooltip"));
         this.rows.add(new Toggle("Colour members by class level", () -> c.recolor, v -> c.recolor = v));
         this.rows.add(new Toggle("Missing classes list", () -> c.missingTooltip, v -> c.missingTooltip = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
