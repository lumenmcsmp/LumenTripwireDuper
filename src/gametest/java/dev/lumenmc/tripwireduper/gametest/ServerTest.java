package dev.lumenmc.tripwireduper.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.lumenmc.tripwireduper.LumenTripwireDuper;
import dev.lumenmc.tripwireduper.config.ConfigManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Headless server test (./gradlew runServerTest): builds a real duper and runs a minecart through it. */
public class ServerTest implements ModInitializer {
    private static final BlockPos HOOK_A = new BlockPos(2, -50, 4);
    private static final BlockPos HOOK_B = new BlockPos(6, -50, 4);
    private static final AABB AREA = new AABB(-8, -64, -8, 16, -40, 16);
    private int ticks;
    private boolean failed;
    private AbstractMinecart cart;

    @Override
    public void onInitialize() {
        if (!Boolean.getBoolean("lumentripwireduper.servertest")) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void check(boolean ok, String what) {
        System.out.println("[ServerTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) failed = true;
    }

    private void finish(MinecraftServer server) {
        System.out.println("[ServerTest] " + (failed ? "FAILED" : "ALL OK"));
        server.halt(false);
        Runtime.getRuntime().halt(failed ? 1 : 0);
    }

    private void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (++ticks == 2) level.setChunkForced(0, 0, true);
        try {
            if (ticks == 40) build(level);
            if (ticks == 50) trigger(level);
            if (ticks == 150) {
                verifyDuper(level);
                edges(server, level);
                finish(server);
            }
        } catch (Throwable t) {
            t.printStackTrace();
            failed = true;
            finish(server);
        }
    }

    private void build(ServerLevel level) {
        ConfigManager.get().config().tickMode = false; // this test drives the farm with a minecart
        ConfigManager.get().config().directToChest = false;
        for (int x = 2; x <= 6; x++) level.setBlock(new BlockPos(x, -51, 4), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(HOOK_A.west(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(HOOK_B.east(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(HOOK_A.west().above(), Blocks.OAK_TRAPDOOR.defaultBlockState(), 3);
        level.setBlock(HOOK_A, Blocks.TRIPWIRE_HOOK.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        level.setBlock(HOOK_B, Blocks.TRIPWIRE_HOOK.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), 3);
        for (int x = 3; x <= 5; x++) level.setBlock(new BlockPos(x, -50, 4), Blocks.TRIPWIRE.defaultBlockState(), 3);
    }

    private void trigger(ServerLevel level) {
        BlockPos door = HOOK_A.west().above();
        level.setBlock(door, level.getBlockState(door).setValue(BlockStateProperties.OPEN, true), 3);
        cart = EntityTypes.MINECART.create(level, EntitySpawnReason.COMMAND);
        cart.setPos(4.5, -50, 4.5);
        level.addFreshEntity(cart);
    }

    private static List<ItemEntity> items(ServerLevel level) {
        return level.getEntitiesOfClass(ItemEntity.class, AREA);
    }

    private static void clear(ServerLevel level) {
        items(level).forEach(ItemEntity::discard);
    }

    private void verifyDuper(ServerLevel level) {
        List<ItemEntity> out = items(level);
        check(out.size() == 1 && out.get(0).getItem().is(Items.TRIPWIRE_HOOK) && out.get(0).getItem().getCount() == 1,
                "one trigger, one tripwire hook (got " + out.stream().map(e -> e.getItem().toString()).toList() + ")");
        check(out.stream().allMatch(e -> e.getItem().getComponentsPatch().isEmpty()), "output carries no extra components");
        check(level.getBlockState(HOOK_A).is(Blocks.TRIPWIRE_HOOK) && level.getBlockState(HOOK_B).is(Blocks.TRIPWIRE_HOOK),
                "hooks stay in place");
        cart.discard();
        clear(level);
        chestSink(level);
        menu(level);
    }

    /** The settings window: clicks change and save the config, nothing can be taken out. */
    private void menu(ServerLevel level) {
        var gp = net.fabricmc.fabric.api.entity.FakePlayer.get(level);
        var m = dev.lumenmc.tripwireduper.TripwireMenu.create(1, gp.getInventory(), gp);
        var cfg = ConfigManager.get().config();
        int batch = cfg.tickBatch, radius = cfg.chestRadius;
        boolean tick = cfg.tickMode;
        m.clicked(6, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, gp);
        check(cfg.tickBatch == 64, "menu: preset 64 per second");
        m.clicked(2, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, gp);
        check(cfg.tickBatch == 4, "menu: preset 4 per second");
        m.clicked(10, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, gp);
        check(cfg.tickMode != tick, "menu: mode toggles");
        m.clicked(14, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, gp);
        check(cfg.chestRadius == radius - 1, "menu: radius down");
        m.clicked(3, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, gp);
        check(cfg.tickBatch == 4, "menu: shift click does nothing");
        check(m.getCarried().isEmpty() && gp.getInventory().isEmpty(), "menu: nothing can be taken out");
        cfg.tickBatch = batch;
        cfg.tickMode = tick;
        cfg.chestRadius = radius;
    }

    /** directToChest: the output goes into a chest next to the hook (no entities); a full chest drops or loses the rest as configured. */
    private void chestSink(ServerLevel level) {
        var cfg = ConfigManager.get().config();
        BlockPos chestPos = HOOK_A.offset(0, 0, 2);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
        var chest = (net.minecraft.world.Container) level.getBlockEntity(chestPos);
        chest.clearContent();
        cfg.directToChest = true;
        cfg.chestRadius = 3;
        LumenTripwireDuper.ENGINE.forgetChests();
        clear(level);
        LumenTripwireDuper.ENGINE.spawnOutput(level, HOOK_A, Direction.EAST, ConfigManager.get());
        int inChest = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(Items.TRIPWIRE_HOOK)) inChest += chest.getItem(i).getCount();
        check(inChest == 1 && items(level).isEmpty(), "directToChest: 1 hook in the chest, no item entity (chest " + inChest + ", entities " + items(level).size() + ")");
        for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, new net.minecraft.world.item.ItemStack(Items.STONE, 64));
        LumenTripwireDuper.ENGINE.spawnOutput(level, HOOK_A, Direction.EAST, ConfigManager.get());
        check(items(level).size() == 1, "full chest + dropWhenChestFull: it drops like before");
        clear(level);
        cfg.dropWhenChestFull = false;
        LumenTripwireDuper.ENGINE.spawnOutput(level, HOOK_A, Direction.EAST, ConfigManager.get());
        check(items(level).isEmpty(), "full chest + dropWhenChestFull=false: the output is lost, nothing drops");
        cfg.dropWhenChestFull = true;
        cfg.directToChest = false;
        chest.clearContent();
        level.setBlock(chestPos, Blocks.AIR.defaultBlockState(), 3);
        clear(level);
    }

    private int spawned(ServerLevel level) {
        clear(level);
        LumenTripwireDuper.ENGINE.spawnOutput(level, HOOK_A, Direction.EAST, ConfigManager.get());
        int n = items(level).size();
        clear(level);
        return n;
    }

    private boolean runs(MinecraftServer server, CommandSourceStack src, String command) {
        try {
            return server.getCommands().getDispatcher().execute(command, src) > 0;
        } catch (CommandSyntaxException e) {
            return false;
        }
    }

    private void edges(MinecraftServer server, ServerLevel level) throws Exception {
        CommandSourceStack op = server.createCommandSourceStack();
        CommandSourceStack nobody = FakePlayer.get(level).createCommandSourceStack();
        for (String name : new String[]{"lumentripwireduper"}) {
            check(runs(server, op, name + " reload"), "op: " + name + " reload");
            check(!runs(server, nobody, name + " reload"), "non-op: " + name + " reload refused");
        }

        level.getGameRules().set(GameRules.BLOCK_DROPS, false, server);
        check(spawned(level) == 0, "block_drops=false: no output");
        level.getGameRules().set(GameRules.BLOCK_DROPS, true, server);
        check(spawned(level) == 1, "block_drops=true: output");

        Path config = FabricLoader.getInstance().getConfigDir().resolve("lumentripwireduper.json");
        Files.writeString(config, "{\"enabled\":");
        check(!runs(server, op, "lumentripwireduper reload"), "broken config: reload reports failure");
        check(Files.readString(config).equals("{\"enabled\":"), "broken config left untouched");
        check(spawned(level) == 1, "broken config: previous settings kept");

        Files.writeString(config, "{\"outputs\":[{\"item\":\"minecraft:string\",\"minCount\":0,\"maxCount\":2147483647}]}");
        check(runs(server, op, "lumentripwireduper reload"), "huge count config loads");
        try {
            int n = spawned(level);
            check(n <= 32, "huge count stays within maxEntitiesPerTrigger (got " + n + ")");
        } catch (RuntimeException e) {
            check(false, "huge count does not throw: " + e);
        }
    }
}
