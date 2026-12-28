package com.fluffyaddons.features.galaxyhand;

import com.fluffyaddons.core.ui.Palette;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public final class GalaxySettings {
   public static final String[] STYLE_NAMES = new String[]{
      "Nebula",
      "Deep Space",
      "Aurora",
      "Inferno",
      "Ocean",
      "Void",
      "Sakura",
      "Rainbow",
      "Midnight",
      "Sunset",
      "Emerald",
      "Royal Gold",
      "Blood Moon",
      "Cotton Candy",
      "Toxic",
      "Frost",
      "Lavender Dusk",
      "Ruby",
      "Tangerine",
      "Sunflower",
      "Mint",
      "Lagoon",
      "Sapphire",
      "Amethyst",
      "Hot Pink",
      "Peach",
      "Synthwave",
      "Copper",
      "Monochrome",
      "Supernova"
   };
   /** Order is shared with the shader and with other players: only add at the end. */
   public static final String[] DESIGN_NAMES = new String[]{
      "Galaxy", "Lava", "Water", "Lightning", "Aurora", "Fire", "Holographic", "Matrix", "Crystal",
      "Smoke", "Black Hole", "Neon Waves"
   };
   /** Three settings of each design's own, 0..2 with 1 = normal. The order is shared with the shader. */
   public static final String[][] OPTIONS = {
      {"Cloud glow", "Dark dust", "Star size"},
      {"Crack width", "Plate size", "Embers"},
      {"Light net", "Light beams", "Bubbles"},
      {"Bolts", "Bolt width", "Flashes"},
      {"Curtain height", "Curtain waves", "Stars"},
      {"Flame height", "Flame width", "Sparks"},
      {"Rainbow", "Triangle size", "Shine"},
      {"Trail length", "Symbol size", "Back layer"},
      {"Edges", "Crystal size", "Sparkle"},
      {"Thickness", "Swirl", "Highlights"},
      {"Hole size", "Ring brightness", "Stars"},
      {"Line width", "Line count", "Line glow"}
   };
   public static final String[] VAPOR_DIRECTIONS = new String[]{
      "North", "North-East", "East", "South-East", "South", "South-West", "West", "North-West", "Random"
   };
   public static final String[] STAR_DRIFT = new String[]{
      "North", "North-East", "East", "South-East", "South", "South-West", "West", "North-West", "Random", "Still"
   };
   public static final String[] BACKGROUND_MODES = new String[]{"Follow look", "Still"};
   public int style = 1;
   /** The plain line around the shape. */
   public boolean outline = true;
   /** Thickness of that line, 1..6. */
   public float outlineWidth = 2.0F;
   public float starDensity = 0.1F;
   public int vaporDirection = 2;
   public int backgroundMode = 0;
   public int starDrift = 8;
   public boolean twinkle = true;
   public float twinkleBrightness = 0.6F;
   public List<String> whitelist = new ArrayList<>();
   public List<String> whitelistNames = new ArrayList<>();
   public float brightness = 1.0F;
   public float vaporSpeed = 1.0F;
   public float vaporOpacity = 0.35F;
   public float galaxyOpacity = 1.0F;
   /** Galaxy on your whole character (seen in F5), not just the hand. */
   public boolean wholeBody = false;
   public boolean bodyOutline = true;
   /** Brightness of the thin outline (1 = normal). */
   public float outlineBrightness = 1.0F;
   /** The light around the shape; unset in old files, where the outline switch covered both. */
   public Boolean glowOn;
   /** Brightness of that light, 0..3. */
   public float glow = 1.0F;
   /** How far that light reaches (1 = normal). */
   public float glowSize = 1.0F;
   /** How strongly it reacts to swings, movement and item switches (0 = not at all). */
   public float reaction = 1.0F;
   /** The light around the hand flickers softly and throws sparks. */
   public boolean sparks = true;
   /** Shooting stars, sparkling stars, gas filaments and dust lanes. */
   public boolean effects = true;
   /** Which pattern is drawn, see {@link #DESIGN_NAMES}. */
   public int design = 0;
   /** Per design: its {@link #OPTIONS}. */
   public float[][] options = new float[0][];
   /** Held items have a look of their own, {@link #items}; otherwise they look like the hand. */
   public boolean ownItems = false;
   public GalaxySettings items;
   /** How big the design is drawn (1 = original); smaller fits more of it on the hand. */
   public float patternSize = 1.0F;
   /** Use the three colours below instead of the {@link #style} theme. Stored as Palette values. */
   public boolean customColors = false;
   public int color1 = Palette.custom(0x24095C);
   public int color2 = Palette.custom(0x0B7A99);
   public int color3 = Palette.custom(0xFF5CD6);
   /** Draw other Fluffy-Addons users' galaxy. */
   public boolean showOthers = true;
   /** Let the whole-body galaxy cover capes too. */
   public boolean galaxyCape = false;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static GalaxySettings instance;

   public static GalaxySettings get() {
      if (instance == null) {
         instance = load();
      }

      return instance;
   }

   private static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("fluffyaddons").resolve("galaxyhand.json");
   }

   /** Settings file of the standalone Galaxy Hand mod, imported on first launch. */
   private static Path legacyFile() {
      return FabricLoader.getInstance().getConfigDir().resolve("galaxyhand.json");
   }

   private static GalaxySettings load() {
      try {
         Path f = Files.exists(file()) ? file() : legacyFile();
         if (Files.exists(f)) {
            GalaxySettings s = GSON.fromJson(Files.readString(f), GalaxySettings.class);
            if (s != null) {
               s.clamp();
               return s;
            }
         }
      } catch (Exception var2) {
      }

      return fresh();
   }

   /** The settings everything starts with. */
   public static GalaxySettings fresh() {
      GalaxySettings s = new GalaxySettings();
      s.clamp();
      return s;
   }

   public void save() {
      this.clamp();

      try {
         Files.createDirectories(file().getParent());
         Files.writeString(file(), GSON.toJson(this));
      } catch (Exception var2) {
      }
   }

   /** The look of held items. */
   public GalaxySettings forItems() {
      return this.ownItems && this.items != null ? this.items : this;
   }

   /** Brightness of the light around the shape, 0 when it is off. */
   public float light() {
      return this.glowOn == null || this.glowOn ? this.glow : 0;
   }

   public float[] option() {
      return this.options[this.design];
   }

   /** The current design's own settings in 24 bits; 127 = normal. */
   public int packedOptions() {
      return packed(this.option());
   }

   static int packed(float[] o) {
      return Math.round(o[0] * 127) << 16 | Math.round(o[1] * 127) << 8 | Math.round(o[2] * 127);
   }

   public void copyFrom(GalaxySettings o) {
      this.style = o.style;
      this.outline = o.outline;
      this.outlineWidth = o.outlineWidth;
      this.glowOn = o.glowOn;
      this.options = java.util.Arrays.stream(o.options).map(float[]::clone).toArray(float[][]::new);
      this.starDensity = o.starDensity;
      this.vaporDirection = o.vaporDirection;
      this.backgroundMode = o.backgroundMode;
      this.twinkle = o.twinkle;
      this.starDrift = o.starDrift;
      this.twinkleBrightness = o.twinkleBrightness;
      this.brightness = o.brightness;
      this.vaporSpeed = o.vaporSpeed;
      this.vaporOpacity = o.vaporOpacity;
      this.galaxyOpacity = o.galaxyOpacity;
      this.wholeBody = o.wholeBody;
      this.bodyOutline = o.bodyOutline;
      this.outlineBrightness = o.outlineBrightness;
      this.glow = o.glow;
      this.glowSize = o.glowSize;
      this.reaction = o.reaction;
      this.sparks = o.sparks;
      this.effects = o.effects;
      this.design = o.design;
      this.patternSize = o.patternSize;
      this.customColors = o.customColors;
      this.color1 = o.color1;
      this.color2 = o.color2;
      this.color3 = o.color3;
      this.showOthers = o.showOthers;
      this.galaxyCape = o.galaxyCape;
   }

   public void clamp() {
      if (this.glowOn == null) {
         this.glowOn = this.outline;
      }
      this.outlineWidth = Math.max(1.0F, Math.min(6.0F, this.outlineWidth));
      float[][] all = new float[DESIGN_NAMES.length][];
      for (int d = 0; d < all.length; d++) {
         float[] had = this.options != null && d < this.options.length ? this.options[d] : null;
         all[d] = new float[]{1, 1, 1};
         for (int i = 0; had != null && i < Math.min(3, had.length); i++) {
            all[d][i] = Math.max(0.0F, Math.min(2.0F, had[i]));
         }
      }
      this.options = all;
      if (this.items != null) {
         this.items.items = null;
         this.items.clamp();
      }
      this.style = Math.floorMod(this.style, STYLE_NAMES.length);
      this.design = Math.floorMod(this.design, DESIGN_NAMES.length);
      this.patternSize = Math.max(0.1F, Math.min(4.0F, this.patternSize));
      this.brightness = Math.max(0.2F, Math.min(3.0F, this.brightness));
      this.vaporSpeed = Math.max(0.0F, Math.min(3.0F, this.vaporSpeed));
      this.vaporOpacity = Math.max(0.0F, Math.min(1.0F, this.vaporOpacity));
      this.galaxyOpacity = Math.max(0.0F, Math.min(1.0F, this.galaxyOpacity));
      this.outlineBrightness = Math.max(0.0F, Math.min(2.0F, this.outlineBrightness));
      this.glow = Math.max(0.0F, Math.min(3.0F, this.glow));
      this.glowSize = Math.max(0.3F, Math.min(2.0F, this.glowSize));
      this.reaction = Math.max(0.0F, Math.min(2.0F, this.reaction));
      this.starDensity = Math.max(0.0F, Math.min(0.5F, this.starDensity));
      this.vaporDirection = Math.floorMod(this.vaporDirection, VAPOR_DIRECTIONS.length);
      this.backgroundMode = Math.floorMod(this.backgroundMode, BACKGROUND_MODES.length);
      this.twinkleBrightness = Math.max(0.0F, Math.min(1.0F, this.twinkleBrightness));
      this.starDrift = Math.floorMod(this.starDrift, STAR_DRIFT.length);
      if (this.whitelist == null) {
         this.whitelist = new ArrayList<>();
      }

      if (this.whitelistNames == null) {
         this.whitelistNames = new ArrayList<>();
      }

      while (this.whitelistNames.size() < this.whitelist.size()) {
         this.whitelistNames.add(this.whitelist.get(this.whitelistNames.size()));
      }

      while (this.whitelistNames.size() > this.whitelist.size()) {
         this.whitelistNames.remove(this.whitelistNames.size() - 1);
      }
   }
}
