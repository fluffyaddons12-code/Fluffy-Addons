package com.fluffyaddons.features.fishing;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.diana.DianaSounds;
import com.fluffyaddons.features.diana.PanelHud;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Bait Counter: the bait you have left, and alerts when it changes, runs out, or your sacks stop giving bait. */
public final class FishingBait extends Feature {
   public static final FishingBait INSTANCE = new FishingBait();
   private static final String ID = "fishingbait";
   /** The bait shows on the last hotbar slot while you hold a rod. */
   private static final int SLOT = 8;
   private static final Set<String> NOT_CRAFTED = Set.of("Treasure Bait", "Golden Bait", "Glowy Chum Bait", "Wooden Bait");
   /** One bait used: its item id. Read by the profit tracker. */
   static final List<Consumer<String>> USED = new ArrayList<>();

   private static String name = "";
   private static String shown = "";
   private static int left = -1;
   private static final Map<String, Long> TOLD = new HashMap<>();
   private boolean sackOff;
   private boolean sackTold;
   private ItemStack sackRead;

   private FishingBait() {
      super(ID, "Bait Counter", "Shows how much bait you have left, and warns you when the bait changes, runs low, or Use Baits From Sacks is off", Category.FISHING, false);
   }

   @Override
   public String icon() {
      return "🪱";
   }

   private static boolean b(String key) {
      return Opts.b(ID, key, true);
   }

   @Override
   public void init() {
      Fishing.use(this, false);
      Fishing.SECONDS.add(() -> {
         if (this.isEnabled() || FishingProfit.INSTANCE.isEnabled()) this.read(Minecraft.getInstance());
         if (this.isEnabled() && this.sackOff && !this.sackTold && Fishing.submerged() && b("sacks")) {
            this.sackTold = true;
            Fishing.alert(ID, "§cBait from sacks is off", "§7/baitsack");
            Chat.mod(button("§eUse Baits From Sacks is off. ", "§b[Open Bait Sack]", "baitsack"));
         }
      });
      Fishing.WORLD_CHANGES.add(() -> {
         name = "";
         left = -1;
         TOLD.clear();
         this.sackTold = false;
      });
      Fishing.CHAT.add(s -> {
         if (s.equals("Use Baits From Sacks are now disabled!")) this.sackOff = true;
         else if (s.equals("Use Baits From Sacks are now enabled!")) this.sackOff = this.sackTold = false;
      });
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> this.readSack(screen, slot));
      PanelHud.register(this, "Bait Counter", ID, 4, 84, 0xFF7FD4FF, () -> Fishing.fished(300), preview -> {
         if (preview) return new PanelHud.Panel("Bait").row("Whale Bait", "1,204");
         PanelHud.Panel p = new PanelHud.Panel("Bait");
         return left < 0 ? p.note("None", 0xFFFF7B7B) : p.row(name, Fishing.num(left), null, left <= threshold() ? 0xFFFF7B7B : PanelHud.VALUE);
      });
   }

   private static int threshold() {
      return Opts.i(ID, "low", 16);
   }

   /** The switch in the Bait Sack menu says whether it is on. */
   private void readSack(AbstractContainerScreen<?> screen, Slot slot) {
      if (slot.index != 61 || !this.isEnabled() || !screen.getTitle().getString().equals("Bait Sack")) return;
      ItemStack s = slot.getItem();
      if (s == this.sackRead) return;
      this.sackRead = s;
      if (!s.getHoverName().getString().equals("Use Baits From Sacks")) return;
      boolean on = false;
      for (String l : ItemData.lore(s)) on |= Skyblock.strip(l).contains("Click to disable!");
      this.sackOff = !on;
   }

   private void read(Minecraft mc) {
      ItemStack s = mc.player.getInventory().getItem(SLOT);
      if (s.isEmpty()) return;
      String n = Skyblock.strip(s.getHoverName().getString()).trim();
      if (!n.contains("Bait") && !n.contains("Obfuscated")) return;
      int have = -1;
      for (String l : ItemData.lore(s)) {
         String t = Skyblock.strip(l);
         int at = t.indexOf("Bait Remaining:");
         if (at < 0) continue;
         try {
            have = Integer.parseInt(t.substring(at + 15).trim().replace(",", ""));
         } catch (NumberFormatException ignored) {
         }
      }
      if (have <= 0) return;
      boolean same = n.equals(name);
      // A bait that wasn't used comes back as +1 a moment later.
      if (same && have == left + 1) return;
      if (same && have > left + 1) TOLD.remove(n);
      if (same && have == left - 1 && !(mc.gui.screen() instanceof AbstractContainerScreen<?> c && c.getTitle().getString().contains("Fishing Bag"))) {
         String id = itemId(n);
         for (Consumer<String> l : USED) l.accept(id);
      }
      String old = name;
      String oldShown = shown;
      name = n;
      shown = ItemData.formatted(s.getHoverName()).trim();
      left = have;
      if (!this.isEnabled()) return;
      if (!old.isEmpty() && !same && b("changed") && first(old.compareTo(n) < 0 ? old + "|" + n : n + "|" + old, 60_000L)) {
         Fishing.alert(ID, "§eBait changed", oldShown + " §7to " + shown);
      }
      if (have <= threshold() && b("running") && first(n, 120_000L)) {
         Fishing.alert(ID, "§cBait runs out", shown + " §c" + have);
         MutableComponent c = Component.literal("§eOnly " + have + " " + shown + " §eleft. ");
         if (!n.contains("Obfuscated")) {
            if (!NOT_CRAFTED.contains(n)) c.append(button("", "§b[Supercraft] ", "recipe " + n));
            c.append(button("", "§6[Buy on Bazaar]", "bz " + n));
         }
         Chat.mod(c);
      }
   }

   private static boolean first(String key, long wait) {
      long now = Fishing.now();
      Long at = TOLD.get(key);
      if (at != null && now - at < wait) return false;
      TOLD.put(key, now);
      return true;
   }

   private static MutableComponent button(String before, String label, String command) {
      return Component.literal(before).append(Component.literal(label).withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/" + command))
         .withHoverEvent(new HoverEvent.ShowText(Component.literal("§7/" + command)))));
   }

   /** "Whale Bait" to WHALE_BAIT; three baits kept the id of their old name. */
   static String itemId(String n) {
      return switch (n) {
         case "Basic Bait" -> "MINNOW_BAIT";
         case "Epic Bait" -> "DARK_BAIT";
         case "Legendary Bait" -> "LIGHT_BAIT";
         default -> n.replace("Obfuscated-", "OBFUSCATED_FISH_").trim().replace(' ', '_').toUpperCase(Locale.ROOT);
      };
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> {
         PanelHud.options(s, ID, 0xFF7FD4FF);
         s.header("Alerts")
            .toggle("changed", "When the bait changes", true)
            .toggle("running", "When bait runs out", true)
            .slider("low", "Runs out below", 4, 128, 4, 16, v -> String.valueOf(Math.round(v)))
            .toggle("sacks", "When Use Baits From Sacks is off", true);
         DianaSounds.options(s, ID, "sound", "Sound", DianaSounds.PLING, 1.0);
      });
   }
}
