package com.fluffyaddons.features.partyreqs;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.Dungeon;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PartyTracker;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.ProfileLookup;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.profileviewer.PvItems;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Party Requirements: when someone joins your dungeon group from the Party Finder, looks up their profile (Magical
 * Power, personal best on the floor, items they own) and kicks them if they miss a requirement. Settings per floor.
 * Does nothing unless you are the party leader.
 */
public final class PartyRequirements extends Feature {
   public static final PartyRequirements INSTANCE = new PartyRequirements();
   public static final String[] FLOORS = {"Entrance", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "M1", "M2", "M3", "M4", "M5", "M6", "M7"};
   static final String[] CHECK = buildCheck();
   static final String[] PB_KIND = {"S+", "S", "Any completion"};
   private static final Pattern DUNGEON_JOIN = Pattern.compile("^Party Finder > (\\w{1,16}) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");
   private static final Pattern SET_CLASS = Pattern.compile("^Party Finder > (\\w{1,16}) set their class to (\\w+) Level \\d+!");
   private static final Pattern MY_CLASS = Pattern.compile("^You have selected the (\\w+) Dungeon Class!");
   /** Party members' classes, as far as Party Finder chat has named them. */
   private final Map<String, String> classes = new HashMap<>();
   /** Your own class from chat, empty until you pick one while the game is open. */
   private String myClass = "";
   private static final String[] BAGS = {"inv_contents", "ender_chest_contents", "wardrobe_contents", "equipment_contents", "inv_armor", "personal_vault_contents"};

   private static String[] buildCheck() {
      String[] a = new String[FLOORS.length + 1];
      a[0] = "Auto (last floor played)";
      System.arraycopy(FLOORS, 0, a, 1, FLOORS.length);
      return a;
   }

   private PartyRequirements() {
      super("partyrequirements", "Party Requirements", "Kicks Party Finder joiners who miss your Magical Power, PB or item requirements (per floor) or join on a class you already have. Only works while you are the party leader", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⛔";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static void msg(String s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.sendSystemMessage(Component.literal("§d[Fluffy-Addons] §7" + s));
      }
   }

   /** 0-14 index into FLOORS, or -1. */
   public static int floorIndex() {
      Config c = Config.get();
      return c.checkFloor > 0 ? c.checkFloor - 1 : c.lastFloor;
   }

