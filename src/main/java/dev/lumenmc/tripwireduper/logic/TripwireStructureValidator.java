package dev.lumenmc.tripwireduper.logic;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

/**
 * Recognises the duper structure. Hot paths are written to bail out early: a hook pair is found with
 * at most 2 x maxLength block reads, and the 5x5x5 scans use one chunk lookup per chunk touched.
 */
public final class TripwireStructureValidator {
	private static final int RADIUS = 2;

	/**
	 * A matched pair of hooks. {@code facing} is the facing of hook {@code a}; hook {@code b} faces the other way.
	 * {@code key} identifies the structure (packed position of the lower hook).
	 */
	public record Structure(BlockPos a, BlockPos b, Direction facing, BlockPos base1, BlockPos base2, long key) {}

	private TripwireStructureValidator() {}

	// ---- pairing ----------------------------------------------------------------------------

	/**
	 * Pairs the hook at {@code hookPos} (facing {@code facing}, i.e. string runs that way) with the hook at the
	 * other end. {@code hookPos} need not contain a hook yet (canSurvive is asked before placement).
	 * Cheap: no area scan. Returns null if there is no matching opposite hook.
	 */
	public static Structure pair(Level level, BlockPos hookPos, Direction facing, int maxLength) {
		if (facing.getAxis().isVertical()) {
			return null;
		}
		BlockPos.MutableBlockPos cur = new BlockPos.MutableBlockPos();
		for (int i = 1; i <= maxLength; i++) {
			cur.setWithOffset(hookPos, facing.getStepX() * i, 0, facing.getStepZ() * i);
			BlockState state = stateOrAir(level, cur);
			if (state.is(Blocks.TRIPWIRE_HOOK)) {
				if (state.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing.getOpposite()) {
					return build(hookPos, cur.immutable(), facing);
				}
				return null;
			}
			if (!state.is(Blocks.TRIPWIRE)) {
				return null;
			}
		}
		return null;
	}

	/** Finds the structure (if any) that a tripwire string block at {@code stringPos} belongs to along {@code axis}. */
	public static Structure pairFromString(Level level, BlockPos stringPos, Direction.Axis axis, int maxLength) {
		Direction positive = Direction.get(Direction.AxisDirection.POSITIVE, axis);
		BlockPos hookA = walkToHook(level, stringPos, positive.getOpposite(), maxLength);
		if (hookA == null) {
			return null;
		}
		BlockState hookState = level.getBlockState(hookA);
		if (hookState.getValue(BlockStateProperties.HORIZONTAL_FACING) != positive) {
			return null;
		}
		return pair(level, hookA, positive, maxLength);
	}

	/** Walks from {@code from} (exclusive) along {@code dir} over tripwire until a hook; null otherwise. */
	private static BlockPos walkToHook(Level level, BlockPos from, Direction dir, int maxLength) {
		BlockPos.MutableBlockPos cur = from.mutable();
		for (int i = 0; i <= maxLength; i++) {
			BlockState s = stateOrAir(level, cur);
			if (s.is(Blocks.TRIPWIRE_HOOK)) {
				return cur.immutable();
			}
			if (!s.is(Blocks.TRIPWIRE)) {
				return null;
			}
			cur.move(dir);
		}
		return null;
	}

	private static Structure build(BlockPos hook, BlockPos opposite, Direction facing) {
		// Hook b faces opposite to a, so each base sits behind its own hook.
		BlockPos base1 = hook.relative(facing.getOpposite());
		BlockPos base2 = opposite.relative(facing);
		BlockPos lower = compare(hook, opposite) <= 0 ? hook : opposite;
		return new Structure(hook, opposite, facing, base1, base2, lower.asLong());
	}

	/** Key of the structure a hook belongs to, or the hook's own key when it has no partner. */
	public static long keyOf(Structure structure, BlockPos hookPos) {
		return structure == null ? hookPos.asLong() : structure.key();
	}

	// ---- validation -------------------------------------------------------------------------

	/**
	 * Static shape check: a solid block behind at least one hook, and a door, trapdoor or fence gate within
	 * 2 blocks of a base. (The original mod also demanded a "redstone component" but counted doors as one,
	 * so a door alone was always sufficient; that behaviour is kept.)
	 */
	public static boolean isValid(Level level, Structure s) {
		if (!level.hasChunkAt(s.base1()) && !level.hasChunkAt(s.base2())) {
			return false;
		}
		if (!isSolid(level, s.base1()) && !isSolid(level, s.base2())) {
			return false;
		}
		return containsDoor(level, s.base1()) || containsDoor(level, s.base2());
	}

