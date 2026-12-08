package dev.lumenmc.tripwireduper.mixin;

import dev.lumenmc.tripwireduper.LumenTripwireDuper;
import dev.lumenmc.tripwireduper.config.ConfigManager;
import dev.lumenmc.tripwireduper.logic.TripwireStructureValidator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TripWireHookBlock.class)
public class TripwireHookMixin {
	/** Lets a hook in a duper structure survive without a sturdy support block. */
	@Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true)
	private void lumentripwireduper$canSurvive(BlockState state, LevelReader level, BlockPos pos,
			CallbackInfoReturnable<Boolean> cir) {
		if (!(level instanceof Level realLevel) || !ConfigManager.get().config().enabled) {
			return;
		}
		Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
		var structure = TripwireStructureValidator.pair(realLevel, pos, facing,
			ConfigManager.get().config().maxTripwireLength);
		if (structure != null && TripwireStructureValidator.isValid(realLevel, structure)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "calculateState", at = @At("RETURN"))
	private static void lumentripwireduper$afterCalculateState(Level level, BlockPos pos, BlockState hookState,
			boolean beingRemoved, boolean flag, int i, BlockState blockState, CallbackInfo ci) {
		if (level.isClientSide()) {
			return;
		}
		BlockState current = level.getBlockState(pos);
		if (!current.is(Blocks.TRIPWIRE_HOOK)) {
			return;
		}
		LumenTripwireDuper.ENGINE.onHookUpdate(level, pos,
			current.getValue(BlockStateProperties.HORIZONTAL_FACING),
			current.getValue(BlockStateProperties.POWERED));
	}
}
