package dev.lumenmc.tripwireduper.mixin;

import dev.lumenmc.tripwireduper.LumenTripwireDuper;
import dev.lumenmc.tripwireduper.logic.TripwireStructureValidator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelMixin {
	@Shadow
	public abstract BlockState getBlockState(BlockPos pos);

	/**
	 * Runs on every setBlock, so the cheapest test goes first: the new state must itself be a door-like block
	 * (a plain property check on an object we already have) before the old state is even looked up.
	 */
	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
		at = @At("HEAD"))
	private void lumentripwireduper$trackDoorToggle(BlockPos pos, BlockState state, int flags, int maxUpdateDepth,
			CallbackInfoReturnable<Boolean> cir) {
		if (!TripwireStructureValidator.isDoorLike(state)) {
			return;
		}
		Level level = (Level) (Object) this;
		if (level.isClientSide()) {
			return;
		}
		BlockState old = this.getBlockState(pos);
		if (old.getBlock() == state.getBlock()
			&& old.getValue(BlockStateProperties.OPEN) != state.getValue(BlockStateProperties.OPEN)) {
			LumenTripwireDuper.TRACKER.recordDoorToggle(level, pos, level.getGameTime());
		}
	}
}
