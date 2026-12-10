package dev.lumenmc.tripwireduper;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.tripwireduper.config.DuperConfig;
import dev.lumenmc.tripwireduper.logic.FarmGate;
import dev.lumenmc.tripwireduper.logic.FarmGate.Result;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class FarmGateTest {
    private static DuperConfig cfg() {
        DuperConfig c = new DuperConfig();
        c.sanitize();
        return c;
    }

    @Test
    void defaultsDoNotLimitFarms() {
        DuperConfig c = cfg();
        assertEquals(Result.OK, FarmGate.decide(c, false, false, 999, 999, true));
        assertTrue(c.tickMode, "one output per second by default");
        assertEquals(1, c.tickBatch);
        assertEquals(20, c.tickIntervalTicks);
    }

    @Test
    void aPlayerMustBeNearWhenTheRadiusIsSet() {
        DuperConfig c = cfg();
        c.activationRadius = 64;
        assertEquals(Result.NO_PLAYER, FarmGate.decide(c, false, true, 0, 0, false));
        assertEquals(Result.OK, FarmGate.decide(c, true, true, 0, 0, false));
    }

    @Test
    void limitsRefuseOnlyNewFarmsNotTheActiveOnes() {
        DuperConfig c = cfg();
        c.maxActiveFarms = 32;
        c.maxActiveFarmsPerLevel = 16;
        assertEquals(Result.LIMIT_GLOBAL, FarmGate.decide(c, true, false, 32, 3, false));
        assertEquals(Result.LIMIT_LEVEL, FarmGate.decide(c, true, false, 20, 16, false));
        assertEquals(Result.OK, FarmGate.decide(c, true, false, 31, 15, false));
        assertEquals(Result.OK, FarmGate.decide(c, true, true, 32, 16, false), "a farm that is already active keeps working");
    }

    @Test
    void overlapIsOnlyRefusedWhenEnabled() {
        DuperConfig c = cfg();
        assertEquals(Result.OK, FarmGate.decide(c, true, false, 0, 0, true));
        c.blockOverlappingFarms = true;
        assertEquals(Result.OVERLAP, FarmGate.decide(c, true, false, 0, 0, true));
    }

    @Test
    void tripwireLinesThatShareABlockTouch() {
        // line along x at z=0 from x=0..6
        BlockPos a = new BlockPos(0, 64, 0), b = new BlockPos(6, 64, 0);
        assertTrue(FarmGate.linesTouch(a, b, new BlockPos(3, 64, -3), new BlockPos(3, 64, 3)), "a line crossing it");
        assertTrue(FarmGate.linesTouch(a, b, new BlockPos(4, 64, 0), new BlockPos(10, 64, 0)), "overlapping on the same line");
        assertTrue(FarmGate.linesTouch(a, b, new BlockPos(6, 64, 0), new BlockPos(6, 64, 5)), "meeting at an end");
        assertFalse(FarmGate.linesTouch(a, b, new BlockPos(7, 64, 0), new BlockPos(12, 64, 0)), "same line, a gap");
        assertFalse(FarmGate.linesTouch(a, b, new BlockPos(0, 64, 1), new BlockPos(6, 64, 1)), "side by side");
        assertFalse(FarmGate.linesTouch(a, b, new BlockPos(3, 65, -3), new BlockPos(3, 65, 3)), "another height");
    }

    @Test
    void sanitizeClampsTheNewOptions() {
        DuperConfig c = new DuperConfig();
        c.activationRadius = -5;
        c.maxActiveFarms = -1;
        c.tickIntervalTicks = 0;
        c.tickBatch = 5000;
        c.activeWindowTicks = 1;
        c.sanitize();
        assertEquals(0, c.activationRadius);
        assertEquals(0, c.maxActiveFarms);
        assertEquals(1, c.tickIntervalTicks);
        assertEquals(64, c.tickBatch);
        assertEquals(20, c.activeWindowTicks);
    }
}
