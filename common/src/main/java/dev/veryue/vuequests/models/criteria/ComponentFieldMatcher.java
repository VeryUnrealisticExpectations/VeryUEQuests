package dev.veryue.vuequests.models.criteria;

import net.minecraft.world.item.ItemStack;

import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Predicate;

public interface ComponentFieldMatcher<C, V> extends BiFunction<C, ItemStack, Optional<V>> {
    boolean matches(C component, ItemStack stack, Predicate<V> comparison, CriteriaContext context);
}
