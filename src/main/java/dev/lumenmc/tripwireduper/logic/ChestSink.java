package dev.lumenmc.tripwireduper.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/**
 * Puts a farm's output straight into a container near its tripwire hook instead of spawning item entities. No entities means no lag,
 * and nothing to collect. The container is the closest chest (also trapped), barrel or hopper within {@code radius} blocks of the hook.
 */
public final class ChestSink {
    private static final int MISS_TICKS = 100;

    /** hook -> container it uses (positive cache, re-checked on every use). */
    private final Map<String, BlockPos> found = new HashMap<>();
    /** hook -> game time until which a failed search is not repeated. */
    private final Map<String, Long> missUntil = new HashMap<>();

    private static String key(Level level, BlockPos hook) {
        return level.dimension().identifier() + "|" + hook.asLong();
    }

    /** The container at pos (a double chest counts as one), or null. */
    static Container containerAt(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof ChestBlock cb) return ChestBlock.getContainer(cb, s, level, pos, true);
        if (!(s.getBlock() instanceof BarrelBlock) && !(s.getBlock() instanceof HopperBlock)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof Container c ? c : null;
    }

    /** The container this hook delivers to, or null when there is none within the radius. */
    public Container target(Level level, BlockPos hook, int radius) {
        String k = key(level, hook);
        BlockPos cached = found.get(k);
        if (cached != null) {
            Container c = containerAt(level, cached);
            if (c != null) return c;
            found.remove(k);
        }
        long now = level.getGameTime();
        Long until = missUntil.get(k);
        if (until != null && now < until) return null;
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(hook.offset(-radius, -radius, -radius), hook.offset(radius, radius, radius))) {
            if (p.equals(hook)) continue;
            double d = p.distSqr(hook);
            if (d >= bestDist) continue;
            if (containerAt(level, p) != null) {
                best = p.immutable();
                bestDist = d;
            }
        }
        if (best == null) {
            missUntil.put(k, now + MISS_TICKS);
            return null;
        }
        missUntil.remove(k);
        found.put(k, best);
        return containerAt(level, best);
    }

    /** Puts the stack into c. Returns how many items did not fit. */
    public static int insert(Container c, ItemStack stack) {
        int left = stack.getCount();
        int max = Math.min(stack.getMaxStackSize(), c.getMaxStackSize(stack));
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < c.getContainerSize() && left > 0; i++) {
                ItemStack cur = c.getItem(i);
                if (pass == 0 ? (cur.isEmpty() || !ItemStack.isSameItemSameComponents(cur, stack)) : !cur.isEmpty()) continue;
                if (!c.canPlaceItem(i, stack)) continue;
                int room = max - cur.getCount();
                if (room <= 0) continue;
                int t = Math.min(room, left);
                if (cur.isEmpty()) c.setItem(i, stack.copyWithCount(t));
                else cur.grow(t);
                left -= t;
            }
        }
        if (left != stack.getCount()) c.setChanged();
        return left;
    }

    public void forget() {
        found.clear();
        missUntil.clear();
    }

    /** Test helper. */
    public int knownCount() {
        return found.size();
    }

    static boolean isServer(Level level) {
        return level instanceof ServerLevel;
    }
}
