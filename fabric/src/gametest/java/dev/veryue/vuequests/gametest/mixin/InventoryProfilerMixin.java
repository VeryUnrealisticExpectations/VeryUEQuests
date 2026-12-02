package dev.veryue.vuequests.gametest.mixin;

import dev.veryue.vuequests.gametest.InventoryProfiler;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Profiler.class)
public class InventoryProfilerMixin {
    @Inject(method = "get", at = @At("RETURN"), cancellable = true)
    private static void attachInventoryCollector(CallbackInfoReturnable<ProfilerFiller> callback) {
        callback.setReturnValue(InventoryProfiler.attach(callback.getReturnValue()));
    }
}
