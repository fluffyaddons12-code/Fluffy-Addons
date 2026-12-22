package com.fluffyaddons.features.foraging;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Fusion Helper: keys for the Fusion Machine's buttons, and what you fused last beside its menu. */
public final class FusionHelper extends Feature {
   public static final FusionHelper INSTANCE = new FusionHelper();
   private static final String ID = "fusionhelper";
   private KeyMapping repeat;
   private KeyMapping confirm;
   private KeyMapping cancel;
   private long clickedAt;
   private String last;
   private int made;
   private int fusions;
   private int reptiles;

   private FusionHelper() {
      super(ID, "Fusion Helper", "Keys to repeat, confirm and cancel shard fusions, and your last fusion shown beside the menu", Category.FORAGING, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   static boolean isFusion(String title) {
      return title.endsWith("Fusion Box") || title.equals("Confirm Fusion") || title.equals("Shard Fusion");
   }

   private static KeyMapping key(String name) {
      return KeyMappingHelper.registerKeyMapping(
         new KeyMapping("key.fluffyaddons.fusion." + name, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
   }

   @Override
   public void init() {
      this.repeat = key("repeat");
      this.confirm = key("confirm");
      this.cancel = key("cancel");
      ContainerHooks.KEYS.add((s, e) -> this.pressed(s, e.key(), false));
      ContainerHooks.CLICKS.add((s, e) -> this.pressed(s, e.button(), true));
      Shards.listen(this::isEnabled, (name, amount, source) -> {
         if (source != Shards.Source.FUSION) return;
         if (!name.equals(this.last)) {
            this.last = name;
            this.made = 0;
            this.fusions = 0;
            this.reptiles = 0;
         }
         this.made += amount;
         this.fusions++;
      });
      ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && PlainText.of(message).startsWith("PURE REPTILE")) this.reptiles++;
      });
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (this.last == null || !this.isEnabled() || !Opts.b(ID, "display", true) || !isFusion(s.getTitle().getString())) return;
         List<String> l = new ArrayList<>();
         l.add("§d" + this.last);
         int owned = Shards.owned(this.last);
         if (owned >= 0) l.add("§7In your box: §f" + owned);
         l.add("§7Made: §a" + this.made + " §8(" + this.fusions + (this.fusions == 1 ? " fusion)" : " fusions)"));
         if (this.reptiles > 0) l.add("§bPure Reptile: §e" + this.reptiles);
         Forest.sidePanel(g, s, l);
      });
   }

   private boolean pressed(AbstractContainerScreen<?> s, int code, boolean mouse) {
      if (!this.isEnabled()) return false;
      boolean r = Keys.matches(this.repeat, code, mouse);
      boolean y = Keys.matches(this.confirm, code, mouse);
      boolean n = Keys.matches(this.cancel, code, mouse);
      if (!r && !y && !n) return false;
      String title = s.getTitle().getString();
      boolean ask = title.equals("Confirm Fusion");
      if (!ask && !title.endsWith("Fusion Box")) return false;
      Minecraft mc = Minecraft.getInstance();
      int top = s.getMenu().slots.size() - 36;
      for (int i = 0; i < top; i++) {
         ItemStack it = s.getMenu().slots.get(i).getItem();
         if (it.isEmpty()) continue;
         boolean hit = ask ? y && it.is(Items.DYED_TERRACOTTA.lime()) || n && it.is(Items.DYED_TERRACOTTA.red())
            : r && Skyblock.strip(it.getHoverName().getString()).equals("Repeat Previous Fusion");
         if (!hit) continue;
         // Holding the key sends repeats; one press is one click.
         long now = System.currentTimeMillis();
         if (mc.gameMode != null && mc.player != null && now - this.clickedAt > 150L) {
            this.clickedAt = now;
            mc.gameMode.handleContainerInput(s.getMenu().containerId, i, 2, ContainerInput.CLONE, mc.player);
         }
         return true;
      }
      return false;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.key("Repeat last fusion", this.repeat)
         .key("Confirm fusion", this.confirm)
         .key("Cancel fusion", this.cancel)
         .toggle("display", "Show your last fusion", true));
   }
}
