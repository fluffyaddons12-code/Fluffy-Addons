package com.fluffyaddons.features.corpseesp;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.core.util.Skyblock;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.LoggerFactory;

/**
 * Corpse ESP: Glacite Mineshaft corpses glow through walls in their type's colour, with a name and distance label.
 * Corpses are found by the helmet they wear.
 */
public final class CorpseEsp extends Feature {
   public static final CorpseEsp INSTANCE = new CorpseEsp();

   private record Type(String name, Function<CorpseEspConfig, CorpseEspConfig.Kind> kind) {
   }

   private static final Map<String, Type> CORPSES = Map.of(
      "LAPIS_ARMOR_HELMET", new Type("Lapis", c -> c.lapis),
      "MINERAL_HELMET", new Type("Tungsten", c -> c.tungsten),
      "ARMOR_OF_YOG_HELMET", new Type("Umber", c -> c.umber),
      "VANGUARD_HELMET", new Type("Vanguard", c -> c.vanguard)
   );

   private final Map<Entity, Type> found = new WeakHashMap<>();
   private int tick;
   private boolean broken;
   /** True while the game draws a corpse's name tag, so its background can be made solid. */
   public static volatile boolean drawingCorpseLabel;

   private CorpseEsp() {
      super("corpseesp", "Corpse ESP", "Highlights Glacite Mineshaft corpses through walls with their type and distance", Category.MINING, true);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CorpseEspScreen(parent);
   }

   private static CorpseEspConfig c() {
      return CorpseEspConfig.get();
   }

   public static boolean isCorpse(Entity e) {
      try {
         return INSTANCE.isEnabled() && INSTANCE.found.containsKey(e);
      } catch (Throwable t) {
         return false;
      }
   }

   /** RGB glow colour for a corpse, or -1. */
   public static int glowColor(Entity e) {
      try {
         if (!INSTANCE.isEnabled()) {
            return -1;
         }
         Type t = INSTANCE.found.get(e);
         return t == null ? -1 : com.fluffyaddons.core.ui.Palette.rgb(t.kind().apply(c()).color);
      } catch (Throwable t) {
         return -1;
      }
   }

   public static boolean isCorpseLabel(Component label) {
      try {
         if (label == null || INSTANCE.found.isEmpty() || !INSTANCE.isEnabled() || !c().solidLabelBackground) {
            return false;
         }
         String s = com.fluffyaddons.core.util.PlainText.of(label);
         for (Type t : CORPSES.values()) {
            if (s.startsWith(t.name()) && (s.length() == t.name().length() || s.startsWith(" [", t.name().length()))) {
               return true;
            }
         }
         return false;
      } catch (Throwable t) {
         return false;
      }
   }

   @Override
   public void init() {
      CorpseEspConfig.get();
      Guard.endTick(this::onTick);
   }

   private void onTick(Minecraft mc) {
      if (mc.level == null || mc.player == null) {
         this.found.clear();
         return;
      }
      if (!this.isEnabled()) {
         this.clearAll();
         return;
      }
      if (this.broken || ++this.tick % 4 != 0) {
         return;
      }
      CorpseEspConfig c = c();
      if (!Skyblock.inMining() || c.onlyInMineshafts && !Skyblock.area().contains("Mineshaft")) {
         this.clearAll();
         return;
      }
      try {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || e instanceof Player) {
               continue;
            }
            Type t = corpseType(living);
            if (t == null) {
               continue;
            }
            CorpseEspConfig.Kind kind = t.kind().apply(c);
            if (!kind.show) {
               if (this.found.remove(e) != null) {
                  reset(e);
               }
               continue;
            }
            if (!this.found.containsKey(e)) {
               e.setGlowingTag(true);
            }
            this.found.put(e, t);
            if (c.showLabel) {
               net.minecraft.network.chat.MutableComponent label = Component.literal(t.name())
                  .withStyle(st -> st.withColor(com.fluffyaddons.core.ui.Palette.rgb(kind.color)).withBold(true));
               if (c.showDistance) {
                  // Beside the name, not under it, so it doesn't take the name's bold and colour.
                  label = Component.empty().append(label).append(Component.literal(" §b[" + Math.round(mc.player.position().distanceTo(e.position())) + "m]"));
               }
               e.setCustomName(label);
               e.setCustomNameVisible(true);
            } else {
               e.setCustomNameVisible(false);
               e.setCustomName(null);
            }
         }
      } catch (Throwable t) {
         this.broken = true;
         LoggerFactory.getLogger("fluffyaddons").error("Corpse ESP disabled after error", t);
      }
   }

   private static Type corpseType(LivingEntity e) {
      ItemStack head = e.getItemBySlot(EquipmentSlot.HEAD);
      if (head == null || head.isEmpty()) {
         return null;
      }
      CustomData data = head.get(DataComponents.CUSTOM_DATA);
      // Read-only lookup: no need to copy the tag.
      return data == null ? null : CORPSES.get(data.tag.getStringOr("id", ""));
   }

   private static void reset(Entity e) {
      e.setGlowingTag(false);
      e.setCustomNameVisible(false);
      e.setCustomName(null);
   }

   private void clearAll() {
      try {
         for (Entity e : this.found.keySet()) {
            reset(e);
         }
      } catch (Throwable ignored) {
      }
      this.found.clear();
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) {
         this.clearAll();
      }
   }
}
