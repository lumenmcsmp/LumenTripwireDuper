package dev.lumenmc.tripwireduper.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Raw, serialisable configuration (config/tripwireduper.json). Gson fills the public fields,
 * so every field needs a sensible default for hand-edited files that omit it.
 * Call {@link #sanitize()} after loading; it clamps values and never throws.
 */
public final class DuperConfig {
	/** Master switch. When false the mod does nothing at all. */
	public boolean enabled = true;

	/**
	 * What one successful trigger spawns. Every entry is rolled independently, so you can
	 * output several different items per trigger.
	 */
	public List<Output> outputs = new ArrayList<>(List.of(new Output()));

	/** Minimum ticks between two duplications of the same structure. */
	public int cooldownTicks = 5;
	/** Pickup delay on spawned items, in ticks (players). */
	public int pickupDelayTicks = 20;
	/** How many ticks a minecart crossing the tripwire stays "recent". */
	public int minecartWindowTicks = 2;
	/** How many ticks a door/trapdoor/gate toggle stays "recent". */
	public int doorWindowTicks = 10;
	/** Longest tripwire (blocks between the two hooks) that is recognised. Vanilla allows 41. */
	public int maxTripwireLength = 9;
	/** Safety cap on item entities spawned by one trigger (large counts are split into stacks). */
	public int maxEntitiesPerTrigger = 32;

	/** Spawn position, relative to the triggering hook: forward along its facing. */
	public double spawnForwardOffset = 0.75;
	/** Spawn position, relative to the triggering hook: height above the block's floor. */
	public double spawnYOffset = 0.25;
	/** Horizontal launch speed along the hook's facing. */
	public double spawnSpeed = 0.15;
	/** Upward launch speed. */
	public double spawnUpwardSpeed = 0.15;

	/** How often (ticks) stale tracker entries are purged. */
	public int cleanupIntervalTicks = 200;

	/** Largest count one output entry can ask for (1024 entities of 99). */
	public static final int MAX_COUNT = 1024 * 99;

	public static final class Output {
		/** Item id, e.g. "minecraft:diamond". */
		public String item = "minecraft:tripwire_hook";
		/** Count is chosen uniformly in [minCount, maxCount]. */
		public int minCount = 1;
		public int maxCount = 1;
		/** Probability (0..1) that this entry is produced on a trigger. */
		public double chance = 1.0;
	}

	public void sanitize() {
		if (outputs == null) {
			outputs = new ArrayList<>();
		}
		outputs.removeIf(o -> o == null || o.item == null);
		for (Output o : outputs) {
			// Upper bound keeps maxCount - minCount + 1 from overflowing when a count is rolled.
			o.minCount = Math.clamp(o.minCount, 0, MAX_COUNT);
			o.maxCount = Math.clamp(o.maxCount, o.minCount, MAX_COUNT);
			o.chance = Double.isNaN(o.chance) ? 1.0 : Math.clamp(o.chance, 0.0, 1.0);
		}
		cooldownTicks = Math.max(0, cooldownTicks);
		pickupDelayTicks = Math.clamp(pickupDelayTicks, 0, 32767);
		minecartWindowTicks = Math.max(0, minecartWindowTicks);
		doorWindowTicks = Math.max(0, doorWindowTicks);
		maxTripwireLength = Math.clamp(maxTripwireLength, 1, 41);
		maxEntitiesPerTrigger = Math.clamp(maxEntitiesPerTrigger, 1, 1024);
		cleanupIntervalTicks = Math.max(20, cleanupIntervalTicks);
		spawnSpeed = finite(spawnSpeed, 0.15);
		spawnUpwardSpeed = finite(spawnUpwardSpeed, 0.15);
		spawnForwardOffset = finite(spawnForwardOffset, 0.75);
		spawnYOffset = finite(spawnYOffset, 0.25);
	}

	private static double finite(double v, double fallback) {
		return Double.isFinite(v) ? v : fallback;
	}
}
