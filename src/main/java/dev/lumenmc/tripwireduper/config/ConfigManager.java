package dev.lumenmc.tripwireduper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.tripwireduper.LumenTripwireDuper;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Loads config/lumentripwireduper.json and resolves item ids once, so triggers do no parsing. */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** An output entry with its item already looked up. */
	public record ResolvedOutput(Item item, int minCount, int maxCount, double chance) {}

	/** Immutable snapshot swapped atomically on reload. */
	public record Snapshot(DuperConfig config, List<ResolvedOutput> outputs) {}

	private static volatile Snapshot current = build(new DuperConfig());

	private ConfigManager() {}

	public static Snapshot get() {
		return current;
	}

	public static Path path() {
		Path dir = FabricLoader.getInstance().getConfigDir();
		LegacyConfig.migrate(dir);
		return dir.resolve(LegacyConfig.FILE_NAME);
	}

	/** (Re)loads the file, writing the defaults if it is missing. Returns warnings for the caller to show. */
	public static List<String> load() {
		List<String> problems = new ArrayList<>();
		Path path = path();
		DuperConfig cfg = null;
		if (Files.exists(path)) {
			try (Reader r = Files.newBufferedReader(path)) {
				cfg = GSON.fromJson(r, DuperConfig.class);
			} catch (Exception e) {
				problems.add("Could not read " + path.getFileName() + ": " + e.getMessage() + " (keeping previous settings)");
				return problems;
			}
		}
		boolean fresh = cfg == null;
		if (fresh) {
			cfg = new DuperConfig();
		}
		cfg.sanitize();
		Snapshot snap = build(cfg, problems);
		current = snap;
		if (fresh) {
			write(cfg, problems);
		}
		return problems;
	}

	/** Writes the settings in use back to the file (after a command changed one). Returns false if it could not be written. */
	public static boolean save() {
		List<String> problems = new ArrayList<>();
		write(current.config(), problems);
		logProblems(problems);
		return problems.isEmpty();
	}

	private static void write(DuperConfig cfg, List<String> problems) {
		try {
			Files.createDirectories(path().getParent());
			try (Writer w = Files.newBufferedWriter(path())) {
				GSON.toJson(cfg, w);
			}
		} catch (IOException e) {
			problems.add("Could not write default config: " + e.getMessage());
		}
	}

	private static Snapshot build(DuperConfig cfg) {
		return build(cfg, new ArrayList<>());
	}

	private static Snapshot build(DuperConfig cfg, List<String> problems) {
		List<ResolvedOutput> resolved = new ArrayList<>();
		for (DuperConfig.Output o : cfg.outputs) {
			Identifier id = Identifier.tryParse(o.item);
			Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
			if (item == null || item == Items.AIR) {
				problems.add("Unknown output item '" + o.item + "', entry ignored");
				continue;
			}
			if (o.maxCount <= 0 || o.chance <= 0) {
				continue; // legitimately disabled entry
			}
			resolved.add(new ResolvedOutput(item, o.minCount, o.maxCount, o.chance));
		}
		// An explicitly empty "outputs" list means "output nothing"; only an all-invalid list falls back.
		if (resolved.isEmpty() && !cfg.outputs.isEmpty() && cfg.outputs.stream().anyMatch(o -> o.maxCount > 0 && o.chance > 0)) {
			problems.add("No valid output entries, falling back to tripwire_hook");
			resolved.add(new ResolvedOutput(Items.TRIPWIRE_HOOK, 1, 1, 1.0));
		}
		return new Snapshot(cfg, List.copyOf(resolved));
	}

	public static void logProblems(List<String> problems) {
		for (String p : problems) {
			LumenTripwireDuper.LOGGER.warn("[config] {}", p);
		}
	}
}
