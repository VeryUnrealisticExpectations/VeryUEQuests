package dev.veryue.vuequests.models.criteria;

import java.util.function.BiPredicate;
import java.util.function.Predicate;

public interface CompiledComponentEquality<V> extends BiPredicate<V, V> {
    Predicate<V> compile(V expected);

    @Override
    default boolean test(V expected, V actual) {
        return compile(expected).test(actual);
    }
}
