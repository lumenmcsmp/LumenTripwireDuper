package dev.lumenmc.tripwireduper.logic;

import dev.lumenmc.tripwireduper.LumenTripwireDuper;
import dev.lumenmc.tripwireduper.config.ConfigManager;
import dev.lumenmc.tripwireduper.config.DuperConfig;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;

public final class DuplicationEngine {
	/**
	 * Called after a tripwire hook recalculated its state (server side). One pairing, at most one area scan.
	 */
	public void onHookUpdate(Level level, BlockPos pos, Direction facing, boolean powered) {
		ConfigManager.Snapshot snap = ConfigManager.get();
		DuperConfig cfg = snap.config();
		if (!cfg.enabled) {
			return;
		}
		TripwireStateTracker tracker = LumenTripwireDuper.TRACKER;
		TripwireStructureValidator.Structure structure =
			TripwireStructureValidator.pair(level, pos, facing, cfg.maxTripwireLength);
		if (structure == null) {
			tracker.reset(level, pos.asLong());
			return;
		}

		TripwireStateTracker.Structure st = tracker.peek(level, structure.key());
		boolean freshlyCreated = st == null || st.state == TripwireStateTracker.State.IDLE;
		if (!TripwireStructureValidator.isValid(level, structure)) {
			if (st != null) {
				tracker.reset(level, structure.key());
			}
			return;
		}
		if (freshlyCreated) {
			// A minecart may already have created the entry (state IDLE) before the first hook update.
			if (st == null) {
				st = tracker.getOrCreate(level, structure.key());
			}
			tracker.arm(st);
		}

		boolean edge = tracker.detectRisingEdge(st, powered);
		long now = level.getGameTime();
		if (edge && powered && tracker.hasRecentMinecart(st, now, cfg.minecartWindowTicks)) {
			attemptDuplication(level, pos, facing, structure, st, tracker, snap, now);
		}
	}

	private void attemptDuplication(Level level, BlockPos hookPos, Direction facing,
			TripwireStructureValidator.Structure structure, TripwireStateTracker.Structure st,
			TripwireStateTracker tracker, ConfigManager.Snapshot snap, long now) {
		DuperConfig cfg = snap.config();
		if (!tracker.canDuplicate(st, now, cfg.cooldownTicks)) {
			return;
		}
		if (!TripwireStructureValidator.isDuplicationReady(level, structure, tracker, now, cfg.doorWindowTicks)) {
			return;
		}
		spawnOutput(level, hookPos, facing, snap);
		tracker.recordDuplication(st, now);
	}

	/** Spawns the configured output at the hook. Public so a future command/test can reuse it. */
	public void spawnOutput(Level level, BlockPos hookPos, Direction facing, ConfigManager.Snapshot snap) {
		// The output behaves like a block drop, so the block_drops game rule turns it off.
		if (level instanceof ServerLevel server && !server.getGameRules().get(GameRules.BLOCK_DROPS)) {
			return;
		}
		DuperConfig cfg = snap.config();
		List<ConfigManager.ResolvedOutput> outputs = snap.outputs();
		RandomSource random = level.getRandom();
		double fx = facing.getStepX(), fz = facing.getStepZ();
		double x = hookPos.getX() + 0.5 + fx * cfg.spawnForwardOffset;
		double y = hookPos.getY() + cfg.spawnYOffset;
		double z = hookPos.getZ() + 0.5 + fz * cfg.spawnForwardOffset;
		int budget = cfg.maxEntitiesPerTrigger;

		for (ConfigManager.ResolvedOutput out : outputs) {
			if (budget <= 0) {
				break;
			}
			if (out.chance() < 1.0 && random.nextDouble() >= out.chance()) {
				continue;
			}
			int count = out.minCount() == out.maxCount()
				? out.maxCount()
				: out.minCount() + random.nextInt(out.maxCount() - out.minCount() + 1);
			int stackSize = Math.max(1, new ItemStack(out.item()).getMaxStackSize());
			while (count > 0 && budget > 0) {
				int n = Math.min(count, stackSize);
				count -= n;
				budget--;
				ItemEntity entity = new ItemEntity(level, x, y, z, new ItemStack(out.item(), n));
				entity.setDeltaMovement(fx * cfg.spawnSpeed, cfg.spawnUpwardSpeed, fz * cfg.spawnSpeed);
				entity.setPickUpDelay(cfg.pickupDelayTicks);
				level.addFreshEntity(entity);
			}
		}
	}

	/** Called when a minecart is inside a tripwire block. */
	public void onMinecartInTripwire(Level level, BlockPos stringPos) {
		ConfigManager.Snapshot snap = ConfigManager.get();
		DuperConfig cfg = snap.config();
		if (!cfg.enabled) {
			return;
		}
		long now = level.getGameTime();
		TripwireStateTracker tracker = LumenTripwireDuper.TRACKER;
		for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
			TripwireStructureValidator.Structure s =
				TripwireStructureValidator.pairFromString(level, stringPos, axis, cfg.maxTripwireLength);
			if (s == null) {
				continue;
			}
			TripwireStateTracker.Structure st = tracker.peek(level, s.key());
			if (st != null && st.minecartTick == now) {
				continue; // already recorded this tick (several minecarts / several string blocks)
			}
			if (TripwireStructureValidator.isValid(level, s)) {
				tracker.getOrCreate(level, s.key()).minecartTick = now;
			}
		}
	}
}
