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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LumenTripwireDuper implements ModInitializer {
	public static final String MOD_ID = "lumentripwireduper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static final TripwireStateTracker TRACKER = new TripwireStateTracker();
	public static final DuplicationEngine ENGINE = new DuplicationEngine();

	private static int mode(net.minecraft.commands.CommandSourceStack src, boolean tick) {
		ConfigManager.get().config().tickMode = tick;
		ConfigManager.save();
		src.sendSuccess(() -> Lang.msg(src, tick ? "lumentripwireduper.mode.tick" : "lumentripwireduper.mode.minecart"), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int chest(net.minecraft.commands.CommandSourceStack src, boolean on) {
		ConfigManager.get().config().directToChest = on;
		ConfigManager.save();
		src.sendSuccess(() -> Lang.msg(src, on ? "lumentripwireduper.chest.on" : "lumentripwireduper.chest.off"), true);
		return Command.SINGLE_SUCCESS;
	}

	@Override
	public void onInitialize() {
		ConfigManager.logProblems(ConfigManager.load());

		ServerTickEvents.END_LEVEL_TICK.register(ENGINE::tickLevel);
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			int interval = ConfigManager.get().config().cleanupIntervalTicks;
			if (level.getGameTime() % interval == 0) {
				var cfg = ConfigManager.get().config();
				TRACKER.cleanup(level, Math.max(cfg.doorWindowTicks, cfg.minecartWindowTicks));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> TRACKER.clear());

		CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> {
			var root = dispatcher.register(Commands.literal("lumen").then(Commands.literal("tripwire")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> TripwireMenu.open(ctx.getSource().getPlayerOrException()))
				.then(Commands.literal("gui").executes(ctx -> TripwireMenu.open(ctx.getSource().getPlayerOrException())))
				.then(Commands.literal("reload").executes(ctx -> {
					ConfigManager.Snapshot previous = ConfigManager.get();
					ENGINE.forgetChests();
					List<String> problems = ConfigManager.load();
					ConfigManager.logProblems(problems);
					if (ConfigManager.get() == previous) {
						ctx.getSource().sendFailure(Lang.msg(ctx.getSource(), "lumentripwireduper.reload.failed"));
						return 0;
					}
					ctx.getSource().sendSuccess(() -> Lang.msg(ctx.getSource(), problems.isEmpty() ? "lumentripwireduper.reload.ok" : "lumentripwireduper.reload.warnings", problems.size()), true);
					return Command.SINGLE_SUCCESS;
				}))
				.then(Commands.literal("multiplier")
					.executes(ctx -> {
						ctx.getSource().sendSuccess(() -> Lang.msg(ctx.getSource(), "lumentripwireduper.multiplier.show", ConfigManager.get().config().tickBatch), false);
						return Command.SINGLE_SUCCESS;
					})
					.then(Commands.argument("times", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 64)).executes(ctx -> {
						int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "times");
						ConfigManager.get().config().tickBatch = n;
						boolean saved = ConfigManager.save();
						ctx.getSource().sendSuccess(() -> Lang.msg(ctx.getSource(), "lumentripwireduper.multiplier.set", n), true);
						if (!saved) ctx.getSource().sendFailure(Lang.msg(ctx.getSource(), "lumentripwireduper.save.failed"));
						return Command.SINGLE_SUCCESS;
					})))
				.then(Commands.literal("mode")
					.then(Commands.literal("tick").executes(ctx -> mode(ctx.getSource(), true)))
					.then(Commands.literal("minecart").executes(ctx -> mode(ctx.getSource(), false))))
				.then(Commands.literal("chest")
					.then(Commands.literal("on").executes(ctx -> chest(ctx.getSource(), true)))
					.then(Commands.literal("off").executes(ctx -> chest(ctx.getSource(), false))))));
		});

		LOGGER.info("LumenTripwireDuper initialised (config: {})", ConfigManager.path());
	}
}
