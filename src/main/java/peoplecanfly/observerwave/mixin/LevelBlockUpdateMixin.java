package peoplecanfly.observerwave.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import peoplecanfly.observerwave.ObserverWaveClient;
import peoplecanfly.observerwave.client.SpectrumService;

/**
 * Observes every accepted block-state change on the client. Server block updates reach
 * {@code ClientLevel.setServerVerifiedBlockState}, which calls {@code Level.setBlock} directly,
 * so hooking {@code ClientLevel.setBlock} would miss them.
 */
@Mixin(Level.class)
public abstract class LevelBlockUpdateMixin {

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("RETURN"))
    private void observerwave$afterSetBlock(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                            CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValue()) {
            return;
        }
        Level level = (Level) (Object) this;
        if (!level.isClientSide()) {
            return;
        }
        SpectrumService service = ObserverWaveClient.service();
        if (service != null) {
            service.onBlockStateChanged(level, pos, state);
        }
    }
}
