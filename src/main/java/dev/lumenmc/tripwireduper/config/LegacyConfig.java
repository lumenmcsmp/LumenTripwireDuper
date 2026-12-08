package dev.lumenmc.tripwireduper.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** One-time config migration from the pre-rename file name. Kept free of Minecraft classes so it is unit-testable. */
final class LegacyConfig {
	static final String FILE_NAME = "lumentripwireduper.json";
	static final String LEGACY_FILE_NAME = "tripwireduper.json";

	private LegacyConfig() {}

	/** Copies the old config to the new name once; the old file is kept. Returns true if it copied. */
	static boolean migrate(Path dir) {
		Path legacy = dir.resolve(LEGACY_FILE_NAME);
		Path target = dir.resolve(FILE_NAME);
		if (Files.exists(target) || !Files.exists(legacy)) {
			return false;
		}
		try {
			Files.copy(legacy, target);
			return true;
		} catch (IOException e) {
			return false;
		}
	}
}
