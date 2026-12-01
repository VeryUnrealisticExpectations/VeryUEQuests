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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_MODEL_DATA, List.of(),
                "Custom model data", integer, 0, CustomModelData::value));
        ComponentFields.register(ComponentField.of(DataComponents.CUSTOM_DATA, List.of(),
                "Custom data", ComponentFieldType.value(CompoundTag.CODEC, VanillaComponentFields::sameCustomData),
                new CompoundTag(), CustomData::copyTag)
                .withDocumentation("Minecraft Wiki", URI.create("https://minecraft.wiki/w/Data_component_format#custom_data")));
    }

    private static <V> void scalar(DataComponentType<V> component, String label, ComponentFieldType<V> type, V example) {
        ComponentFields.register(ComponentField.of(component, List.of(), label, type, example, value -> value));
    }

    private static boolean sameCustomData(CompoundTag left, CompoundTag right) {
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
        ComponentFields.register(ComponentField.of(DataComponents.FOOD, List.of("eat_seconds"), "Eating time (seconds)",
                decimal, 1.6F, FoodProperties::eatSeconds));
        ComponentFields.register(new ComponentField<>(DataComponents.FOOD, List.of("using_converts_to"), "Item left after eating",
                ComponentFieldType.value(ItemStack.CODEC, ItemStack::matches), () -> new ItemStack(Items.BOWL),
                (food, stack) -> food.usingConvertsTo()));
        ComponentFields.register(ComponentField.of(DataComponents.FOOD, List.of("effects"), "Effects",
                ComponentFieldType.value(FoodProperties.PossibleEffect.CODEC.listOf()), List.of(), FoodProperties::effects));
    }

    private static void registerEnchantments(DataComponentType<ItemEnchantments> component) {
        ComponentFields.register(component, new RegistryComponentFields<>("levels", Registries.ENCHANTMENT,
                id -> ComponentField.of(component, List.of("levels", id.toString()), id.toString(), ENCHANTMENT_LEVEL,
                        1, enchantments -> enchantmentLevel(enchantments, id))));
        ComponentFields.register(ComponentField.of(component, List.of("levels"), "Enchantment levels",
                ComponentFieldType.value(Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(0, 255))),
                Map.of(Enchantments.SHARPNESS.location(), 1), VanillaComponentFields::enchantmentLevels).forExistingChecks());
        ComponentFields.register(ComponentField.of(component, List.of("show_in_tooltip"), "Show in tooltip",
                ComponentFieldType.value(Codec.BOOL), true, enchantments -> enchantments.equals(enchantments.withTooltip(true)))
                .forExistingChecks());
    }

    private static Integer enchantmentLevel(ItemEnchantments enchantments, ResourceLocation id) {
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            if (enchantment.is(id)) {
                return enchantments.getLevel(enchantment);
            }
        }
        return null;
    }

    private static Map<ResourceLocation, Integer> enchantmentLevels(ItemEnchantments enchantments) {
        Map<ResourceLocation, Integer> levels = new HashMap<>();
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            ResourceKey<Enchantment> key = enchantment.unwrapKey().orElse(null);
            if (key == null) {
                return null;
            }
            levels.put(key.location(), enchantments.getLevel(enchantment));
        }
        return levels;
    }
}