   @Override
   public void init() {
      Config.get();
      PartyTracker.register();
      Guard.endTick(mc -> {
         if (mc.level != null && mc.level.getGameTime() % 40 == 0 && Dungeon.inDungeon()) {
            int f = Dungeon.floor();
            if (f >= 0) {
               int idx = Dungeon.master() && f > 0 ? 7 + f : f;
               Config c = Config.get();
               if (c.lastFloor != idx) {
                  c.lastFloor = idx;
                  c.save();
               }
            }
         }
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay) {
            return;
         }
         String text = PlainText.trimmed(message);
         Matcher set = SET_CLASS.matcher(text);
         if (set.find()) {
            this.learnClass(set.group(1), set.group(2));
            return;
         }
         Matcher own = MY_CLASS.matcher(text);
         if (own.find()) {
            this.myClass = own.group(1);
            return;
         }
         Matcher m = DUNGEON_JOIN.matcher(text);
         if (!m.find()) {
            return;
         }
         String name = m.group(1);
         String clazz = m.group(2);
         // Classes of players who have since left don't count.
         this.classes.keySet().retainAll(PartyTracker.MEMBERS);
         this.learnClass(name, clazz);
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || name.equalsIgnoreCase(mc.player.getName().getString())) {
            return;
         }
         if (Config.get().kickDupes) {
            String holder = this.holder(name, clazz);
            if (holder != null) {
               PartyTracker.ifLeader(() -> kick(name, holder + " is already " + clazz, "duplicate class: " + clazz));
               return;
            }
            String me = mc.player.getName().getString();
            if (this.myClass.isEmpty()) {
               PartyTracker.ifLeader(() -> this.checkOwnClass(me, name, clazz, () -> this.requirements(name)));
               return;
            }
         }
         this.requirements(name);
      });
   }

   private void learnClass(String name, String clazz) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && name.equalsIgnoreCase(mc.player.getName().getString())) {
         this.myClass = clazz;
      } else {
         this.classes.put(name, clazz);
      }
   }

   /** Who already has this class, or null. */
   private String holder(String joiner, String clazz) {
      Minecraft mc = Minecraft.getInstance();
      String me = mc.player.getName().getString();
      if (this.myClass.equalsIgnoreCase(clazz)) {
         return me;
      }
      for (Map.Entry<String, String> e : this.classes.entrySet()) {
         if (!e.getKey().equals(joiner) && e.getValue().equalsIgnoreCase(clazz)) {
            return e.getKey();
         }
      }
      return null;
   }

   /** Chat hasn't named your class yet: take the one selected on your profile. */
   private void checkOwnClass(String me, String joiner, String clazz, Runnable otherwise) {
      ProfileLookup.get(me).whenComplete((res, err) -> {
         JsonObject mem = err == null ? member(res.body()) : null;
         String mine = mem == null ? null : str(mem, "dungeons.selected_dungeon_class");
         Minecraft.getInstance().execute(() -> {
            if (mine != null && this.myClass.isEmpty()) {
               this.myClass = mine;
            }
            if (this.myClass.equalsIgnoreCase(clazz)) {
               PartyTracker.ifLeader(() -> kick(joiner, me + " is already " + clazz, "duplicate class: " + clazz));
            } else {
               otherwise.run();
            }
         });
      });
   }

   private void requirements(String name) {
      int fi = floorIndex();
      if (fi < 0) {
         PartyTracker.ifLeader(() -> msg("§eParty Requirements: no floor known yet. Pick one in the settings."));
         return;
      }
      Floor req = Config.get().floors.get(fi);
      if (!req.enabled || (req.mp <= 0 && req.pb <= 0 && req.items.isBlank())) {
         return;
      }
      PartyTracker.ifLeader(() -> check(name, fi, req));
   }

   private static void kick(String name, String reason, String partyReason) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         return;
      }
      msg("§cKicking " + name + ": " + reason);
      if (Config.get().tellParty) {
         mc.getConnection().sendCommand("pc Kicking " + name + " (" + partyReason + ")");
      }
      mc.getConnection().sendCommand("party kick " + name);
   }

   /** The selected profile's data from a lookup answer, or null. */
   private static JsonObject member(String body) {
      JsonObject member = null;
      try {
         JsonObject o = JsonParser.parseString(body).getAsJsonObject();
         if (o.has("ok") && o.get("ok").getAsBoolean()) {
            for (JsonElement e : o.getAsJsonArray("profiles")) {
               JsonObject p = e.getAsJsonObject();
               if (member == null || p.has("selected") && p.get("selected").getAsBoolean()) {
                  if (p.has("member") && p.get("member").isJsonObject()) {
                     member = p.getAsJsonObject("member");
                  }
               }
            }
         }
      } catch (Exception ignored) {
      }
      return member;
   }

   private void check(String name, int fi, Floor req) {
      ProfileLookup.get(name).whenComplete((res, err) -> {
         JsonObject mem = err == null ? member(res.body()) : null;
         List<String> fails = mem == null ? null : this.fails(mem, fi, req);
         Minecraft.getInstance().execute(() -> {
            // The party may have been transferred while the profile was loading.
            if (!PartyTracker.isLeader()) {
               return;
            }
            if (fails == null) {
               msg("§eCouldn't check " + name + "'s profile (API off or server busy).");
               return;
            }
            if (fails.isEmpty()) {
               if (Config.get().announcePass) {
                  msg("§a" + name + " meets the " + FLOORS[fi] + " requirements.");
               }
               return;
            }
            String why = String.join(", ", fails);
            kick(name, why, FLOORS[fi] + " reqs: " + why.replace("§", ""));
         });
      });
   }

   private static double num(JsonObject o, String path) {
      JsonElement e = o;
      for (String k : path.split("\\.")) {
         if (e == null || !e.isJsonObject() || !e.getAsJsonObject().has(k)) {
            return 0;
         }
         e = e.getAsJsonObject().get(k);
      }
      try {
         return e.getAsDouble();
      } catch (Exception x) {
         return 0;
      }
   }

   private static String str(JsonObject o, String path) {
      JsonElement e = o;
      for (String k : path.split("\\.")) {
         if (e == null || !e.isJsonObject() || !e.getAsJsonObject().has(k)) {
            return null;
         }
         e = e.getAsJsonObject().get(k);
      }
      return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
   }

   private List<String> fails(JsonObject mem, int fi, Floor req) {
      List<String> out = new ArrayList<>();
      if (req.mp > 0) {
         int mp = (int) num(mem, "accessory_bag_storage.highest_magical_power");
         if (mp < req.mp) {
            out.add("MP " + mp + " < " + req.mp);
         }
      }
      if (req.pb > 0) {
         String type = fi >= 8 ? "master_catacombs" : "catacombs";
         int floor = fi >= 8 ? fi - 7 : fi;
         String key = req.pbKind == 0 ? "fastest_time_s_plus" : req.pbKind == 1 ? "fastest_time_s" : "fastest_time";
         double ms = num(mem, "dungeons.dungeon_types." + type + "." + key + "." + floor);
         int sec = (int) Math.round(ms / 1000.0);
         if (ms <= 0) {
            out.add("no " + PB_KIND[req.pbKind] + " PB");
         } else if (sec > req.pb) {
            out.add("PB " + time(sec) + " > " + time(req.pb));
         }
      }
      if (!req.items.isBlank()) {
         Set<String> want = new HashSet<>();
         for (String s : req.items.split(",")) {
            String t = s.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
            if (!t.isEmpty()) {
               want.add(t);
            }
         }
         Set<String> have = owned(mem);
         if (have == null) {
            out.add("inventory API off");
         } else {
            List<String> missing = new ArrayList<>();
            for (String w : want) {
               if (!have.contains(w)) {
                  missing.add(w);
               }
            }
            if (req.allItems ? !missing.isEmpty() : missing.size() == want.size()) {
               out.add("missing " + String.join("/", req.allItems ? missing : new ArrayList<>(want)));
            }
         }
      }
      return out;
   }

   /** SkyBlock ids of every item in their inventory, ender chest, backpacks, wardrobe, equipment, vault; null if API off. */
   private static Set<String> owned(JsonObject mem) {
      if (!mem.has("inventory") || !mem.get("inventory").isJsonObject()) {
         return null;
      }
      JsonObject inv = mem.getAsJsonObject("inventory");
      List<String> blobs = new ArrayList<>();
      for (String b : BAGS) {
         String d = str(inv, b + ".data");
         if (d != null) {
            blobs.add(d);
         }
      }
      if (inv.has("backpack_contents") && inv.get("backpack_contents").isJsonObject()) {
         for (var e : inv.getAsJsonObject("backpack_contents").entrySet()) {
            if (e.getValue().isJsonObject()) {
               String d = str(e.getValue().getAsJsonObject(), "data");
               if (d != null) {
                  blobs.add(d);
               }
            }
         }
      }
      if (blobs.isEmpty()) {
         return null;
      }
      Set<String> ids = new HashSet<>();
      for (String b : blobs) {
         for (ItemStack st : PvItems.decode(b)) {
            if (!st.isEmpty()) {
               String id = ItemData.id(st);
               if (!id.isEmpty()) {
                  ids.add(id.toUpperCase(Locale.ROOT));
               }
            }
         }
      }
      return ids;
   }

   static String time(int sec) {
      return sec / 60 + ":" + String.format(Locale.ROOT, "%02d", sec % 60);
   }

   public static final class Floor {
      public boolean enabled = false;
      public int mp = 0;
      public int pb = 0;
      public int pbKind = 0;
      public String items = "";
      public boolean allItems = false;
   }

   public static final class Config {
      private static Config instance;
      public int checkFloor = 0;
      public int lastFloor = -1;
      public boolean tellParty = true;
      /** Kick a joiner whose class someone in the party already has. */
      public boolean kickDupes = false;
      public boolean announcePass = false;
      public List<Floor> floors = new ArrayList<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyrequirements", Config.class, Config::new);
            if (instance.floors == null) {
               instance.floors = new ArrayList<>();
            }
            while (instance.floors.size() < FLOORS.length) {
               instance.floors.add(new Floor());
            }
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("partyrequirements", this);
      }
   }

   static final class SettingsScreen extends FluffyScreen {
      private static final Set<Integer> OPEN = new HashSet<>();

      SettingsScreen(Screen parent) {
         super("Party Requirements", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Floor to check", CHECK, () -> c.checkFloor, v -> c.checkFloor = v));
         this.rows.add(new Toggle("Kick duplicate classes", () -> c.kickDupes, v -> c.kickDupes = v));
         this.rows.add(new Toggle("Say the reason in party chat", () -> c.tellParty, v -> c.tellParty = v));
         this.rows.add(new Toggle("Tell me when someone passes", () -> c.announcePass, v -> c.announcePass = v));
         this.rows.add(new Header("Floors (click to open)"));
         for (int i = 0; i < FLOORS.length; i++) {
            int fi = i;
            Floor f = c.floors.get(i);
            boolean open = OPEN.contains(i);
            String sum = f.enabled ? "§a on" : "§8 off";
            this.rows.add(new Action((open ? "▾ " : "▸ ") + FLOORS[i] + sum, () -> {
               if (!OPEN.remove(fi)) {
                  OPEN.add(fi);
               }
               this.save();
               this.rebuild();
            }));
            if (!open) {
               continue;
            }
            this.rows.add(new Toggle("   Requirements on", () -> f.enabled, v -> f.enabled = v));
            this.rows.add(new Slider("   Min Magical Power (0 = off)", 0, 2000, 10, () -> f.mp, v -> f.mp = (int) Math.round(v), v -> Math.round(v) == 0 ? "off" : String.valueOf(Math.round(v))));
            this.rows.add(new Slider("   Max PB (0 = off)", 0, 900, 5, () -> f.pb, v -> f.pb = (int) Math.round(v), v -> Math.round(v) == 0 ? "off" : time((int) Math.round(v))));
            this.rows.add(new Dropdown("   PB rank", PB_KIND, () -> f.pbKind, v -> f.pbKind = v));
            this.rows.add(new TextInput("   Items (SkyBlock ids, comma)", "TERMINATOR, HYPERION", 200, () -> f.items, v -> f.items = v));
            this.rows.add(new Toggle("   Need all items (off = any one)", () -> f.allItems, v -> f.allItems = v));
         }
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
