package dev.veryue.vuequests.models.criteria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.Optional;

public record ComponentCondition<C>(DataComponentType<C> component, Optional<C> expected) {
    public static final Codec<ComponentCondition<?>> CODEC = DataComponentType.CODEC.dispatch(
            "component", ComponentCondition::component, ComponentCondition::forComponent);

    private static <C> MapCodec<ComponentCondition<C>> forComponent(DataComponentType<C> component) {
        Codec<C> codec = component.codec();
        if (codec == null) {
            return Codec.PASSTHROUGH.optionalFieldOf("equals").flatXmap(
                    value -> value.isPresent()
                            ? DataResult.error(() -> "A transient component only supports presence checks")
                            : DataResult.success(new ComponentCondition<>(component, Optional.empty())),
                    condition -> condition.expected().isPresent()
                            ? DataResult.error(() -> "A transient component only supports presence checks")
                            : DataResult.success(Optional.empty()));
        }
        return codec.optionalFieldOf("equals").xmap(value -> new ComponentCondition<>(component, value), ComponentCondition::expected);
    }

    public boolean matches(ItemStack stack) {
        C actual = stack.get(component);
        return actual != null && (expected.isEmpty() || Objects.deepEquals(expected.get(), actual));
    }

    public Component describe() {
        String id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component).toString();
        if (expected.isEmpty()) {
            return Component.translatable("screen.vuequests.criteria.component_present", id);
        }
        C value = expected.get();
        return Component.translatable("screen.vuequests.criteria.component_equal", id,
                value instanceof Component text ? text : String.valueOf(value));
    }
}
