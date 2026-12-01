package dev.veryue.vuequests.models.criteria;

import com.mojang.serialization.DataResult;

import java.util.function.ToDoubleFunction;

public record ComponentFieldRange<V>(ToDoubleFunction<V> value, double min, double max, boolean wholeNumbers) {
    public ComponentFieldRange {
        if (!Double.isFinite(min) || !Double.isFinite(max) || min > max) {
            throw new IllegalArgumentException("Component field range must have finite, ordered bounds");
        }
    }

    public ComponentFieldRange(ToDoubleFunction<V> value, double min, double max) {
        this(value, min, max, false);
    }

    DataResult<DoubleRange> validate(DoubleRange bounds) {
        if (!wholeNumbers) {
            return bounds.validate(min, max);
        }
        if (bounds.min().filter(number -> number != Math.rint(number)).isPresent()
                || bounds.max().filter(number -> number != Math.rint(number)).isPresent()) {
            return DataResult.error(() -> "Use whole numbers for the range bounds");
        }
        double first = bounds.min().map(number -> bounds.minInclusive() ? number : number + 1).orElse(min);
        double last = bounds.max().map(number -> bounds.maxInclusive() ? number : number - 1).orElse(max);
        if (first > last) {
            return DataResult.error(() -> "The range must contain a whole number");
        }
        return bounds.validate(min, max);
    }

    boolean contains(V actual, DoubleRange bounds) {
        double number = value.applyAsDouble(actual);
        return allowed(number) && bounds.contains(number);
    }

    boolean accepts(V expected) {
        return allowed(value.applyAsDouble(expected));
    }

    private boolean allowed(double number) {
        return Double.isFinite(number) && number >= min && number <= max;
    }
}
