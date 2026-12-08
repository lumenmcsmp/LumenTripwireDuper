package dev.lumenmc.tripwireduper.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigMigrationTest {
	@Test
	void copiesLegacyOnceAndKeepsOld(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("tripwireduper.json"), "{\"cooldownTicks\":7}");
		assertTrue(LegacyConfig.migrate(dir));
		assertEquals("{\"cooldownTicks\":7}", Files.readString(dir.resolve("lumentripwireduper.json")));
		assertTrue(Files.exists(dir.resolve("tripwireduper.json")));
		Files.writeString(dir.resolve("lumentripwireduper.json"), "new");
		assertFalse(LegacyConfig.migrate(dir));
		assertEquals("new", Files.readString(dir.resolve("lumentripwireduper.json")));
	}

	@Test
	void noLegacyNoCopy(@TempDir Path dir) {
		assertFalse(LegacyConfig.migrate(dir));
		assertFalse(Files.exists(dir.resolve("lumentripwireduper.json")));
	}
}
