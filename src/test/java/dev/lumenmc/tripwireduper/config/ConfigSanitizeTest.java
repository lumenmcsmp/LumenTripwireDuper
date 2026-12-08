package dev.lumenmc.tripwireduper.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ConfigSanitizeTest {
	@Test
	void hugeCountsNeverOverflowTheRoll() {
		DuperConfig cfg = new DuperConfig();
		DuperConfig.Output o = cfg.outputs.get(0);
		o.minCount = 0;
		o.maxCount = Integer.MAX_VALUE;
		cfg.sanitize();
		assertEquals(DuperConfig.MAX_COUNT, o.maxCount);
		assertTrue(o.maxCount - o.minCount + 1 > 0);
	}
}
