package dev.veryue.vuequests.models.criteria;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;

import java.util.List;
import java.util.Optional;

public record ComponentFieldSpec(List<String> path, String label, JsonElement example,
                                 boolean supportsRange, Double min, Double max, boolean wholeNumbers, boolean editable,
                                 ComponentFieldDocumentation documentation) {
    public static <V> Optional<ComponentFieldSpec> describe(ComponentField<?, V> field, DynamicOps<JsonElement> ops) {
        Optional<ComponentFieldRange<V>> range = field.type().range();
        return field.type().codec().encodeStart(ops, field.example().get()).result()
                .map(example -> new ComponentFieldSpec(field.path(), field.label(), example, range.isPresent(),
                        range.map(ComponentFieldRange::min).filter(min -> min != -Double.MAX_VALUE).orElse(null),
                        range.map(ComponentFieldRange::max).filter(max -> max != Double.MAX_VALUE).orElse(null),
                        range.map(ComponentFieldRange::wholeNumbers).orElse(false), field.editable(), field.documentation().orElse(null)));
    }
}
