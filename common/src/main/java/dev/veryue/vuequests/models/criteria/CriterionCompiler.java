package dev.veryue.vuequests.models.criteria;

import java.util.function.BiPredicate;

@FunctionalInterface
public interface CriterionCompiler<V> {
    <T> BiPredicate<T, CriteriaContext> compile(CriteriaTarget<T> domain, V value);
}
