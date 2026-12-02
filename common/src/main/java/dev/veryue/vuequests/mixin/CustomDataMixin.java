package dev.veryue.vuequests.mixin;

import dev.veryue.vuequests.models.criteria.nbt.CustomDataView;
import dev.veryue.vuequests.models.criteria.nbt.NbtValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(CustomData.class)
public abstract class CustomDataMixin implements CustomDataView {
    @Shadow @Final private CompoundTag tag;

    @Override
    public NbtValue vuequests$prepareCustomData() {
        return NbtValue.prepare(tag);
    }
}
