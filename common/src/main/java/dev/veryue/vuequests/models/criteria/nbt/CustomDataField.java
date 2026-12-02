package dev.veryue.vuequests.models.criteria.nbt;

import dev.veryue.vuequests.models.criteria.ComponentFieldMatcher;
import dev.veryue.vuequests.models.criteria.CompiledComponentEquality;
import dev.veryue.vuequests.models.criteria.CriteriaContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

public class CustomDataField implements ComponentFieldMatcher<CustomData, CompoundTag>, CompiledComponentEquality<CompoundTag> {
    private static final Function<CustomData, NbtValue> PREPARE = CustomDataField::prepare;

    @Override
    public Predicate<CompoundTag> compile(CompoundTag expected) {
        return new PreparedNbtPredicate(expected);
    }

    @Override
    public Optional<CompoundTag> apply(CustomData component, ItemStack stack) {
        return Optional.of(component.copyTag());
    }

    @Override
    public boolean matches(CustomData component, ItemStack stack, Predicate<CompoundTag> comparison, CriteriaContext context) {
        return comparison instanceof PreparedNbtPredicate prepared
                ? prepared.testPrepared(context.read(component, PREPARE)) : comparison.test(component.copyTag());
    }

    private static NbtValue prepare(CustomData component) {
        Profiler.get().incrementCounter("vuequests.custom_data_extractions");
        return (Object) component instanceof CustomDataView view
                ? view.vuequests$prepareCustomData() : NbtValue.prepare(component.copyTag());
    }
}
