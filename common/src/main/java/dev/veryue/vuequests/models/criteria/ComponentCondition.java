package dev.veryue.vuequests.models.criteria;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.Optional;

public record ComponentCondition<C>(DataComponentType<C> component, Optional<C> expected,
                                    Optional<DoubleRange> range, Optional<DoubleRange> remainingPercent) {
    private static final Codec<DoubleRange> NUMBER_RANGE = DoubleRange.codec(-Double.MAX_VALUE, Double.MAX_VALUE);
    private static final Codec<DoubleRange> PERCENT_RANGE = DoubleRange.codec(0, 100);
    public static final Codec<ComponentCondition<?>> CODEC = DataComponentType.CODEC.dispatch(
            "component", ComponentCondition::component, ComponentCondition::forComponent);

    public ComponentCondition(DataComponentType<C> component, Optional<C> expected) {
        this(component, expected, Optional.empty(), Optional.empty());
    }

    private static <C> MapCodec<ComponentCondition<C>> forComponent(DataComponentType<C> component) {
        Codec<C> codec = component.codec() == null ? Codec.PASSTHROUGH.flatXmap(
                value -> DataResult.error(() -> "A transient component only supports presence checks"),
                value -> DataResult.error(() -> "A transient component only supports presence checks")) : component.codec();
        return RecordCodecBuilder.<ComponentCondition<C>>mapCodec(instance -> instance.group(
                codec.optionalFieldOf("equals").forGetter(ComponentCondition::expected),
                NUMBER_RANGE.optionalFieldOf("range").forGetter(ComponentCondition::range),
                PERCENT_RANGE.optionalFieldOf("remaining_percent").forGetter(ComponentCondition::remainingPercent)
        ).apply(instance, (expected, range, remaining) -> new ComponentCondition<>(component, expected, range, remaining)))
                .flatXmap(ComponentCondition::validate, ComponentCondition::validate);
    }

    private DataResult<ComponentCondition<C>> validate() {
        if ((expected.isPresent() && (range.isPresent() || remainingPercent.isPresent()))
                || (range.isPresent() && remainingPercent.isPresent())) {
            return DataResult.error(() -> "Select one component comparison");
        }
        if (range.isPresent() && component.isTransient()) {
            return DataResult.error(() -> "A transient component only supports presence checks");
        }
        if (remainingPercent.isPresent() && component != DataComponents.DAMAGE) {
            return DataResult.error(() -> "Remaining durability requires the minecraft:damage component");
        }
        return DataResult.success(this);
    }

    public boolean matches(ItemStack stack) {
        if (remainingPercent.isPresent()) {
            return matchesRemainingDurability(stack, remainingPercent.get());
        }
        C actual = stack.get(component);
        if (range.isPresent()) {
            return matchesNumber(actual, range.get());
        }
        return actual != null && (expected.isEmpty() || Objects.deepEquals(expected.get(), actual));
    }

    private boolean matchesNumber(C actual, DoubleRange bounds) {
        if (actual instanceof Number number) {
            return Double.isFinite(number.doubleValue()) && bounds.contains(number.doubleValue());
        }
        Codec<C> codec = component.codec();
        if (actual == null || codec == null) {
            return false;
        }
        try {
            Optional<JsonElement> encoded = codec.encodeStart(JsonOps.INSTANCE, actual).result();
            return encoded.orElse(null) instanceof JsonPrimitive number && number.isNumber()
                    && Double.isFinite(number.getAsDouble()) && bounds.contains(number.getAsDouble());
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static boolean matchesRemainingDurability(ItemStack stack, DoubleRange range) {
        int maximum = stack.getMaxDamage();
        return maximum > 0 && range.contains(100d * (maximum - stack.getDamageValue()) / maximum);
    }

    public Component describe() {
        String id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component).toString();
        if (remainingPercent.isPresent()) {
            return Component.translatable("screen.vuequests.criteria.durability", remainingPercent.get().format("%"));
        }
        if (range.isPresent()) {
            return Component.translatable("screen.vuequests.criteria.component_range", id, range.get().format(""));
        }
        if (expected.isEmpty()) {
            return Component.translatable("screen.vuequests.criteria.component_present", id);
        }
        C value = expected.get();
        return Component.translatable("screen.vuequests.criteria.component_equal", id,
                value instanceof Component text ? text : String.valueOf(value));
    }
}
