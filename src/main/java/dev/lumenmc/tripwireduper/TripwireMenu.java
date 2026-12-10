package dev.lumenmc.tripwireduper;

import dev.lumenmc.tripwireduper.config.ConfigManager;
import dev.lumenmc.tripwireduper.config.DuperConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

/**
 * Vanilla chest window (no client mod needed) for the farm settings: how many hooks per second (1 to 64), tick or minecart mode,
 * output into a chest, and how far the chest may be. Changes are saved to the config file. Every click is cancelled.
 */
public final class TripwireMenu extends ChestMenu {
    /** Slots 0..6 are the multiplier presets. */
    static final int[] PRESETS = {1, 2, 4, 8, 16, 32, 64};
    static final int MODE = 10, CHEST = 12, RADIUS_DOWN = 14, RADIUS_INFO = 15, RADIUS_UP = 16, MULT_INFO = 22, RELOAD = 26;

    private final ServerPlayer owner;

    private TripwireMenu(int id, Inventory inv, Container c, ServerPlayer owner) {
        super(MenuType.GENERIC_9x3, id, inv, c, 3);
        this.owner = owner;
        fill();
    }

    /** The menu without opening it (tests drive clicks on it directly). */
    public static TripwireMenu create(int id, Inventory inv, ServerPlayer p) {
        return new TripwireMenu(id, inv, new SimpleContainer(27), p);
    }

    public static int open(ServerPlayer p) {
        SimpleContainer c = new SimpleContainer(27);
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new TripwireMenu(id, inv, c, p),
                Component.translatableWithFallback("lumentripwireduper.menu.title", "Tripwire duper")));
        return 1;
    }

    private static Component name(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(key, fallback, args).withStyle(s -> s.withItalic(false));
    }

    private static ItemStack icon(Item item, Component name, List<Component> lore, boolean glint) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_NAME, name);
        if (!lore.isEmpty()) s.set(DataComponents.LORE, new ItemLore(lore));
        if (glint) s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return s;
    }

    private void fill() {
        Container c = getContainer();
        c.clearContent();
        DuperConfig cfg = ConfigManager.get().config();
        for (int i = 0; i < PRESETS.length; i++) {
            boolean on = cfg.tickBatch == PRESETS[i];
            ItemStack s = icon(Items.TRIPWIRE_HOOK, name("lumentripwireduper.menu.times", "%s per second", PRESETS[i]),
                    List.of(name("lumentripwireduper.menu.times_hint", "Click to set")), on);
            s.setCount(PRESETS[i]);
            c.setItem(i, s);
        }
        c.setItem(MODE, icon(cfg.tickMode ? Items.CLOCK : Items.MINECART,
                name(cfg.tickMode ? "lumentripwireduper.menu.mode_tick" : "lumentripwireduper.menu.mode_minecart",
                        cfg.tickMode ? "Mode: automatic (every second)" : "Mode: needs a minecart"),
                List.of(name("lumentripwireduper.menu.click_toggle", "Click to change")), false));
        c.setItem(CHEST, icon(cfg.directToChest ? Items.CHEST : Items.HOPPER,
                name(cfg.directToChest ? "lumentripwireduper.menu.chest_on" : "lumentripwireduper.menu.chest_off",
                        cfg.directToChest ? "Output: into a nearby chest" : "Output: drops as items"),
                List.of(name("lumentripwireduper.menu.click_toggle", "Click to change")), cfg.directToChest));
        c.setItem(RADIUS_DOWN, icon(Items.REDSTONE_BLOCK, name("lumentripwireduper.menu.radius_down", "Chest radius -1"), List.of(), false));
        c.setItem(RADIUS_INFO, icon(Items.COMPASS, name("lumentripwireduper.menu.radius", "Chest within %s blocks of the hook", cfg.chestRadius), List.of(), false));
        c.setItem(RADIUS_UP, icon(Items.EMERALD_BLOCK, name("lumentripwireduper.menu.radius_up", "Chest radius +1"), List.of(), false));
        c.setItem(MULT_INFO, icon(Items.PAPER, name("lumentripwireduper.menu.summary", "%s output(s) per second per farm", cfg.tickBatch), List.of(), false));
        c.setItem(RELOAD, icon(Items.BOOK, name("lumentripwireduper.menu.reload", "Reload the config file"), List.of(), false));
    }

    /** Pure: the multiplier a click on a preset slot sets, or 0 if the slot is not a preset. */
    static int presetAt(int slot) {
        return slot >= 0 && slot < PRESETS.length ? PRESETS[slot] : 0;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (player == owner && input == ContainerInput.PICKUP && slot >= 0 && slot < 27) {
            DuperConfig cfg = ConfigManager.get().config();
            int preset = presetAt(slot);
            if (preset > 0) {
                cfg.tickBatch = preset;
                ConfigManager.save();
            } else {
                switch (slot) {
                    case MODE -> { cfg.tickMode = !cfg.tickMode; ConfigManager.save(); }
                    case CHEST -> { cfg.directToChest = !cfg.directToChest; ConfigManager.save(); }
                    case RADIUS_DOWN -> { cfg.chestRadius = Math.max(1, cfg.chestRadius - 1); ConfigManager.save(); LumenTripwireDuper.ENGINE.forgetChests(); }
                    case RADIUS_UP -> { cfg.chestRadius = Math.min(8, cfg.chestRadius + 1); ConfigManager.save(); LumenTripwireDuper.ENGINE.forgetChests(); }
                    case RELOAD -> {
                        ConfigManager.logProblems(ConfigManager.load());
                        LumenTripwireDuper.ENGINE.forgetChests();
                    }
                    default -> { }
                }
            }
            fill();
        }
        broadcastFullState();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, net.minecraft.world.inventory.Slot slot) {
        return false;
    }
}
