package com.fluffyaddons.features.connected;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.ShadeMode;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A block model that looks at its neighbours while a chunk is built. Each face is four quarters; every quarter shows the
 * picture that fits the two neighbours it touches. A face whose quarters agree, like one inside a big wall, stays one quad.
 */
final class JoinedModel extends WrapperBlockStateModel {
   private static final Direction[] FACES = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};
   /** More different quads than any normal model has: a model that makes new ones each time isn't remembered. */
   private static final int MOST = 256;

   /** One quarter of a quad: the neighbours it touches and how it looks with each picture. */
   private record Quarter(Direction across, Direction along, BakedQuad[] looks) {
   }

   private record Face(BakedQuad[] whole, Quarter[] quarters) {
   }

   private final boolean glass;
   private final boolean pane;
   private final Map<TextureAtlasSprite, TextureAtlasSprite[]> pictures;
   /** Replaced, never changed, so the chunk builder threads can read it without a lock. */
   private volatile Map<BakedQuad, Face> faces = new IdentityHashMap<>();

   private JoinedModel(BlockStateModel model, boolean glass, boolean pane, Map<TextureAtlasSprite, TextureAtlasSprite[]> pictures) {
      super(model);
      this.glass = glass;
      this.pane = pane;
      this.pictures = pictures;
   }

   static BlockStateModel wrap(BlockStateModel model, ModelModifier.AfterBakeBlock.Context context) {
      if (model == null || ConnectedTextures.loaded == ConnectedTextures.OFF) return model;
      BlockState state = context.state();
      String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
      boolean pane = state.getBlock() instanceof IronBarsBlock && name.endsWith("glass_pane");
      boolean glass = pane || name.endsWith("glass");
      if (!pane && (state.getBlock() instanceof EntityBlock || state.getBlock() instanceof RotatedPillarBlock
         || !state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) {
         return model;
      }
      if (!glass && ConnectedTextures.loaded != ConnectedTextures.ALL) return model;

      List<BlockStateModelPart> parts = new ArrayList<>();
      model.collectParts(RandomSource.create(42L), parts);
      Map<TextureAtlasSprite, TextureAtlasSprite[]> pictures = new IdentityHashMap<>();
      MaterialBaker materials = context.baker().materials();
      for (BlockStateModelPart part : parts) {
         for (Direction side : FACES) {
            for (BakedQuad quad : part.getQuads(side)) {
               TextureAtlasSprite sprite = quad.materialInfo().sprite();
               Identifier texture = sprite.contents().name();
               if (pictures.containsKey(sprite) || !JoinedSprites.has(texture)) continue;
               TextureAtlasSprite[] all = new TextureAtlasSprite[5];
               all[JoinedSprites.FULL] = sprite;
               for (int k = JoinedSprites.NONE; k <= JoinedSprites.CORNERS; k++) {
                  all[k] = materials.get(new Material(JoinedSprites.id(texture, k)), () -> "Connected Textures").sprite();
               }
               pictures.put(sprite, all);
            }
         }
      }
      // A pane is wrapped even without a frame in its texture: the rims between stacked panes still have to go.
      return pictures.isEmpty() && !pane ? model : new JoinedModel(model, glass, pane, pictures);
   }

   private boolean active() {
      return ConnectedTextures.shown == ConnectedTextures.ALL || this.glass && ConnectedTextures.shown == ConnectedTextures.GLASS;
   }

   @Override
   public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
      // The look depends on the neighbours, so it can't be shared between places.
      return this.active() ? null : super.createGeometryKey(level, pos, state, random);
   }

   @Override
   public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> hidden) {
      if (!this.active() || !this.touches(level, pos, state)) {
         super.emitQuads(out, level, pos, state, random, hidden);
         return;
      }
      List<BlockStateModelPart> parts = new ArrayList<>();
      this.wrapped.collectParts(random, parts);
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      for (int p = 0; p < parts.size(); p++) {
         BlockStateModelPart part = parts.get(p);
         TriState smooth = part.useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE;
         for (Direction side : FACES) {
            if (side != null && hidden.test(side)) continue;
            List<BakedQuad> quads = part.getQuads(side);
            for (int q = 0; q < quads.size(); q++) {
               BakedQuad quad = quads.get(q);
               Face face = this.pictures.containsKey(quad.materialInfo().sprite()) ? this.face(quad) : null;
               if (face == null) {
                  if (this.pane && this.between(level, pos, state, at, quad)) continue;
                  emit(out, quad, side, smooth);
                  continue;
               }
               Quarter[] quarters = face.quarters;
               int looks = 0;
               boolean same = true;
               for (int i = 0; i < quarters.length; i++) {
                  int look = this.look(level, pos, state, at, quarters[i]);
                  looks |= look << i * 3;
                  same &= look == (looks & 7);
               }
               if (same) {
                  emit(out, face.whole[looks & 7], side, smooth);
               } else {
                  for (int i = 0; i < quarters.length; i++) emit(out, quarters[i].looks[looks >> i * 3 & 7], side, smooth);
               }
            }
         }
      }
   }

   private static void emit(QuadEmitter out, BakedQuad quad, Direction side, TriState smooth) {
      out.cullFace(side);
      out.fromBakedQuad(quad);
      out.ambientOcclusion(smooth);
      out.shadeMode(ShadeMode.VANILLA);
      out.emit();
   }

   // ---------------------------------------------------------------- neighbours

   private boolean touches(BlockAndTintGetter level, BlockPos pos, BlockState state) {
      BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
      for (int i = 0; i < 6; i++) {
         if (this.joins(state, level.getBlockState(at.setWithOffset(pos, FACES[i])))) return true;
      }
      return false;
   }

   private boolean joins(BlockState state, BlockState other) {
      return this.pane ? other.getBlock() == state.getBlock() : other == state;
   }

   private int look(BlockAndTintGetter level, BlockPos pos, BlockState state, BlockPos.MutableBlockPos at, Quarter quarter) {
      Direction across = quarter.across, along = quarter.along;
      boolean a = this.connected(level, state, at.setWithOffset(pos, across), across, along);
      boolean b = this.connected(level, state, at.setWithOffset(pos, along), along, across);
      if (!a) return b ? JoinedSprites.COLUMNS : JoinedSprites.FULL;
      if (!b) return JoinedSprites.ROWS;
      at.setWithOffset(pos, across).move(along);
      return this.joins(state, level.getBlockState(at)) ? JoinedSprites.NONE : JoinedSprites.CORNERS;
   }

   private boolean connected(BlockAndTintGetter level, BlockState state, BlockPos at, Direction to, Direction beside) {
      BlockState other = level.getBlockState(at);
      if (!this.joins(state, other)) return false;
      if (!this.pane) return true;
      // Sideways a pane joins along its arm; upwards only where the other pane has the same arm.
      if (to.getAxis().isHorizontal()) return state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(to));
      return !beside.getAxis().isHorizontal() || !state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(beside))
         || other.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(beside));
   }

   /** Whether this is the top or bottom rim of a pane with the same part of another pane right behind it. */
   private boolean between(BlockAndTintGetter level, BlockPos pos, BlockState state, BlockPos.MutableBlockPos at, BakedQuad quad) {
      Direction to = quad.direction();
      if (to.getAxis().isHorizontal()) return false;
      float edge = (quad.position0().y() + quad.position2().y()) / 2f;
      if (Math.abs(edge - (to == Direction.UP ? 1f : 0f)) > 0.01f) return false;
      BlockState other = level.getBlockState(at.setWithOffset(pos, to));
      if (!this.joins(state, other)) return false;
      float x = (quad.position0().x() + quad.position2().x()) / 2f - 0.5f, z = (quad.position0().z() + quad.position2().z()) / 2f - 0.5f;
      if (Math.abs(x) < 0.05f && Math.abs(z) < 0.05f) return true;
      Direction arm = Math.abs(x) > Math.abs(z) ? x > 0f ? Direction.EAST : Direction.WEST : z > 0f ? Direction.SOUTH : Direction.NORTH;
      return other.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(arm));
   }

   // ---------------------------------------------------------------- cutting quads

   private Face face(BakedQuad quad) {
      Map<BakedQuad, Face> known = this.faces;
      if (known.containsKey(quad)) return known.get(quad);
      Face made = cut(quad, this.pictures.get(quad.materialInfo().sprite()));
      synchronized (this) {
         if (this.faces.size() < MOST) {
            Map<BakedQuad, Face> more = new IdentityHashMap<>(this.faces);
            more.put(quad, made);
            this.faces = more;
         }
      }
      return made;
   }

   /** Cuts a quad at the middle of its texture, or returns null for one that doesn't lie straight on it. */
   private static Face cut(BakedQuad quad, TextureAtlasSprite[] pictures) {
      TextureAtlasSprite sprite = pictures[JoinedSprites.FULL];
      float[] u = new float[4], v = new float[4];
      float u0 = 9f, u1 = -9f, v0 = 9f, v1 = -9f;
      for (int i = 0; i < 4; i++) {
         long uv = quad.packedUV(i);
         u[i] = tidy((UVPair.unpackU(uv) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()));
         v[i] = tidy((UVPair.unpackV(uv) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()));
         u0 = Math.min(u0, u[i]);
         u1 = Math.max(u1, u[i]);
         v0 = Math.min(v0, v[i]);
         v1 = Math.max(v1, v[i]);
      }
      if (u1 - u0 < 0.001f || v1 - v0 < 0.001f) return null;
      Vector3fc[] corner = new Vector3fc[4];
      for (int i = 0; i < 4; i++) {
         boolean right = u[i] == u1, down = v[i] == v1;
         if (!right && u[i] != u0 || !down && v[i] != v0) return null;
         corner[(right ? 1 : 0) + (down ? 2 : 0)] = quad.position(i);
      }
      for (Vector3fc c : corner) if (c == null) return null;
      Direction right = direction(corner[0], corner[1]), down = direction(corner[0], corner[2]);
      if (right == null || down == null) return null;

      List<Quarter> quarters = new ArrayList<>(4);
      for (int half = 0; half < 4; half++) {
         boolean east = (half & 1) != 0, south = (half & 2) != 0;
         float a0 = east ? Math.max(u0, 0.5f) : u0, a1 = east ? u1 : Math.min(u1, 0.5f);
         float b0 = south ? Math.max(v0, 0.5f) : v0, b1 = south ? v1 : Math.min(v1, 0.5f);
         if (a1 - a0 < 0.001f || b1 - b0 < 0.001f) continue;
         BakedQuad[] looks = new BakedQuad[5];
         for (int k = 0; k < 5; k++) looks[k] = piece(quad, pictures[k], corner, u, v, u0, u1, v0, v1, a0, a1, b0, b1);
         quarters.add(new Quarter(east ? right : right.getOpposite(), south ? down : down.getOpposite(), looks));
      }
      if (quarters.isEmpty()) return null;
      BakedQuad[] whole = new BakedQuad[5];
      whole[0] = quad;
      for (int k = 1; k < 5; k++) whole[k] = piece(quad, pictures[k], corner, u, v, u0, u1, v0, v1, u0, u1, v0, v1);
      return new Face(whole, quarters.toArray(new Quarter[0]));
   }

   /** The part of the quad between a0..a1 and b0..b1 of its texture, with another picture on it. */
   private static BakedQuad piece(BakedQuad quad, TextureAtlasSprite picture, Vector3fc[] corner, float[] u, float[] v, float u0, float u1,
      float v0, float v1, float a0, float a1, float b0, float b1) {
      Vector3f[] at = new Vector3f[4];
      long[] uv = new long[4];
      for (int i = 0; i < 4; i++) {
         float a = u[i] == u1 ? a1 : a0, b = v[i] == v1 ? b1 : b0;
         float s = (a - u0) / (u1 - u0), t = (b - v0) / (v1 - v0);
         at[i] = new Vector3f(corner[0]).lerp(corner[1], s).add(new Vector3f(corner[2]).sub(corner[0]).mul(t));
         uv[i] = UVPair.pack(picture.getU0() + (picture.getU1() - picture.getU0()) * a, picture.getV0() + (picture.getV1() - picture.getV0()) * b);
      }
      BakedQuad.MaterialInfo m = quad.materialInfo();
      return new BakedQuad(at[0], at[1], at[2], at[3], uv[0], uv[1], uv[2], uv[3], quad.direction(), new BakedQuad.MaterialInfo(picture, m.layer(),
         m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), m.tintIndex(), m.shadeDirectionOverride(), m.lightEmission()));
   }

   /** Rounded to a thousandth, so corners that should line up do. */
   private static float tidy(float f) {
      return Math.round(f * 1024f) / 1024f;
   }

   private static Direction direction(Vector3fc from, Vector3fc to) {
      float x = to.x() - from.x(), y = to.y() - from.y(), z = to.z() - from.z();
      float ax = Math.abs(x), ay = Math.abs(y), az = Math.abs(z), most = Math.max(ax, Math.max(ay, az));
      if (most < 0.001f || ax + ay + az - most > 0.01f) return null;
      return most == ax ? x > 0 ? Direction.EAST : Direction.WEST : most == ay ? y > 0 ? Direction.UP : Direction.DOWN : z > 0 ? Direction.SOUTH : Direction.NORTH;
   }
}
