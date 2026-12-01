package dev.veryue.vuequests.models.criteria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.util.Optional;

public record DoubleRange(Optional<Double> min, Optional<Double> max, boolean minInclusive, boolean maxInclusive) {
    public static Codec<DoubleRange> codec(double lowerLimit, double upperLimit) {
        Codec<Double> number = Codec.doubleRange(lowerLimit, upperLimit);
        return RecordCodecBuilder.<DoubleRange>create(instance -> instance.group(
                number.optionalFieldOf("min").forGetter(DoubleRange::min),
                number.optionalFieldOf("max").forGetter(DoubleRange::max),
                Codec.BOOL.optionalFieldOf("min_inclusive", true).forGetter(DoubleRange::minInclusive),
                Codec.BOOL.optionalFieldOf("max_inclusive", true).forGetter(DoubleRange::maxInclusive)
        ).apply(instance, DoubleRange::new)).validate(range -> range.validate(lowerLimit, upperLimit));
    }

    DataResult<DoubleRange> validate(double lowerLimit, double upperLimit) {
        double low = min.orElse(lowerLimit);
        double high = max.orElse(upperLimit);
        if ((min.isEmpty() && max.isEmpty()) || !Double.isFinite(low) || !Double.isFinite(high)
                || low < lowerLimit || high > upperLimit || low > high ||
                (low == high && ((min.isPresent() && !minInclusive) || (max.isPresent() && !maxInclusive)))) {
            return DataResult.error(() -> "Expected a non-empty range between " + lowerLimit + " and " + upperLimit);
        }
        return DataResult.success(this);
    }

    public boolean contains(double value) {
        return (min.isEmpty() || (minInclusive ? value >= min.get() : value > min.get())) &&
                (max.isEmpty() || (maxInclusive ? value <= max.get() : value < max.get()));
    }

    public String format(String unit) {
        return describe(Component.literal("value"), unit).getString();
    }

    public Component describe(Component subject, String unit) {
        if (min.isPresent() && max.isPresent()) {
            return Component.literal(number(min.get()) + unit + (minInclusive ? " ≤ " : " < "))
                    .append(subject).append((maxInclusive ? " ≤ " : " < ") + number(max.get()) + unit);
        }
        if (min.isPresent()) {
            return subject.copy().append((minInclusive ? " ≥ " : " > ") + number(min.get()) + unit);
        }
        return subject.copy().append((maxInclusive ? " ≤ " : " < ") + number(max.orElseThrow()) + unit);
    }

    private static String number(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
