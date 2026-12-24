package com.fluffyaddons.features.connected;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.LoggerFactory;

/**
 * Finds the frame of each block texture by comparing its outer lines with its middle, and adds four more pictures of it to
 * the block atlas: no frame, only top and bottom, only the sides, only the corners. Works on whatever pack is loaded.
 */
public final class JoinedSprites implements SpriteSource {
   /** The pictures of a texture. FULL is the texture itself, the others are made here. */
   static final int FULL = 0, NONE = 1, ROWS = 2, COLUMNS = 3, CORNERS = 4;

   private static final int MIN_SIZE = 8, MAX_SIZE = 128;
   /** Blocks known to have a frame: any side that stands out counts. Other blocks need a clear frame on all four sides. */
   private static final Pattern FRAMED = Pattern.compile("(.*_)?glass|bookshelf|(cut_)?(red_)?sandstone|polished_(andesite|diorite|granite|deepslate|"
      + "blackstone|tuff|cinnabar|sulfur)|(iron|gold|diamond|lapis|redstone|netherite)_block|copper_block|(exposed|weathered|oxidized)_copper|"
      + "quartz_block_(side|top|bottom)|smooth_stone(_slab_side)?");
   /** Blocks with a picture in the middle, or whose edge is part of the drawing, and things that aren't whole blocks. */
   private static final Pattern NEVER = Pattern.compile(".*(chiseled|glazed|table|lodestone|lamp|reinforced|structure|jigsaw|command|spawner|vault|bulb|"
      + "prismarine|note_block|emerald_block|_ore|log|stem|wood|door|shulker|destroy|froglight|anvil|hopper|composter|cauldron|furnace|smoker|piston|"
      + "observer|dispenser|dropper|crafter|beacon|barrel|jukebox|loom|stonecutter|anchor|hive|bee_|cactus|cake|chorus|sniffer|sensor|shrieker|"
      + "heart|ghast|portal|frame|pitcher|dripleaf|dripstone|spike|campfire|lectern|bed_|pumpkin|melon|jack_o|tnt|test_block|sapling|crop|debug|"
      + "grate|scaffolding|honey|slime|conduit|egg|coral|rail|potted|_stage|pane_top|farmland|path|lightning|candle|lantern|dried|hay_|basalt).*");

   /** The textures of the last load that have joined pictures. */
   private static volatile Set<Identifier> made = Set.of();

   static boolean has(Identifier texture) {
      return made.contains(texture);
   }

   static Identifier id(Identifier texture, int picture) {
      return Identifier.fromNamespaceAndPath("fluffyaddons", "joined/" + texture.getNamespace() + "/" + texture.getPath() + "/" + picture);
   }

   @Override
   public MapCodec<? extends SpriteSource> codec() {
      throw new UnsupportedOperationException();
   }

   @Override
   public void run(ResourceManager manager, Output out) {
      int want = ConnectedTextures.wanted();
      Set<Identifier> found = new HashSet<>();
      if (want != ConnectedTextures.OFF) {
         manager.listResources("textures/block", p -> p.getPath().endsWith(".png")).forEach((file, resource) -> {
            String path = file.getPath().substring("textures/".length(), file.getPath().length() - ".png".length());
            String name = path.substring(path.lastIndexOf('/') + 1);
            boolean glass = name.endsWith("glass");
            if (want == ConnectedTextures.GLASS && !glass) return;
            boolean framed = FRAMED.matcher(name).matches();
            if (!framed && NEVER.matcher(name).matches()) return;
            Identifier texture = Identifier.fromNamespaceAndPath(file.getNamespace(), path);
            try {
               if (add(texture, name, framed, resource, out)) found.add(texture);
            } catch (Exception e) {
               LoggerFactory.getLogger("fluffyaddons").warn("Connected Textures: skipped {}", texture, e);
            }
         });
      }
      made = found;
      ConnectedTextures.loaded = want;
   }

   private static boolean add(Identifier texture, String name, boolean framed, Resource resource, Output out) throws Exception {
      if (resource.metadata().getSection(AnimationMetadataSection.TYPE).isPresent()) return false;
      int n;
      int[] px;
      try (InputStream in = resource.open(); NativeImage image = NativeImage.read(in)) {
         n = image.getWidth();
         if (image.getHeight() != n || n < MIN_SIZE || n > MAX_SIZE) return false;
         px = image.getPixels();
      }
      int[] frame = frame(px, n, name, framed);
      if (frame == null) return false;
      Optional<TextureMetadataSection> meta = resource.metadata().getSection(TextureMetadataSection.TYPE);
      for (int k = NONE; k <= CORNERS; k++) {
         int picture = k;
         Identifier id = id(texture, k);
         out.add(id, loader -> {
            int[] made = paint(px, n, frame, picture);
            NativeImage image = new NativeImage(n, n, false);
            for (int i = 0; i < made.length; i++) image.setPixel(i % n, i / n, made[i]);
            return new SpriteContents(id, new FrameSize(n, n), image, Optional.empty(), java.util.List.of(), meta);
         });
      }
      return true;
   }

