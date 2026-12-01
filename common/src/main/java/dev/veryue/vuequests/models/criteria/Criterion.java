package dev.veryue.vuequests.models.criteria;

import net.minecraft.network.chat.Component;

import java.util.function.Predicate;

public record Criterion<V>(CriteriaType<V> type, V value) {
    public <T> Predicate<T> compile(CriteriaTarget<T> domain) {
        return type.compiler().compile(domain, value);
    }

    public Component describe(CriteriaTarget<?> domain) {
        return type.label().apply(domain, value);
    }
}
