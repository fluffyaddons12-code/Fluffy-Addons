package com.fluffyaddons.features.itemfinder;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.render.WorldBoxes;
import com.fluffyaddons.core.ui.HudMessage;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.ChatBus;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.PlainText;
import com.fluffyaddons.core.util.Skyblock;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;

/**
 * Item Finder: one search over everything you own. Remembers what was in each storage menu and island chest when you
 * closed it ({@link ItemMemory}), and shows where the item is. Nothing runs per tick or per frame while it isn't used.
 */
public final class ItemFinder extends Feature {
   static final String ID = "itemfinder";
   public static final ItemFinder INSTANCE = new ItemFinder();
   private static final Pattern PROFILE = Pattern.compile("(?:Profile: |playing on profile: |profile was changed to: )([A-Za-z]+)");
   private static final long MARK_MS = 30_000L;
   private static final long CHEST_MS = 180_000L;
   private static final int GOLD = 0xFFFFD040;

   private KeyMapping key;
   /** Text to open the finder with on the next tick, or null. Commands run while the chat is still open. */
   private String opening;
   /** The chest right-clicked last, until its menu opens. */
   private BlockPos clicked;
   private long clickedAt;
   /** The storage menu that is open. A window resize sets the same screen up again. */
   private AbstractContainerScreen<?> watched;
   private Runnable onClose;

   /** Item outlined in menus, as {@link ItemMemory#key}. */
   private String mark;
   private long markUntil;
   /** Chest shown in the world. */
   private BlockPos chest;
   private long chestUntil;
   private String chestLabel = "";

   private ItemFinder() {
      super(ID, "Item Finder", "One search for your ender chest, backpacks, sacks, wardrobe, accessory bag and island chests, and shows where the item is (/finditem)", Category.INVENTORY, false);
   }

   @Override
   public String icon() {
      return "⌕";
   }

   @Override
   public int iconColor() {
      return GOLD;
   }

