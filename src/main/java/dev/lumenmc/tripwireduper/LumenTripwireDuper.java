package dev.lumenmc.tripwireduper;

import com.mojang.brigadier.Command;
import dev.lumenmc.tripwireduper.config.ConfigManager;
import dev.lumenmc.tripwireduper.logic.DuplicationEngine;
import dev.lumenmc.tripwireduper.logic.TripwireStateTracker;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LumenTripwireDuper implements ModInitializer {
	public static final String MOD_ID = "lumentripwireduper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static final TripwireStateTracker TRACKER = new TripwireStateTracker();
	public static final DuplicationEngine ENGINE = new DuplicationEngine();

	@Override
	public void onInitialize() {
		ConfigManager.logProblems(ConfigManager.load());

		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			int interval = ConfigManager.get().config().cleanupIntervalTicks;
			if (level.getGameTime() % interval == 0) {
				var cfg = ConfigManager.get().config();
				TRACKER.cleanup(level, Math.max(cfg.doorWindowTicks, cfg.minecartWindowTicks));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> TRACKER.clear());

		CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> {
			var root = dispatcher.register(Commands.literal("lumentripwireduper")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("reload").executes(ctx -> {
					ConfigManager.Snapshot previous = ConfigManager.get();
					List<String> problems = ConfigManager.load();
					ConfigManager.logProblems(problems);
					if (ConfigManager.get() == previous) {
						ctx.getSource().sendFailure(Component.literal(
							"LumenTripwireDuper: could not read the config (see log), keeping the previous settings"));
						return 0;
					}
					ctx.getSource().sendSuccess(() -> Component.literal("LumenTripwireDuper config reloaded"
						+ (problems.isEmpty() ? "" : " with " + problems.size() + " warning(s), see log")), true);
					return Command.SINGLE_SUCCESS;
				})));
			// Pre-rename command name, kept as an alias.
			dispatcher.register(Commands.literal("tripwireduper")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.redirect(root));
		});

		LOGGER.info("LumenTripwireDuper initialised (config: {})", ConfigManager.path());
	}
}
