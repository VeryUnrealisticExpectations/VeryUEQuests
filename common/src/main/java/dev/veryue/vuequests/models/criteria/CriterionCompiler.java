package dev.veryue.vuequests.models.criteria;

import java.util.function.Predicate;

@FunctionalInterface
public interface CriterionCompiler<V> {
    <T> Predicate<T> compile(CriteriaTarget<T> domain, V value);
}