   @Override
   public void init() {
      this.key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.fluffyaddons.itemfinder", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), FluffyAddons.KEY_CATEGORY));
      Guard.endTick(mc -> {
         while (this.key.consumeClick()) {
            if (this.isEnabled() && mc.gui.screen() == null) this.opening = "";
         }
         if (this.opening != null && mc.player != null) {
            String text = this.opening;
            this.opening = null;
            if (mc.gui.screen() instanceof AbstractContainerScreen<?>) mc.player.closeContainer(); // tells the server too
            mc.gui.setScreen(new FinderScreen(text));
         }
      });
      ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         String s = PlainText.of(message);
         if (!s.contains("profile")) return;
         Matcher m = PROFILE.matcher(s);
         if (m.find()) ItemMemory.profile(m.group(1));
      });
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         if (world.isClientSide() && this.isEnabled() && Opts.b(ID, "chests", true)) {
            BlockPos pos = hit.getBlockPos();
            if (isChest(world.getBlockState(pos))) {
               this.clicked = pos.immutable();
               this.clickedAt = System.currentTimeMillis();
            }
         }
         return InteractionResult.PASS;
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> s && this.isEnabled()) this.watch(s);
      });
      ContainerHooks.KEYS.add((s, e) -> {
         if (!this.isEnabled() || this.key.isUnbound() || !this.key.matches(e)) return false;
         if (s.getFocused() instanceof net.minecraft.client.gui.components.EditBox || com.fluffyaddons.features.storageoverlay.StorageOverlay.INSTANCE.renaming()) return false; // typing
         this.opening = "";
         return true;
      });
      ContainerHooks.SLOT_POST.add(this::outline);
      Guard.collectSubmits(this::drawChest);
      ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> ItemMemory.finish());
   }

   /** Opens the search, from a command or a key. */
   public static void request(String text) {
      if (!INSTANCE.isEnabled()) {
         Chat.mod("§7Turn on §fItem Finder §7in the Misc category first.");
         return;
      }
      INSTANCE.opening = text;
   }

   // ----- remembering -----

   private static boolean isChest(BlockState st) {
      return st.getBlock() instanceof ChestBlock || st.getBlock() instanceof BarrelBlock;
   }

   /** Your own private island (a visitor's sidebar says SKYBLOCK GUEST). */
   static boolean onIsland() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || !Skyblock.inSkyblock() || !Skyblock.island().equals("Private Island")) return false;
      var side = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
      return side == null || !PlainText.of(side.getDisplayName()).toUpperCase(java.util.Locale.ROOT).contains("GUEST");
   }

   /** Both halves of a double chest are kept under the lower of the two positions. */
   private static BlockPos[] halves(BlockPos pos) {
      BlockState st = Minecraft.getInstance().level.getBlockState(pos);
      if (!(st.getBlock() instanceof ChestBlock) || st.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return new BlockPos[]{pos};
      BlockPos other = pos.relative(ChestBlock.getConnectedDirection(st));
      return pos.compareTo(other) <= 0 ? new BlockPos[]{pos, other} : new BlockPos[]{other, pos};
   }

   /** Reads the menu once, when it closes, so having it open costs nothing. */
   private void watch(AbstractContainerScreen<?> s) {
      if (s == this.watched) {
         ScreenEvents.remove(s).register(x -> this.closed());
         return;
      }
      if (!Skyblock.inSkyblock()) return;
      String title = PlainText.trimmed(s.getTitle());
      String place = ItemMemory.menuPlace(title);
      BlockPos[] at = null;
      if (place == null && this.clicked != null && System.currentTimeMillis() - this.clickedAt < 3000L && onIsland()) {
         at = halves(this.clicked);
         place = ItemMemory.chestPlace(at[0]);
      }
      this.clicked = null;
      if (place == null) return;
      String key = place;
      BlockPos[] chest = at;
      if (chest != null && this.chest != null && chest[0].equals(this.chest)) this.chest = null;
      long opened = System.currentTimeMillis();
      ItemMemory.load();
      this.watched = s;
      this.onClose = () -> {
         ItemMemory.capture(key, s.getMenu(), System.currentTimeMillis() - opened);
         if (chest != null && chest.length > 1) ItemMemory.forget(ItemMemory.chestPlace(chest[1]));
      };
      ScreenEvents.remove(s).register(x -> this.closed());
   }

   private void closed() {
      Runnable r = this.onClose;
      this.watched = null;
      this.onClose = null;
      if (r != null) r.run();
   }

   /** Drops remembered chests whose block is gone, where the world around them is loaded. */
   static void dropBrokenChests() {
      Minecraft mc = Minecraft.getInstance();
      if (!onIsland()) return;
      for (String place : ItemMemory.chests()) {
         BlockPos pos = ItemMemory.chestPos(place);
         if (mc.level.hasChunkAt(pos) && mc.player.blockPosition().closerThan(pos, 64) && !isChest(mc.level.getBlockState(pos))) ItemMemory.forget(place);
      }
   }

   // ----- showing where it is -----

   /** Goes to the place: opens its menu, or points at the chest. */
   void show(String place, String item) {
      this.mark = item;
      this.markUntil = System.currentTimeMillis() + MARK_MS;
      Minecraft mc = Minecraft.getInstance();
      BlockPos pos = ItemMemory.chestPos(place);
      if (pos != null) {
         this.chest = pos;
         this.chestUntil = System.currentTimeMillis() + CHEST_MS;
         this.markUntil = this.chestUntil;
         this.chestLabel = "Your item is here";
         mc.gui.setScreen(null);
         if (!onIsland()) Chat.command("is");
         return;
      }
      String command = ItemMemory.command(place);
      if (command != null) {
         mc.gui.setScreen(null);
         Chat.command(command);
      } else if (place.equals(ItemMemory.INVENTORY)) {
         mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
      } else {
         HudMessage.show("§f" + ItemMemory.label(place) + " §7can't be opened with a command", 4000L);
      }
   }

   /** Is this the item that was just looked up? Also asked by Storage Overlay, which draws its own slots. */
   public static boolean marked(ItemStack st) {
      ItemFinder f = INSTANCE;
      if (f.mark == null || st.isEmpty()) return false;
      if (System.currentTimeMillis() > f.markUntil || !f.isEnabled()) {
         f.mark = null;
         return false;
      }
      return f.mark.equals(ItemMemory.key(st));
   }

   private void outline(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      if (this.mark != null && marked(slot.getItem())) box(g, slot.x, slot.y);
   }

   /** The gold frame around a 16x16 item. */
   public static void box(GuiGraphicsExtractor g, int x, int y) {
      g.fill(x, y, x + 16, y + 16, 0x50FFD040);
      com.fluffyaddons.core.ui.Draw.roundOutline(g, x - 1, y - 1, 18, 18, 3, GOLD);
   }

   private void drawChest(LevelRenderContext ctx) {
      BlockPos p = this.chest;
      if (p == null) return;
      if (System.currentTimeMillis() > this.chestUntil || !this.isEnabled()) {
         this.chest = null;
         return;
      }
      if (!onIsland()) return;
      AABB box = new AABB(p);
      BlockPos[] both = halves(p);
      if (both.length > 1) box = box.minmax(new AABB(both[0])).minmax(new AABB(both[1]));
      WorldBoxes.filled(ctx, box, 0x55FFD040, true);
      WorldBoxes.outline(ctx, box, GOLD, 3.0F, true);
      Vec3 mid = box.getCenter();
      Minecraft mc = Minecraft.getInstance();
      double far = mc.player.getEyePosition().distanceTo(mid);
      Vec3 cam = ctx.levelState().cameraRenderState.pos;
      WorldBoxes.line(ctx, cam.add(mc.player.getViewVector(1.0F)), mid, GOLD, 2.0F, true);
      WorldBoxes.text(ctx, mid.add(0, 1.0, 0), this.chestLabel + " §7(" + Math.round(far) + "m)", 0xFFD040, (float)Math.max(1.0, far / 10.0), true);
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) {
         this.mark = null;
         this.chest = null;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.key("Open the search", this.key)
         .toggle("api", "Fill in from your profile", true)
         .toggle("chests", "Remember island chests", true)
         .toggle("worn", "Include your inventory", true)
         .button("Search now", "Open", () -> this.opening = "")
         .button("Forget remembered items", "Clear", ItemMemory::clear));
   }
}
