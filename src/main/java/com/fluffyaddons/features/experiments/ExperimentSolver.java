package com.fluffyaddons.features.experiments;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.PacketHooks;
import com.fluffyaddons.core.util.PlainText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;

/**
 * Experimentation Table solvers: Chronomatron (remembers the flashed order), Ultrasequencer (remembers the numbered
 * order) and Superpairs (remembers every revealed item and marks pairs).
 */
public final class ExperimentSolver extends Feature {
   private static final java.util.regex.Pattern RX_ROUND = java.util.regex.Pattern.compile("Round: (\\d{1,3})");
   private static final java.util.regex.Pattern RX_NUMBER = java.util.regex.Pattern.compile("\\d{1,3}");
   private static final java.util.regex.Pattern RX_FMT = java.util.regex.Pattern.compile("\\u00a7.");
   public static final ExperimentSolver INSTANCE = new ExperimentSolver();
   private enum Game { NONE, CHRONO, ULTRA, PAIRS }

   private Game game = Game.NONE;
   private String lastTitle = "";
   private long ticks;
   /** True while the menu shows the order (glowstone), false while its timer (clock) runs. */
   private boolean showing = true;
   private boolean turn;
   private final ChronoReader chrono = new ChronoReader();
   /** Ultrasequencer: (number, slot), sorted by number. */
   private final List<int[]> ultra = new ArrayList<>();
   /** Last seen item per slot: the server sends a new one on every change, so the same object means no change. */
   private final ItemStack[] prev = new ItemStack[SLOTS];
   /** Superpairs: every card seen so far, and what it is worth telling apart by. */
   private final Map<Integer, Card> cards = new LinkedHashMap<>();
   /** Highlight per slot, 0 = none. */
   private final int[] colors = new int[SLOTS];
   private List<String> panel;
   private int rounds;
   private int announced;

   private static final class Card {
      ItemStack item;
      String key;
      String label;
      boolean up;
      boolean powerup;
      boolean collected;
   }

   private static final int SLOTS = 54;
   /** The board is rows 2 to 5; slot 4 tells the round and slot 49 the state. */
   private static final int BOARD = 9;
   private static final int BOARD_END = 45;
   private static final int ROUND_SLOT = 4;
   private static final int STATE_SLOT = 49;
   private static final int FIRST = 0xB000FF00;
   private static final int SECOND = 0x90FFFF00;
   private static final int MATCHED = 0x8000FF00;
   private static final int MATCH = 0x80FFFF00;
   private static final int POWERUP = 0x80FF00FF;

   private ExperimentSolver() {
      super("experimentsolver", "Experiment Solvers", "Solves Chronomatron, Ultrasequencer and Superpairs at the Experimentation Table", Category.MISC, false);
   }

   public static final class Config {
      private static Config instance;
      public boolean chronomatron = true;
      public boolean chronoShowNext = true;
      public boolean ultrasequencer = true;
      public boolean ultraNumbers = true;
      public boolean superpairs = true;
      public boolean pairsShowItems = true;
      public boolean pairsHighlightMatches = true;
      public boolean pairsHighlightPowerups = true;
      public boolean pairsNames = true;
      public boolean pairsPanel = true;
      public boolean blockWrongClicks = true;
      public int overrideKey = 341;
      public boolean maxClicksMessage = true;
      public int chronoMaxRound = 12;
      public int ultraMaxRound = 9;

      public static Config get() {
         if (instance == null) instance = JsonConfig.load("experimentsolver", Config.class, Config::new);
         return instance;
      }

      public void save() {
         JsonConfig.save("experimentsolver", this);
      }
   }

   private static Config c() {
      return Config.get();
   }

