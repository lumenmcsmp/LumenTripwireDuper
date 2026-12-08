package dev.lumenmc.tripwireduper.mixin;

import dev.lumenmc.tripwireduper.LumenTripwireDuper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TripWireBlock.class)
public class TripwireBlockMixin {
	@Inject(method = "entityInside", at = @At("HEAD"))
	private void lumentripwireduper$minecartInside(BlockState state, Level level, BlockPos pos, Entity entity,
			InsideBlockEffectApplier effectApplier, boolean bl, CallbackInfo ci) {
		if (entity instanceof AbstractMinecart && !level.isClientSide()) {
			LumenTripwireDuper.ENGINE.onMinecartInTripwire(level, pos);
		}
	}
}
