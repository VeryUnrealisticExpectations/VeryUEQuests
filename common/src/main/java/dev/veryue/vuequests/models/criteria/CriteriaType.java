package dev.veryue.vuequests.models.criteria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.veryue.vuequests.registry.CriteriaTypes;
import net.minecraft.network.chat.Component;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

public record CriteriaType<V>(Predicate<CriteriaTarget<?>> accepts, boolean composite,
                              Function<Codec<Criterion<?>>, Codec<V>> valueCodec, CriterionCompiler<V> compiler,
                              BiFunction<CriteriaTarget<?>, V, Component> label) {
    public boolean supports(CriteriaTarget<?> target) {
        return (!target.exactOnly() || this == CriteriaTypes.EXACT) && accepts.test(target);
    }

    public MapCodec<Criterion<V>> codec(Codec<Criterion<?>> children) {
        return valueCodec.apply(children).fieldOf("value")
                .xmap(value -> new Criterion<>(this, value), Criterion::value);
    }
}