   @Override
   public String icon() {
      return "\u270e";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new FluffyScreen("Experiment Solvers", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Header("Chronomatron"));
            this.rows.add(new Toggle("Solve Chronomatron", () -> c.chronomatron, v -> c.chronomatron = v));
            this.rows.add(new Toggle("Show the colour after next", () -> c.chronoShowNext, v -> c.chronoShowNext = v));
            this.rows.add(new Header("Ultrasequencer"));
            this.rows.add(new Toggle("Solve Ultrasequencer", () -> c.ultrasequencer, v -> c.ultrasequencer = v));
            this.rows.add(new Toggle("Show numbers on slots", () -> c.ultraNumbers, v -> c.ultraNumbers = v));
            this.rows.add(new Header("Superpairs"));
            this.rows.add(new Toggle("Solve Superpairs", () -> c.superpairs, v -> c.superpairs = v));
            this.rows.add(new Toggle("Show hidden items", () -> c.pairsShowItems, v -> c.pairsShowItems = v));
            this.rows.add(new Toggle("Show item names", () -> c.pairsNames, v -> c.pairsNames = v));
            this.rows.add(new Toggle("Show Collected / Found panel", () -> c.pairsPanel, v -> c.pairsPanel = v));
            this.rows.add(new Toggle("Highlight matching pairs", () -> c.pairsHighlightMatches, v -> c.pairsHighlightMatches = v));
            this.rows.add(new Toggle("Highlight power-ups", () -> c.pairsHighlightPowerups, v -> c.pairsHighlightPowerups = v));
            this.rows.add(new Header("General"));
            this.rows.add(new Toggle("Block wrong clicks", () -> c.blockWrongClicks, v -> c.blockWrongClicks = v));
            this.rows.add(new KeyCapture("  Hold to allow any click", () -> c.overrideKey, v -> c.overrideKey = v));
            this.rows.add(new Toggle("Message at max clicks", () -> c.maxClicksMessage, v -> c.maxClicksMessage = v));
            this.rows.add(new Slider("  Chronomatron max round", 1, 20, 1, () -> c.chronoMaxRound, v -> c.chronoMaxRound = (int) v, v -> String.valueOf((int) v)));
            this.rows.add(new Slider("  Ultrasequencer max round", 1, 20, 1, () -> c.ultraMaxRound, v -> c.ultraMaxRound = (int) v, v -> String.valueOf((int) v)));
         }

