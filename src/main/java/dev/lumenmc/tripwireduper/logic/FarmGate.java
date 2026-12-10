package dev.lumenmc.tripwireduper.logic;

import dev.lumenmc.tripwireduper.Lang;
import dev.lumenmc.tripwireduper.LumenTripwireDuper;
import dev.lumenmc.tripwireduper.config.DuperConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * The StringDuper-style safeguards in front of an output: a player must be near, the number of active farms is capped (server wide and per
 * dimension) and farms whose tripwire lines cross each other are refused. All of it is off in the default config, so the classic mod is
 * unchanged. {@link #decide} is pure (unit tested); {@link #check} gathers its inputs from the world.
 */
public final class FarmGate {
	public enum Result { OK, NO_PLAYER, LIMIT_GLOBAL, LIMIT_LEVEL, OVERLAP }

	private FarmGate() {}

	/** Pure decision. A farm that is already active never counts against the limits (only a newcomer is refused). */
	public static Result decide(DuperConfig cfg, boolean playerNear, boolean selfActive, int activeAll, int activeLevel, boolean overlapping) {
		if (cfg.activationRadius > 0 && !playerNear) return Result.NO_PLAYER;
		if (cfg.blockOverlappingFarms && overlapping) return Result.OVERLAP;
		if (!selfActive) {
			if (cfg.maxActiveFarms > 0 && activeAll >= cfg.maxActiveFarms) return Result.LIMIT_GLOBAL;
			if (cfg.maxActiveFarmsPerLevel > 0 && activeLevel >= cfg.maxActiveFarmsPerLevel) return Result.LIMIT_LEVEL;
		}
		return Result.OK;
	}

	/** Whether two tripwire lines (horizontal, axis aligned, at one height each) share a block. They are degenerate boxes, so box overlap is line overlap. */
	public static boolean linesTouch(BlockPos a1, BlockPos b1, BlockPos a2, BlockPos b2) {
		if (a1.getY() != a2.getY()) return false;
		return Math.max(Math.min(a1.getX(), b1.getX()), Math.min(a2.getX(), b2.getX())) <= Math.min(Math.max(a1.getX(), b1.getX()), Math.max(a2.getX(), b2.getX()))
			&& Math.max(Math.min(a1.getZ(), b1.getZ()), Math.min(a2.getZ(), b2.getZ())) <= Math.min(Math.max(a1.getZ(), b1.getZ()), Math.max(a2.getZ(), b2.getZ()));
	}

	/** Gathers the inputs from the world and decides for one farm. Server side only. */
	public static Result check(Level level, TripwireStateTracker tracker, TripwireStateTracker.Structure st, DuperConfig cfg, long now) {
		if (cfg.activationRadius == 0 && cfg.maxActiveFarms == 0 && cfg.maxActiveFarmsPerLevel == 0 && !cfg.blockOverlappingFarms) return Result.OK;
		boolean near = cfg.activationRadius <= 0 || playerNear(level, st.a, cfg.activationRadius);
		boolean overlap = false;
		if (cfg.blockOverlappingFarms && st.a != null) {
			for (TripwireStateTracker.Structure other : tracker.registered(level)) {
				if (other != st && linesTouch(st.a, st.b, other.a, other.b)) { overlap = true; break; }
			}
		}
		boolean self = st.active(now, cfg.activeWindowTicks);
		int all = cfg.maxActiveFarms > 0 ? tracker.activeCountAll(now, cfg.activeWindowTicks) : 0;
		int inLevel = cfg.maxActiveFarmsPerLevel > 0 ? tracker.activeCount(level, now, cfg.activeWindowTicks) : 0;
		return decide(cfg, near, self, all, inLevel, overlap);
	}

	private static boolean playerNear(Level level, BlockPos pos, int radius) {
		if (pos == null) return false;
		double r2 = (double) radius * radius;
		for (var p : level.players()) {
			if (!p.isSpectator() && p.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= r2) return true;
		}
		return false;
	}

	/** Debug line and, rate limited per farm, a message to the players around it. */
	public static void refused(Level level, TripwireStateTracker.Structure st, Result why, DuperConfig cfg, long now) {
		if (cfg.debug) LumenTripwireDuper.LOGGER.info("[debug] farm at {} refused: {}", st.a, why);
		if (!cfg.playerMessages || why == Result.NO_PLAYER || !(level instanceof ServerLevel server) || st.a == null) return;
		if (st.messageTick != Long.MIN_VALUE && now - st.messageTick < cfg.messageCooldownTicks) return;
		st.messageTick = now;
		String key = switch (why) {
			case LIMIT_GLOBAL -> "lumentripwireduper.refused.limit_global";
			case LIMIT_LEVEL -> "lumentripwireduper.refused.limit_level";
			default -> "lumentripwireduper.refused.overlap";
		};
		for (ServerPlayer p : server.players()) {
			if (!p.isSpectator() && p.distanceToSqr(st.a.getX() + 0.5, st.a.getY(), st.a.getZ() + 0.5) <= 16 * 16) p.sendSystemMessage(Lang.msg(p, key));
		}
	}
}
