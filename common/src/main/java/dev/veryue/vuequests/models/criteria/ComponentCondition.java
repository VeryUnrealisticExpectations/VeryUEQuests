package dev.veryue.vuequests.models.criteria;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.vuequests.registry.ComponentFields;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiPredicate;

public record ComponentCondition<C>(DataComponentType<C> component, Optional<C> expected,
                                    Optional<DoubleRange> range, Optional<DoubleRange> remainingPercent,
                                    Optional<List<ComponentFieldCheck>> fields) {
    private static final Codec<DoubleRange> NUMBER_RANGE = DoubleRange.codec(-Double.MAX_VALUE, Double.MAX_VALUE);
    private static final Codec<DoubleRange> PERCENT_RANGE = DoubleRange.codec(0, 100);
    public static final Codec<ComponentCondition<?>> CODEC = DataComponentType.CODEC.dispatch(
            "component", ComponentCondition::component, ComponentCondition::forComponent);

    public ComponentCondition(DataComponentType<C> component, Optional<C> expected) {
        this(component, expected, Optional.empty(), Optional.empty());
    }

    public ComponentCondition(DataComponentType<C> component, Optional<C> expected,
                              Optional<DoubleRange> range, Optional<DoubleRange> remainingPercent) {
        this(component, expected, range, remainingPercent, Optional.empty());
    }

    private static <C> MapCodec<ComponentCondition<C>> forComponent(DataComponentType<C> component) {
        Codec<C> codec = component.codec() == null ? Codec.PASSTHROUGH.flatXmap(
                value -> DataResult.error(() -> "A transient component only supports presence checks"),
                value -> DataResult.error(() -> "A transient component only supports presence checks")) : component.codec();
        return RecordCodecBuilder.<ComponentCondition<C>>mapCodec(instance -> instance.group(
                codec.optionalFieldOf("equals").forGetter(ComponentCondition::expected),
                NUMBER_RANGE.optionalFieldOf("range").forGetter(ComponentCondition::range),
                PERCENT_RANGE.optionalFieldOf("remaining_percent").forGetter(ComponentCondition::remainingPercent),
                ComponentFieldCheck.CODEC.listOf().optionalFieldOf("fields").forGetter(ComponentCondition::fields)
        ).apply(instance, (expected, range, remaining, fields) -> new ComponentCondition<>(
                component, expected, range, remaining, fields)))
                .flatXmap(ComponentCondition::validate, ComponentCondition::validate);
    }

    private DataResult<ComponentCondition<C>> validate() {
        if (List.of(expected, range, remainingPercent, fields).stream().filter(Optional::isPresent).count() > 1) {
            return DataResult.error(() -> "Select one component comparison");
        }
        if (range.isPresent() && component.isTransient()) {
            return DataResult.error(() -> "A transient component only supports presence checks");
        }
        if (remainingPercent.isPresent() && component != DataComponents.DAMAGE) {
            return DataResult.error(() -> "Remaining durability requires the minecraft:damage component");
        }
        if (fields.isPresent()) {
            List<ComponentFieldCheck> checks = fields.get();
            if (checks.isEmpty() || checks.stream().map(ComponentFieldCheck::path).distinct().count() != checks.size()) {
                return DataResult.error(() -> "Choose at least one component field and check each field once");
            }
            return compileFields(checks).map(_ -> this);
        }
        return DataResult.success(this);
    }

    public boolean matches(ItemStack stack, CriteriaContext context) {
        return compile().test(stack, context);
    }

    public BiPredicate<ItemStack, CriteriaContext> compile() {
        return fields.map(checks -> compileFields(checks).getOrThrow()).orElse(this::matchesComponent);
    }

    private DataResult<BiPredicate<ItemStack, CriteriaContext>> compileFields(List<ComponentFieldCheck> checks) {
        List<BiPredicate<ItemStack, CriteriaContext>> matchers = new ArrayList<>();
        for (ComponentFieldCheck check : checks) {
            Optional<ComponentField<?, ?>> field = ComponentFields.get(component, check.path());
            if (field.isEmpty()) {
                return DataResult.error(() -> "No component field registered for "
                        + BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component) + " at " + check.path());
            }
            DataResult<BiPredicate<ItemStack, CriteriaContext>> matcher = field.get().compile(check);
            if (matcher.error().isPresent()) {
                return DataResult.error(() -> field.get().label() + ": " + matcher.error().orElseThrow().message());
            }
            matchers.add(matcher.getOrThrow());
        }
        return DataResult.success((stack, context) -> {
            for (BiPredicate<ItemStack, CriteriaContext> matcher : matchers) {
                if (!matcher.test(stack, context)) {
                    return false;
                }
            }
            return true;
        });
    }

    private boolean matchesComponent(ItemStack stack, CriteriaContext context) {
        if (remainingPercent.isPresent()) {
            return matchesRemainingDurability(stack, remainingPercent.get());
        }
        C actual = stack.get(component);
        if (actual == null) {
            return false;
        }
        if (range.isPresent()) {
            return matchesNumber(actual, range.get());
        }
        return expected.isEmpty() || Objects.deepEquals(expected.get(), actual);
    }

    private boolean matchesNumber(C actual, DoubleRange bounds) {
        if (actual instanceof Number number) {
            return Double.isFinite(number.doubleValue()) && bounds.contains(number.doubleValue());
        }
        Codec<C> codec = component.codec();
        if (codec == null) {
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
        return remainingDurability(stack).filter(range::contains).isPresent();
    }

    public static Optional<Double> remainingDurability(ItemStack stack) {
        int maximum = stack.getMaxDamage();
        return maximum > 0 ? Optional.of(100d * (maximum - stack.getDamageValue()) / maximum) : Optional.empty();
    }

    public Component describe() {
        String id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component).toString();
        if (remainingPercent.isPresent()) {
            return remainingPercent.get().describe(Component.translatable("screen.vuequests.criteria.durability_label"), "%");
        }
        if (range.isPresent()) {
            return range.get().describe(Component.literal(id), "");
        }
        if (fields.isPresent()) {
            MutableComponent details = Component.empty();
            for (ComponentFieldCheck check : fields.get()) {
                if (!details.getSiblings().isEmpty()) {
                    details.append(", ");
                }
                String label = ComponentFields.get(component, check.path()).map(ComponentField::label)
                        .orElseGet(() -> check.path().isEmpty() ? "value" : String.join(".", check.path()));
                details.append(check.describe(label));
            }
            return Component.translatable("screen.vuequests.criteria.component_range", id, details);
        }
        if (expected.isEmpty()) {
            return Component.translatable("screen.vuequests.criteria.component_present", id);
        }
        C value = expected.get();
        return Component.translatable("screen.vuequests.criteria.component_equal", id,
                value instanceof Component text ? text : String.valueOf(value));
    }
}
