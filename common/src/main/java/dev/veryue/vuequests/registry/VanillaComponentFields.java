package dev.veryue.vuequests.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.models.criteria.ComponentCondition;
import dev.veryue.vuequests.models.criteria.ComponentField;
import dev.veryue.vuequests.models.criteria.ComponentFieldType;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.UseRemainder;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class VanillaComponentFields {
    private static final ComponentFieldType<Integer> ENCHANTMENT_LEVEL = ComponentFieldType.integer(0, 255);

    public static void register() {
        registerDamage();
        registerFood();
        registerEnchantments(DataComponents.ENCHANTMENTS);
        registerEnchantments(DataComponents.STORED_ENCHANTMENTS);

        ComponentFieldType<Integer> integer = ComponentFieldType.number(Codec.INT);
        scalar(DataComponents.MAX_STACK_SIZE, "Stack size", ComponentFieldType.number(Codec.intRange(1, 99), 1, 99), 64);
        scalar(DataComponents.MAX_DAMAGE, "Maximum damage", integer, 250);
        scalar(DataComponents.REPAIR_COST, "Repair cost", integer, 0);
        scalar(DataComponents.RARITY, "Rarity", ComponentFieldType.value(Rarity.CODEC), Rarity.COMMON);
        scalar(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, "Enchantment glint", ComponentFieldType.value(Codec.BOOL), true);
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_MODEL_DATA, List.of("floats"),
                "Model numbers", ComponentFieldType.value(Codec.FLOAT.listOf()), List.of(0F), CustomModelData::floats));
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_MODEL_DATA, List.of("flags"),
                "Model flags", ComponentFieldType.value(Codec.BOOL.listOf()), List.of(false), CustomModelData::flags));
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_MODEL_DATA, List.of("strings"),
                "Model strings", ComponentFieldType.value(Codec.STRING.listOf()), List.of(""), CustomModelData::strings));
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_MODEL_DATA, List.of("colors"),
                "Model colors", ComponentFieldType.value(ExtraCodecs.RGB_COLOR_CODEC.listOf()), List.of(0), CustomModelData::colors));
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_MODEL_DATA, List.of(),
                "First model number", ComponentFieldType.number(Codec.FLOAT), 0F, value -> value.getFloat(0))
                .forExistingChecks());
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_DATA, List.of(),
                "Custom data", ComponentFieldType.value(CompoundTag.CODEC, VanillaComponentFields::sameCustomData),
                new CompoundTag(), CustomData::copyTag)
                .withDocumentation("Minecraft Wiki", URI.create("https://minecraft.wiki/w/Data_component_format#custom_data")));
    }

    private static <V> void scalar(DataComponentType<V> component, String label, ComponentFieldType<V> type, V example) {
        ComponentFields.register(ComponentField.of(component, List.of(), label, type, example, value -> value));
    }

    private static boolean sameCustomData(CompoundTag left, CompoundTag right) {
        Profiler.get().incrementCounter("vuequests.nbt_checks");
        return NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, left).equals(NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, right));
    }

    private static void registerDamage() {
        ComponentFields.register(ComponentField.of(DataComponents.DAMAGE, List.of("damage"), "Damage points",
                ComponentFieldType.number(Codec.INT), 0, value -> value));
        ComponentFields.register(new ComponentField<>(DataComponents.DAMAGE, List.of("remaining_percent"), "Remaining durability (%)",
                ComponentFieldType.number(Codec.doubleRange(0, 100), 0, 100), () -> 100d,
                (damage, stack) -> ComponentCondition.remainingDurability(stack)));
    }

    private static void registerFood() {
        ComponentFieldType<Float> decimal = ComponentFieldType.number(Codec.FLOAT);
        ComponentFields.register(ComponentField.of(DataComponents.FOOD, List.of("nutrition"), "Nutrition",
                ComponentFieldType.number(Codec.INT), 4, FoodProperties::nutrition));
        ComponentFields.register(ComponentField.of(DataComponents.FOOD, List.of("saturation"), "Saturation",
                decimal, 0.3F, FoodProperties::saturation));
        ComponentFields.register(ComponentField.of(DataComponents.FOOD, List.of("can_always_eat"), "Can always eat",
                ComponentFieldType.value(Codec.BOOL), false, FoodProperties::canAlwaysEat));
        ComponentFields.register(ComponentField.of(DataComponents.CONSUMABLE, List.of("consume_seconds"), "Consumption time (seconds)",
                decimal, 1.6F, Consumable::consumeSeconds));
        ComponentFields.register(ComponentField.of(DataComponents.CONSUMABLE, List.of("on_consume_effects"), "Consumption effects",
                ComponentFieldType.value(ConsumeEffect.CODEC.listOf()), List.of(), Consumable::onConsumeEffects));
        ComponentFields.register(ComponentField.of(DataComponents.USE_REMAINDER, List.of(), "Item left after use",
                ComponentFieldType.value(ItemStackTemplate.CODEC), new ItemStackTemplate(Items.BOWL), UseRemainder::convertInto));
    }

    private static void registerEnchantments(DataComponentType<ItemEnchantments> component) {
        ComponentFields.register(component, new RegistryComponentFields<>("levels", Registries.ENCHANTMENT,
                id -> ComponentField.of(component, List.of("levels", id.toString()), id.toString(), ENCHANTMENT_LEVEL,
                        1, enchantments -> enchantmentLevel(enchantments, id))));
        ComponentFields.register(ComponentField.of(component, List.of("levels"), "Enchantment levels",
                ComponentFieldType.value(Codec.unboundedMap(Identifier.CODEC, Codec.intRange(0, 255))),
                Map.of(Enchantments.SHARPNESS.identifier(), 1), VanillaComponentFields::enchantmentLevels).forExistingChecks());
        ComponentFields.register(new ComponentField<>(component, List.of("show_in_tooltip"), "Show in tooltip",
                ComponentFieldType.value(Codec.BOOL), () -> true,
                (enchantments, stack) -> Optional.of(stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).shows(component)))
                .forExistingChecks());
    }

    private static Integer enchantmentLevel(ItemEnchantments enchantments, Identifier id) {
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            if (enchantment.is(id)) {
                return enchantments.getLevel(enchantment);
            }
        }
        return null;
    }

    private static Map<Identifier, Integer> enchantmentLevels(ItemEnchantments enchantments) {
        Map<Identifier, Integer> levels = new HashMap<>();
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            ResourceKey<Enchantment> key = enchantment.unwrapKey().orElse(null);
            if (key == null) {
                return null;
            }
            levels.put(key.identifier(), enchantments.getLevel(enchantment));
        }
        return levels;
    }
}
