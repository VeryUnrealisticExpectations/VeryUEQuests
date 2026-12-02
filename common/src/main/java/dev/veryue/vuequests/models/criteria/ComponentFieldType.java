package dev.veryue.vuequests.models.criteria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public record ComponentFieldType<V>(Codec<V> codec, BiPredicate<V, V> equality, Optional<ComponentFieldRange<V>> range) {
    @SuppressWarnings("unchecked")
    public Predicate<V> compileEquality(V expected) {
        if (equality instanceof CompiledComponentEquality<?> compiler) {
            return ((CompiledComponentEquality<V>) compiler).compile(expected);
        }
        return actual -> equality.test(expected, actual);
    }

    public static <V> ComponentFieldType<V> value(Codec<V> codec) {
        return value(codec, Objects::deepEquals);
    }

    public static <V> ComponentFieldType<V> value(Codec<V> codec, BiPredicate<V, V> equality) {
        return new ComponentFieldType<>(codec, equality, Optional.empty());
    }

    public static <V extends Number> ComponentFieldType<V> number(Codec<V> codec) {
        return number(codec, -Double.MAX_VALUE, Double.MAX_VALUE);
    }

    public static <V extends Number> ComponentFieldType<V> number(Codec<V> codec, double min, double max) {
        return new ComponentFieldType<>(codec, Objects::equals,
                Optional.of(new ComponentFieldRange<>(Number::doubleValue, min, max)));
    }

    public static ComponentFieldType<Integer> integer(int min, int max) {
        Codec<Integer> codec = Codec.doubleRange(min, max).validate(value -> value == Math.rint(value)
                ? DataResult.success(value) : DataResult.error(() -> "Enter a whole number"))
                .xmap(Double::intValue, Integer::doubleValue);
        return new ComponentFieldType<>(codec, Objects::equals,
                Optional.of(new ComponentFieldRange<>(Number::doubleValue, min, max, true)));
    }
}