   // ---------------------------------------------------------------- finding the frame

   /** How many pixels the frame takes on the left, right, top and bottom, or null without one. */
   private static int[] frame(int[] px, int n, String name, boolean framed) {
      float[][] columns = new float[n][4], rows = new float[n][4];
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) {
            int c = px[y * n + x], a = c >>> 24;
            if (!framed && a != 255) return null;
            float s = a / 255f / n;
            float[] part = {(c >> 16 & 255) * s, (c >> 8 & 255) * s, (c & 255) * s, a / (float) n};
            for (int i = 0; i < 4; i++) {
               columns[x][i] += part[i];
               rows[y][i] += part[i];
            }
         }
      }
      int[] f = {side(columns, false), side(columns, true), side(rows, false), side(rows, true)};
      int[] sorted = f.clone();
      Arrays.sort(sorted);
      if (sorted[0] > 0) {
         // A frame all around is equally thick everywhere; one side may look thicker or thinner because of its shading.
         Arrays.fill(f, sorted[2]);
      } else if (!framed || sorted[3] == 0) {
         return null;
      }
      int unit = Math.max(1, n / 16);
      if (name.equals("netherite_block")) {
         for (int i = 0; i < 4; i++) f[i] = Math.max(f[i], 2 * unit);
      } else if (name.endsWith("sandstone") && f[2] > 0) {
         // The band at the top is light, plain, dark.
         f[2] = Math.max(f[2], 3 * unit);
      }
      return f;
   }

   /** How many lines from this side on stand out from the middle more than any line of the middle does. */
   private static int side(float[][] lines, boolean fromEnd) {
      int n = lines.length, most = Math.max(1, n / 5);
      float[] middle = new float[4], sort = new float[n - 2 * most];
      for (int i = 0; i < 4; i++) {
         for (int l = 0; l < sort.length; l++) sort[l] = lines[most + l][i];
         Arrays.sort(sort);
         middle[i] = (sort[(sort.length - 1) / 2] + sort[sort.length / 2]) / 2f;
      }
      float worst = 0f;
      for (int l = most; l < n - most; l++) worst = Math.max(worst, apart(lines[l], middle));
      int wide = 0;
      while (wide < most) {
         float d = apart(lines[fromEnd ? n - 1 - wide : wide], middle);
         if (d <= 14f || d <= worst * 1.35f) break;
         wide++;
      }
      return wide;
   }

   private static float apart(float[] a, float[] b) {
      return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]) + Math.abs(a[3] - b[3]);
   }

   // ---------------------------------------------------------------- painting

   /** The texture with parts of its frame painted over by its middle: with its main colour if it has one, else mirrored. */
   private static int[] paint(int[] px, int n, int[] frame, int picture) {
      int left = frame[0], right = n - frame[1], top = frame[2], bottom = n - frame[3];
      Map<Integer, Integer> count = new HashMap<>();
      int main = 0, best = 0;
      for (int y = top; y < bottom; y++) {
         for (int x = left; x < right; x++) {
            int c = px[y * n + x], many = count.merge(c, 1, Integer::sum);
            if (many > best) {
               best = many;
               main = c;
            }
         }
      }
      boolean plain = best * 2 > (right - left) * (bottom - top);
      int[] out = new int[n * n];
      for (int y = 0; y < n; y++) {
         int my = mirror(y, top, bottom);
         for (int x = 0; x < n; x++) {
            int mx = mirror(x, left, right);
            boolean side = mx != x, end = my != y;
            int c;
            if (picture == ROWS && end) {
               c = px[y * n + mx];
            } else if (picture == COLUMNS && side) {
               c = px[my * n + x];
            } else if (picture == CORNERS && side && end) {
               c = px[y * n + x];
            } else {
               c = plain && (side || end) ? main : px[my * n + mx];
            }
            out[y * n + x] = c;
         }
      }
      return out;
   }

   private static int mirror(int i, int from, int to) {
      return i < from ? 2 * from - 1 - i : i >= to ? 2 * to - 1 - i : i;
   }
}
