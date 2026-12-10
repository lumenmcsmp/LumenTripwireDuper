package dev.lumenmc.tripwireduper.logic;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Per-dimension bookkeeping, all keyed by primitive packed {@link BlockPos} longs. Everything one
 * structure needs lives in one {@link Structure} object, so a hook update is a single hash lookup.
 * Server thread only.
 */
public final class TripwireStateTracker {
	public enum State { IDLE, ARMED, TRIGGERED }

	/** Mutable state for one tripwire structure. */
	public static final class Structure {
		public State state = State.IDLE;
		public boolean lastPowered;
		public long lastDuplicationTick = Long.MIN_VALUE;
		public long minecartTick = Long.MIN_VALUE;
		/** The hooks, so tick mode and the overlap check know where the farm is (null until it is registered). */
		public BlockPos a;
		public BlockPos b;
		public Direction facing;
		public long validatedTick = Long.MIN_VALUE;
		public long messageTick = Long.MIN_VALUE;

		/** Whether it produced recently enough to count against the active-farm limits. */
		public boolean active(long now, int windowTicks) {
			return lastDuplicationTick != Long.MIN_VALUE && now - lastDuplicationTick <= windowTicks;
		}
	}

	private static final class LevelState {
		final Long2ObjectOpenHashMap<Structure> structures = new Long2ObjectOpenHashMap<>();
		/** door/trapdoor/gate position -> tick it was toggled. Tiny: pruned as it is read. */
		final Long2LongOpenHashMap doors = new Long2LongOpenHashMap();
	}

	private final Map<ResourceKey<Level>, LevelState> levels = new HashMap<>();

	private LevelState level(Level level) {
		return levels.computeIfAbsent(level.dimension(), k -> new LevelState());
	}

	// ---- structures -------------------------------------------------------------------------

	/** The structure's data, or null if it has never been seen / was reset. */
	public Structure peek(Level level, long key) {
		LevelState s = levels.get(level.dimension());
		return s == null ? null : s.structures.get(key);
	}

	public Structure getOrCreate(Level level, long key) {
		return level(level).structures.computeIfAbsent(key, k -> new Structure());
	}

	/** Remembers where the structure is. Safe to call on every update. */
	public void register(Structure st, TripwireStructureValidator.Structure shape) {
		st.a = shape.a();
		st.b = shape.b();
		st.facing = shape.facing();
	}

	/** Every registered structure of the dimension (a copy: callers may reset entries while looping). */
	public List<Structure> registered(Level level) {
		LevelState s = levels.get(level.dimension());
		List<Structure> out = new ArrayList<>();
		if (s != null) for (Structure st : s.structures.values()) if (st.a != null) out.add(st);
		return out;
	}

	/** Active farms (see {@link Structure#active}) in this dimension. */
	public int activeCount(Level level, long now, int windowTicks) {
		LevelState s = levels.get(level.dimension());
		int n = 0;
		if (s != null) for (Structure st : s.structures.values()) if (st.active(now, windowTicks)) n++;
		return n;
	}

	/** Active farms in every dimension. */
	public int activeCountAll(long now, int windowTicks) {
		int n = 0;
		for (LevelState s : levels.values()) for (Structure st : s.structures.values()) if (st.active(now, windowTicks)) n++;
		return n;
	}

	/** Resets by structure object (tick mode walks the registered list, not keys). */
	public void resetStructure(Level level, Structure target) {
		LevelState s = levels.get(level.dimension());
		if (s != null) s.structures.values().removeIf(x -> x == target);
	}

	public void reset(Level level, long key) {
		LevelState s = levels.get(level.dimension());
		if (s != null) {
			s.structures.remove(key);
		}
	}

	public void arm(Structure st) {
		st.state = State.ARMED;
		st.lastPowered = false;
	}

	/** Records the hook's power level and reports whether it just rose (unpowered -> powered). */
	public boolean detectRisingEdge(Structure st, boolean powered) {
		boolean edge = !st.lastPowered && powered;
		st.lastPowered = powered;
		return edge;
	}

	public boolean canDuplicate(Structure st, long now, int cooldownTicks) {
		return st.lastDuplicationTick == Long.MIN_VALUE || now - st.lastDuplicationTick >= cooldownTicks;
	}

	public void recordDuplication(Structure st, long now) {
		st.lastDuplicationTick = now;
		st.state = State.TRIGGERED;
	}

	public boolean hasRecentMinecart(Structure st, long now, int windowTicks) {
		return st.minecartTick != Long.MIN_VALUE && now - st.minecartTick <= windowTicks;
	}

	// ---- doors ------------------------------------------------------------------------------

	public void recordDoorToggle(Level level, BlockPos pos, long now) {
		level(level).doors.put(pos.asLong(), now);
	}

	/**
	 * True if any door toggled within {@code windowTicks} lies within 2 blocks (Chebyshev) of either
	 * base. Iterates the handful of recent toggles instead of probing 2 x 125 cells.
	 */
	public boolean hasRecentDoorToggle(Level level, BlockPos base1, BlockPos base2, long now, int windowTicks) {
		LevelState s = levels.get(level.dimension());
		if (s == null || s.doors.isEmpty()) {
			return false;
		}
		boolean found = false;
		Iterator<Long2LongMap.Entry> it = s.doors.long2LongEntrySet().fastIterator();
		while (it.hasNext()) {
			Long2LongMap.Entry e = it.next();
			if (now - e.getLongValue() > windowTicks) {
				it.remove();
				continue;
			}
			long p = e.getLongKey();
			if (near(p, base1) || near(p, base2)) {
				found = true;
			}
		}
		return found;
	}

	private static boolean near(long packed, BlockPos base) {
		return Math.abs(BlockPos.getX(packed) - base.getX()) <= 2
			&& Math.abs(BlockPos.getY(packed) - base.getY()) <= 2
			&& Math.abs(BlockPos.getZ(packed) - base.getZ()) <= 2;
	}

	// ---- housekeeping -----------------------------------------------------------------------

	/** Drops expired entries and structures whose chunks are no longer loaded. */
	public void cleanup(Level level, int maxWindowTicks) {
		LevelState s = levels.get(level.dimension());
		if (s == null) {
			return;
		}
		long now = level.getGameTime();
		s.doors.long2LongEntrySet().removeIf(e -> now - e.getLongValue() > maxWindowTicks);
		s.structures.keySet().removeIf(k -> !level.hasChunkAt(BlockPos.of(k)));
	}

	public void clear() {
		levels.clear();
	}
}