         @Override
         protected void save() {
            c().save();
         }
      };
   }

   private boolean on(Game g) {
      Config c = c();
      return switch (g) {
         case CHRONO -> c.chronomatron;
         case ULTRA -> c.ultrasequencer;
         case PAIRS -> c.superpairs;
         default -> false;
      };
   }

   private static String id(ItemStack s) {
      return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
   }

   private static boolean top(Slot slot) {
      return slot.container != Minecraft.getInstance().player.getInventory();
   }

   private static boolean board(int slot) {
      return slot >= BOARD && slot < BOARD_END;
   }

   private static String name(ItemStack st) {
      return RX_FMT.matcher(PlainText.of(st.getHoverName())).replaceAll("").trim();
   }

   /** "red" for red stained glass and red terracotta; anything else is "". */
   private static final Map<Item, String> COLOUR = new java.util.IdentityHashMap<>();
   private static final Map<Item, Boolean> TERRACOTTA = new java.util.IdentityHashMap<>();

   private static String colour(ItemStack st) {
      return COLOUR.computeIfAbsent(st.getItem(), i -> {
         String id = BuiltInRegistries.ITEM.getKey(i).getPath();
         if (id.endsWith("_glazed_terracotta")) return "";
         for (String end : new String[] {"_stained_glass", "_terracotta"}) {
            if (id.endsWith(end)) return id.substring(0, id.length() - end.length());
         }
         return "";
      });
   }

   /** The colour a Chronomatron tile flashes in (it turns from glass to terracotta), or null. */
   private static String litColour(ItemStack st) {
      boolean lit = TERRACOTTA.computeIfAbsent(st.getItem(), i -> BuiltInRegistries.ITEM.getKey(i).getPath().endsWith("_terracotta"));
      String c = lit ? colour(st) : "";
      return c.isEmpty() ? null : c;
   }

   /** A face-down or empty Superpairs slot. */
   private static boolean hidden(ItemStack st) {
      if (st.isEmpty()) return true;
      String id = id(st);
      return id.endsWith("stained_glass") || id.endsWith("stained_glass_pane");
   }

   private static boolean isDye(ItemStack st) {
      return st.getItem() instanceof DyeItem || st.is(Items.INK_SAC) || st.is(Items.BONE_MEAL) || st.is(Items.LAPIS_LAZULI) || st.is(Items.COCOA_BEANS);
   }

   private boolean active() {
      return this.isEnabled() && this.game != Game.NONE && this.on(this.game);
   }

   @Override
   public void init() {
      Guard.endTick(this::tick);
      PacketHooks.register(p -> {
         if (this.game != Game.CHRONO || !this.active()) return false;
         var player = Minecraft.getInstance().player;
         if (player == null) return false;
         if (p instanceof ClientboundContainerSetSlotPacket s) {
            if (s.getContainerId() == player.containerMenu.containerId) this.chronoSlot(s.getSlot(), s.getItem());
         } else if (p instanceof ClientboundContainerSetContentPacket s && s.containerId() == player.containerMenu.containerId) {
            for (int i = 0; i < SLOTS && i < s.items().size(); i++) this.chronoSlot(i, s.items().get(i));
         }
         return false;
      });
      ContainerHooks.CLICKS.add((screen, e) -> {
         if (!this.active() || this.game == Game.PAIRS || !this.turn) return false;
         Slot h = ContainerHooks.hovered(screen);
         Minecraft mc = Minecraft.getInstance();
         if (h == null || !top(h) || !board(h.index) || mc.gameMode == null) return false;
         // Sent as a middle click: a normal one puts the tile on the cursor until the server answers, and two quick
         // ones on the same tile send a third, "collect all" click that the game would count as a wrong one.
         mc.gameMode.handleContainerInput(screen.getMenu().containerId, h.index, 2, ContainerInput.CLONE, mc.player);
         return true;
      });
      // Every way of clicking a slot (mouse or keys) comes through here just before it is sent.
      ContainerHooks.SLOT_INPUTS.add((screen, slot, button, input) -> {
         if (!this.active() || this.game == Game.PAIRS || !this.turn || !board(slot)) return false;
         Boolean right = this.isRight(screen, slot);
         if (right != null && !right) return c().blockWrongClicks && !overrideHeld();
         this.onSlotClicked();
         this.recolor(screen);
         return false;
      });
      net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> acs) {
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((sc, g, mx, my, pt) -> {
               this.drawOverlay(acs, g);
               this.drawPanel(acs, g);
            });
         }
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.active() || !top(slot) || this.game == Game.PAIRS) return;
         int hc = slot.index < SLOTS ? this.colors[slot.index] : 0;
         if (hc != 0) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, hc);
      });
   }

   /** Drawn in a later layer than the slot items, so it covers the glass / dye underneath. */
   private void drawOverlay(AbstractContainerScreen<?> s, net.minecraft.client.gui.GuiGraphicsExtractor g) {
      if (!this.active()) return;
      Config c = c();
      var font = Minecraft.getInstance().font;
      int ox = ContainerHooks.left(s), oy = ContainerHooks.top(s);
      g.nextStratum();
      for (Slot slot : s.getMenu().slots) {
         if (!top(slot)) continue;
         int x = ox + slot.x, y = oy + slot.y;
         if (this.game == Game.PAIRS) {
            Card card = this.cards.get(slot.index);
            if (card != null && c.pairsShowItems && !card.up) {
               g.fill(x, y, x + 16, y + 16, 0xFF101018);
               g.item(card.item, x, y);
               if (c.pairsNames) {
                  String n = card.label;
                  if (n.length() > 12) n = n.substring(0, 12);
                  g.pose().pushMatrix();
                  g.pose().translate(x + 1, y + 12);
                  g.pose().scale(0.5f, 0.5f);
                  g.text(font, n, 0, 0, 0xFFFFFFFF, true);
                  g.pose().popMatrix();
               }
            }
            int pc = slot.index < SLOTS ? this.colors[slot.index] : 0;
            if (pc != 0) outline(g, x, y, pc | 0xFF000000);
            continue;
         }
         int hc = slot.index < SLOTS ? this.colors[slot.index] : 0;
         if (hc != 0) {
            outline(g, x, y, hc | 0xFF000000);
            outline(g, x + 1, y + 1, 14, hc | 0xFF000000);
         }
         if (this.game == Game.ULTRA && this.turn && c.ultraNumbers) {
            for (int[] u : this.ultra) {
               if (u[1] != slot.index) continue;
               // whole square tinted (next = green, after = yellow, rest = blue), number on a small dark plate on top
               String t = String.valueOf(u[0]);
               boolean first = this.ultra.get(0) == u, second = this.ultra.size() > 1 && this.ultra.get(1) == u;
               int tint = first ? 0xFF22CC22 : second ? 0xFFDDCC22 : 0xFF3366DD;
               g.fill(x, y, x + 16, y + 16, (tint & 0x00FFFFFF) | 0xD0000000);
               outline(g, x, y, tint);
               g.fill(x + 3, y + 3, x + 13, y + 13, 0xB0000000);
               g.pose().pushMatrix();
               g.pose().translate(x + 8, y + 4);
               float sc = t.length() > 1 ? 1.0f : 1.4f;
               g.pose().scale(sc, sc);
               int col = 0xFFFFFFFF;
               g.text(font, t, -font.width(t) / 2, 0, col, true);
               g.pose().popMatrix();
            }
         }
      }
   }

   private static void outline(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int c) {
      g.fill(x, y, x + 16, y + 1, c);
      g.fill(x, y + 15, x + 16, y + 16, c);
      g.fill(x, y + 1, x + 1, y + 15, c);
      g.fill(x + 15, y + 1, x + 16, y + 15, c);
   }

   private static void outline(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int size, int c) {
      g.fill(x, y, x + size, y + 1, c);
      g.fill(x, y + size - 1, x + size, y + size, c);
      g.fill(x, y + 1, x + 1, y + size - 1, c);
      g.fill(x + size - 1, y + 1, x + size, y + size - 1, c);
   }

   /** Popout beside the Superpairs menu: collected pairs and single items found so far. */
   private void drawPanel(AbstractContainerScreen<?> s, net.minecraft.client.gui.GuiGraphicsExtractor g) {
      if (!this.active() || this.game != Game.PAIRS || !c().pairsPanel) return;
      var font = Minecraft.getInstance().font;
      if (this.panel == null) this.panel = this.panelLines();
      List<String> lines = this.panel;
      int w = 0;
      for (String l : lines) w = Math.max(w, font.width(l));
      int x = ContainerHooks.left(s) + s.imageWidth + 6, y = ContainerHooks.top(s);
      if (x + w + 12 > s.width) x = Math.max(2, ContainerHooks.left(s) - w - 18);
      int h = lines.size() * 10 + 8;
      g.fill(x, y, x + w + 12, y + h, 0xD0101018);
      g.fill(x, y, x + 2, y + h, 0xFFAA55FF);
      for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + 7, y + 5 + i * 10, 0xFFFFFFFF, true);
   }

   private List<String> panelLines() {
      Map<String, Integer> collected = new LinkedHashMap<>();
      Map<String, Integer> singles = new LinkedHashMap<>();
      Map<String, Integer> open = new HashMap<>();
      for (Card k : this.cards.values()) if (!k.collected) open.merge(k.key, 1, Integer::sum);
      for (Card k : this.cards.values()) {
         if (k.powerup) continue;
         if (k.collected) collected.merge(k.label, 1, Integer::sum);
         else if (open.get(k.key) == 1) singles.merge(k.label, 1, Integer::sum);
      }
      List<String> lines = new ArrayList<>();
      lines.add("\u00a7a\u00a7lCollected");
      if (collected.isEmpty()) lines.add("\u00a78  none yet");
      collected.forEach((n, k) -> lines.add("\u00a77  " + n + (k > 2 ? " \u00a78x" + k / 2 : "")));
      lines.add("");
      lines.add("\u00a7e\u00a7lFound (singular)");
      if (singles.isEmpty()) lines.add("\u00a78  none yet");
      singles.forEach((n, k) -> lines.add("\u00a77  " + n + (k > 1 ? " \u00a78x" + k : "")));
      return lines;
   }

   /** null = no solution known, else whether this slot is the next correct one. */
   private Boolean isRight(AbstractContainerScreen<?> s, int idx) {
      if (this.game == Game.CHRONO) {
         String next = this.chrono.next(0);
         return next == null ? null : next.equals(colour(s.getMenu().getSlot(idx).getItem()));
      }
      return this.ultra.isEmpty() ? null : this.ultra.get(0)[1] == idx;
   }

   private void onSlotClicked() {
      if (this.game == Game.CHRONO) this.chrono.clicked();
      else if (!this.ultra.isEmpty()) this.ultra.remove(0);
   }

   private static boolean overrideHeld() {
      int k = c().overrideKey;
      return k > 0 && com.mojang.blaze3d.platform.InputConstants.isKeyDown(k);
   }

   /** The menu went back to showing the order, so the round before was completed. */
   private void roundDone() {
      this.rounds++;
      int max = this.game == Game.CHRONO ? c().chronoMaxRound : c().ultraMaxRound;
      if (!c().maxClicksMessage || this.rounds < max || this.announced >= max) return;
      this.announced = max;
      String name = this.game == Game.CHRONO ? "Chronomatron" : "Ultrasequencer";
      var p = Minecraft.getInstance().player;
      if (p != null) p.sendSystemMessage(Component.literal("\u00a7d[Fluffy-Addons] \u00a7a" + name + ": max clicks reached (round " + this.rounds + "), you can leave now!"));
      Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.0f));
   }

   /** One Chronomatron slot update, straight from the server. */
   private void chronoSlot(int slot, ItemStack st) {
      if (board(slot)) {
         this.chrono.slot(slot, litColour(st), this.ticks);
      } else if (slot == ROUND_SLOT) {
         var m = RX_ROUND.matcher(name(st));
         if (m.matches()) this.chrono.round(Integer.parseInt(m.group(1)));
      } else if (slot == STATE_SLOT && !st.isEmpty()) {
         this.chrono.showing(!isTimer(st), this.ticks);
      }
   }

   private static boolean isTimer(ItemStack st) {
      return st.is(Items.CLOCK) || name(st).startsWith("Timer:");
   }

   private void reset() {
      this.chrono.reset();
      this.showing = true;
      this.turn = false;
      this.ultra.clear();
      this.cards.clear();
      this.panel = null;
      java.util.Arrays.fill(this.prev, null);
      java.util.Arrays.fill(this.colors, 0);
      this.rounds = 0;
      this.announced = 0;
   }

   private void tick(Minecraft mc) {
      this.ticks++;
      AbstractContainerScreen<?> screen = mc.gui.screen() instanceof AbstractContainerScreen<?> s ? s : null;
      if (screen == null) {
         if (this.game != Game.NONE) this.reset();
         this.game = Game.NONE;
         this.lastTitle = "";
         return;
      }
      String title = RX_FMT.matcher(PlainText.of(screen.getTitle())).replaceAll("");
      boolean opened = !title.equals(this.lastTitle);
      if (opened) {
         this.lastTitle = title;
         this.reset();
         if (title.startsWith("Chronomatron (")) this.game = Game.CHRONO;
         else if (title.startsWith("Ultrasequencer (")) this.game = Game.ULTRA;
         else if (title.startsWith("Superpairs (")) this.game = Game.PAIRS;
         else this.game = Game.NONE;
      }
      if (!this.active() || screen.getMenu().slots.size() < SLOTS) return;
      if (this.game == Game.PAIRS) {
         this.tickPairs(screen);
         return;
      }
      if (opened && this.game == Game.CHRONO) {
         // updates that came with the menu, before its title was known
         for (int i = 0; i < SLOTS; i++) this.chronoSlot(i, screen.getMenu().getSlot(i).getItem());
      }
      ItemStack state = screen.getMenu().getSlot(STATE_SLOT).getItem();
      boolean show = state.isEmpty() ? this.showing : !isTimer(state);
      if (show && !this.showing) {
         this.roundDone();
         this.ultra.clear();
      }
      this.showing = show;
      if (this.game == Game.CHRONO) {
         this.chrono.turnStarted();
         this.turn = this.chrono.playerTurn();
      } else {
         if (show) this.readNumbers(screen);
         this.turn = !show;
      }
      this.recolor(screen);
   }

   /** Ultrasequencer: the numbers can arrive or vanish over several ticks, so keep the fullest board of this round. */
   private void readNumbers(AbstractContainerScreen<?> screen) {
      boolean changed = false;
      for (int i = BOARD; i < BOARD_END; i++) {
         ItemStack st = screen.getMenu().getSlot(i).getItem();
         if (this.prev[i] != st) changed = true;
         this.prev[i] = st;
      }
      if (!changed && !this.ultra.isEmpty()) return;
      List<int[]> named = new ArrayList<>(), dyes = new ArrayList<>();
      for (int i = BOARD; i < BOARD_END; i++) {
         ItemStack st = this.prev[i];
         if (st.isEmpty()) continue;
         String n = name(st);
         if (RX_NUMBER.matcher(n).matches()) named.add(new int[] {Integer.parseInt(n), i});
         else if (isDye(st)) dyes.add(new int[] {st.getCount(), i});
      }
      List<int[]> found = named.isEmpty() ? dyes : named;
      if (found.isEmpty() || found.size() < this.ultra.size()) return;
      found.sort((x, y) -> Integer.compare(x[0], y[0]));
      this.ultra.clear();
      this.ultra.addAll(found);
   }

   private void tickPairs(AbstractContainerScreen<?> screen) {
      boolean changed = false;
      for (int i = BOARD; i < BOARD_END; i++) {
         ItemStack st = screen.getMenu().getSlot(i).getItem();
         if (this.prev[i] == st) continue;
         this.prev[i] = st;
         changed = true;
         Card card = this.cards.get(i);
         if (hidden(st)) {
            if (card != null) card.up = false;
            continue;
         }
         if (card == null) this.cards.put(i, card = new Card());
         List<String> lore = ItemData.lore(st);
         card.item = st.copy();
         card.up = true;
         card.powerup = false;
         for (String l : lore) if (l.toLowerCase(java.util.Locale.ROOT).contains("powerup")) card.powerup = true;
         card.label = name(st);
         // all books have the same name, the enchantment is in the third line of the text
         if (card.label.equals("Enchanted Book")) {
            String enchant = lore.size() > 2 ? RX_FMT.matcher(lore.get(2)).replaceAll("").trim() : "";
            if (!enchant.isEmpty()) card.label = enchant;
         }
         card.key = id(st) + "|" + card.label + "|" + st.getCount();
      }
      if (changed) this.matchPairs();
      this.recolor(screen);
   }

   /** Two equal cards face up at the same time are a collected pair; they stay collected. */
   private void matchPairs() {
      Map<String, Card> open = new HashMap<>();
      for (Card k : this.cards.values()) {
         if (!k.up || k.collected || k.powerup) continue;
         Card other = open.remove(k.key);
         if (other == null) {
            open.put(k.key, k);
         } else {
            other.collected = true;
            k.collected = true;
         }
      }
      this.panel = null;
   }

   private void recolor(AbstractContainerScreen<?> screen) {
      java.util.Arrays.fill(this.colors, 0);
      Config c = c();
      switch (this.game) {
         case CHRONO -> {
            String first = this.chrono.next(0), second = c.chronoShowNext ? this.chrono.next(1) : null;
            if (first == null) return;
            for (int i = BOARD; i < BOARD_END; i++) {
               String col = colour(screen.getMenu().getSlot(i).getItem());
               this.colors[i] = col.equals(first) ? FIRST : col.equals(second) ? SECOND : 0;
            }
         }
         case ULTRA -> {
            if (!this.turn) return;
            if (this.ultra.size() > 1) this.colors[this.ultra.get(1)[1]] = SECOND;
            if (!this.ultra.isEmpty()) this.colors[this.ultra.get(0)[1]] = FIRST;
         }
         case PAIRS -> {
            Map<String, Integer> open = new HashMap<>();
            for (Card k : this.cards.values()) if (!k.collected) open.merge(k.key, 1, Integer::sum);
            this.cards.forEach((i, k) -> this.colors[i] = k.powerup ? c.pairsHighlightPowerups ? POWERUP : 0
               : !c.pairsHighlightMatches ? 0 : k.collected ? MATCHED : open.get(k.key) > 1 ? MATCH : 0);
         }
         default -> {
         }
      }
   }
}