	/** Dynamic check run at the moment a duplication would happen. */
	public static boolean isDuplicationReady(Level level, Structure s, TripwireStateTracker tracker,
			long now, int doorWindowTicks) {
		// Cheapest gates first; the hook's own power state is checked by the caller.
		if (!tracker.hasRecentDoorToggle(level, s.base1(), s.base2(), now, doorWindowTicks)) {
			return false;
		}
		if (!isMinecartPresent(level, s.a(), s.b())) {
			return false;
		}
		return hasPower(level, s.base1()) || hasPower(level, s.base2());
	}

	public static boolean isMinecartPresent(Level level, BlockPos a, BlockPos b) {
		AABB area = new AABB(
			Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
			Math.max(a.getX(), b.getX()) + 1.0, Math.max(a.getY(), b.getY()) + 1.0, Math.max(a.getZ(), b.getZ()) + 1.0
		).inflate(1.5);
		List<AbstractMinecart> carts = level.getEntitiesOfClass(AbstractMinecart.class, area);
		return !carts.isEmpty();
	}

	// ---- area scans (one chunk lookup per chunk, early exit) --------------------------------

	private static boolean containsDoor(Level level, BlockPos center) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		ChunkAccess chunk = null;
		int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE;
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				int wx = center.getX() + x, wz = center.getZ() + z;
				if (chunk == null || (wx >> 4) != cx || (wz >> 4) != cz) {
					cx = wx >> 4;
					cz = wz >> 4;
					chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
				}
				if (chunk == null) {
					continue;
				}
				for (int y = -RADIUS; y <= RADIUS; y++) {
					pos.set(wx, center.getY() + y, wz);
					if (isDoorLike(chunk.getBlockState(pos))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** True if any redstone-ish component (or a solid block fed by a signal) near {@code center} is powered. */
	private static boolean hasPower(Level level, BlockPos center) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		boolean sawConductor = false;
		ChunkAccess chunk = null;
		int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE;
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				int wx = center.getX() + x, wz = center.getZ() + z;
				if (chunk == null || (wx >> 4) != cx || (wz >> 4) != cz) {
					cx = wx >> 4;
					cz = wz >> 4;
					chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
				}
				if (chunk == null) {
					continue;
				}
				for (int y = -RADIUS; y <= RADIUS; y++) {
					pos.set(wx, center.getY() + y, wz);
					BlockState state = chunk.getBlockState(pos);
					if (state.isAir()) {
						continue;
					}
					Boolean powered = poweredComponent(state);
					if (powered == Boolean.TRUE) {
						return true;
					}
					if (powered == null && !sawConductor && state.isRedstoneConductor(level, pos)) {
						sawConductor = true;
					}
				}
			}
		}
		if (!sawConductor) {
			return false;
		}
		// Slow path, only reached when no component was powered: solid blocks receiving a signal.
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				for (int y = -RADIUS; y <= RADIUS; y++) {
					pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
					if (!level.hasChunkAt(pos)) {
						continue;
					}
					BlockState state = level.getBlockState(pos);
					if (poweredComponent(state) == null && state.isRedstoneConductor(level, pos)
						&& level.hasNeighborSignal(pos)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * TRUE = a known component that is powered, FALSE = known component/other that is not,
	 * null = not a component (candidate for the "solid block with signal" slow path).
	 */
	private static Boolean poweredComponent(BlockState state) {
		Block b = state.getBlock();
		if (b == Blocks.REDSTONE_WIRE) {
			return state.getValue(BlockStateProperties.POWER) > 0;
		}
		if (b == Blocks.POWERED_RAIL || b == Blocks.REPEATER || b == Blocks.COMPARATOR || b == Blocks.OBSERVER) {
			return state.getValue(BlockStateProperties.POWERED);
		}
		if (b == Blocks.REDSTONE_TORCH || b == Blocks.REDSTONE_WALL_TORCH) {
			return state.getValue(BlockStateProperties.LIT);
		}
		if (isDoorLike(state)) {
			return state.getValue(BlockStateProperties.POWERED) || state.getValue(BlockStateProperties.OPEN);
		}
		return null;
	}

	// ---- helpers ----------------------------------------------------------------------------

	public static boolean isDoorLike(BlockState state) {
		Block b = state.getBlock();
		return b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock;
	}

	private static boolean isSolid(Level level, BlockPos pos) {
		return level.hasChunkAt(pos) && level.getBlockState(pos).isRedstoneConductor(level, pos);
	}

	private static BlockState stateOrAir(Level level, BlockPos pos) {
		return level.hasChunkAt(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
	}

	private static int compare(BlockPos a, BlockPos b) {
		int c = Integer.compare(a.getX(), b.getX());
		if (c != 0) return c;
		c = Integer.compare(a.getY(), b.getY());
		return c != 0 ? c : Integer.compare(a.getZ(), b.getZ());
	}
}
