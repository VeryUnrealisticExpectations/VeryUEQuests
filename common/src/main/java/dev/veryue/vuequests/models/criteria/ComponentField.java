package dev.veryue.vuequests.models.criteria;

import com.mojang.serialization.DataResult;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

public record ComponentField<C, V>(DataComponentType<C> component, List<String> path, String label,
                                    ComponentFieldType<V> type, Supplier<V> example,
                                    BiFunction<C, ItemStack, Optional<V>> getter,
                                    Optional<ComponentFieldDocumentation> documentation, boolean editable) {
    public ComponentField {
        if (!ComponentFieldCheck.validPath(path) || label.isBlank()) {
            throw new IllegalArgumentException("A component field requires a valid path and label");
        }
        Objects.requireNonNull(component);
        Objects.requireNonNull(type);
        Objects.requireNonNull(example);
        Objects.requireNonNull(getter);
        Objects.requireNonNull(documentation);
    }

    public ComponentField(DataComponentType<C> component, List<String> path, String label, ComponentFieldType<V> type,
                          Supplier<V> example, BiFunction<C, ItemStack, Optional<V>> getter) {
        this(component, path, label, type, example, getter, Optional.empty(), true);
    }

    public ComponentField(DataComponentType<C> component, List<String> path, String label, ComponentFieldType<V> type,
                          Supplier<V> example, BiFunction<C, ItemStack, Optional<V>> getter,
                          Optional<ComponentFieldDocumentation> documentation) {
        this(component, path, label, type, example, getter, documentation, true);
    }

    public static <C, V> ComponentField<C, V> of(DataComponentType<C> component, List<String> path, String label,
                                                 ComponentFieldType<V> type, V example, Function<C, V> getter) {
        Objects.requireNonNull(example);
        return new ComponentField<>(component, path, label, type, () -> example,
                (value, stack) -> Optional.ofNullable(getter.apply(value)));
    }

    public ComponentField<C, V> withDocumentation(String linkLabel, URI url) {
        return new ComponentField<>(component, path, label, type, example, getter,
                Optional.of(new ComponentFieldDocumentation(linkLabel, url)), editable);
    }

    public ComponentField<C, V> forExistingChecks() {
        return new ComponentField<>(component, path, label, type, example, getter, documentation, false);
    }

    DataResult<BiPredicate<ItemStack, CriteriaContext>> compile(ComponentFieldCheck check) {
        if (check.range().isPresent()) {
            return type.range().map(range -> range.validate(check.range().get())
                            .map(bounds -> match(value -> range.contains(value, bounds))))
                    .orElseGet(() -> DataResult.error(() -> label + " does not support numeric ranges"));
        }
        return type.codec().parse(check.expected().orElseThrow())
                .flatMap(expected -> type.range().filter(range -> !range.accepts(expected)).isPresent()
                        ? DataResult.error(() -> "Value lies outside the component field bounds") : DataResult.success(expected))
                .map(expected -> match(type.compileEquality(expected)));
    }

    @SuppressWarnings("unchecked")
    private BiPredicate<ItemStack, CriteriaContext> match(Predicate<V> comparison) {
        if (getter instanceof ComponentFieldMatcher<?, ?> matcher) {
            ComponentFieldMatcher<C, V> specialized = (ComponentFieldMatcher<C, V>) matcher;
            return (stack, context) -> {
                C value = stack.get(component);
                return value != null && specialized.matches(value, stack, comparison, context);
            };
        }
        return (stack, context) -> {
            C value = stack.get(component);
            return value != null && getter.apply(value, stack).filter(comparison).isPresent();
        };
    }
}
