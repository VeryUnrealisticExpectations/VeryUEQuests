package dev.veryue.vuequests.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.veryue.vuequests.VeryUEConstants;
import dev.veryue.vuequests.VeryUERegistries;
import dev.veryue.vuequests.models.criteria.ComponentCondition;
import dev.veryue.vuequests.models.criteria.CriteriaTarget;
import dev.veryue.vuequests.models.criteria.CriteriaType;
import dev.veryue.vuequests.models.criteria.Criterion;
import dev.veryue.vuequests.models.criteria.CriterionCompiler;
import dev.veryue.vuequests.models.criteria.DoubleRange;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

public class CriteriaTypes {
    private static final Codec<String> NAMESPACE = Codec.STRING.validate(value ->
            !value.isEmpty() && ResourceLocation.tryBuild(value, "value") != null ? DataResult.success(value)
                    : DataResult.error(() -> "Invalid namespace " + value));
    private static final Codec<ResourceLocation> TAG = Codec.STRING.comapFlatMap(value ->
            ResourceLocation.read(value.startsWith("#") ? value.substring(1) : value), id -> "#" + id);
    private static final Codec<DoubleRange> DURABILITY_RANGE = DoubleRange.codec(0, 100);

    public static final CriteriaType<ResourceLocation> EXACT = register("exact", new CriteriaType<>(target -> true, false,
            children -> ResourceLocation.CODEC, CriteriaTypes::exact, (domain, value) -> domain.name().apply(value)));
    public static final CriteriaType<String> MOD_NAMESPACE = register("namespace", new CriteriaType<>(target -> true, false,
            children -> NAMESPACE, CriteriaTypes::namespace,
            (domain, value) -> Component.translatable("screen.vuequests.criteria.namespace", value)));
    public static final CriteriaType<ResourceLocation> REGISTRY_TAG = register("tag", new CriteriaType<>(target -> target.tag() != null, false,
            children -> TAG, CriteriaTypes::tag, (domain, value) -> Component.literal("#" + value)));
    public static final CriteriaType<ComponentCondition<?>> DATA_COMPONENT = register("data_component", new CriteriaType<>(CriteriaTypes::hasItemStack, false,
            children -> ComponentCondition.CODEC, CriteriaTypes::component, (domain, value) -> value.describe()));
    public static final CriteriaType<DoubleRange> DURABILITY = register("durability", new CriteriaType<>(CriteriaTypes::hasItemStack, false,
            children -> DURABILITY_RANGE, CriteriaTypes::durability,
            (target, value) -> Component.translatable("screen.vuequests.criteria.durability", value.format("%"))));
    public static final CriteriaType<ResourceLocation> ENCHANTMENT_TAG = register("enchantment_tag", new CriteriaType<>(CriteriaTypes::hasItemStack, false,
            children -> TAG, CriteriaTypes::enchantmentTag,
            (domain, value) -> Component.translatable("screen.vuequests.criteria.enchantment_tag", "#" + value)));

    public static final CriteriaType<List<Criterion<?>>> AND = group("and", CriteriaTypes::and);
    public static final CriteriaType<List<Criterion<?>>> OR = group("or", CriteriaTypes::or);
    public static final CriteriaType<List<Criterion<?>>> NOT = group("not", CriteriaTypes::not);

    public static <V> CriteriaType<V> register(ResourceLocation id, CriteriaType<V> type) {
        VeryUERegistries.register(VeryUERegistries.CRITERIA_TYPES, id, type);
        return type;
    }

    private static <V> CriteriaType<V> register(String id, CriteriaType<V> type) {
        return register(ResourceLocation.fromNamespaceAndPath(VeryUEConstants.MOD_ID, id), type);
    }

    private static CriteriaType<List<Criterion<?>>> group(String name, CriterionCompiler<List<Criterion<?>>> compiler) {
        return register(name, new CriteriaType<>(target -> true, true,
                children -> children.listOf().validate(list -> list.isEmpty()
                        ? DataResult.error(() -> name + " requires at least one child criterion") : DataResult.success(list)),
                compiler, (domain, values) -> {
                    MutableComponent text = Component.empty();
                    for (int index = 0; index < values.size(); index++) {
                        if (index > 0) {
                            text.append(", ");
                        }
                        text.append(values.get(index).describe(domain));
                    }
                    return Component.translatable("screen.vuequests.criteria." + name, text);
                }));
    }

    private static <T> Predicate<T> exact(CriteriaTarget<T> domain, ResourceLocation expected) {
        Function<T, ResourceLocation> id = domain.id();
        return value -> expected.equals(id.apply(value));
    }

    private static <T> Predicate<T> namespace(CriteriaTarget<T> domain, String expected) {
        Function<T, ResourceLocation> id = domain.id();
        return value -> {
            ResourceLocation candidate = id.apply(value);
            return candidate != null && expected.equals(candidate.getNamespace());
        };
    }

    private static <T> Predicate<T> tag(CriteriaTarget<T> domain, ResourceLocation expected) {
        return domain.tag().apply(expected);
    }

    private static <T> Predicate<T> component(CriteriaTarget<T> domain, ComponentCondition<?> expected) {
        Function<T, ItemStack> stack = domain.stack();
        return value -> expected.matches(stack.apply(value));
    }

    private static boolean hasItemStack(CriteriaTarget<?> target) {
        return target.stack() != null;
    }

    private static <T> Predicate<T> durability(CriteriaTarget<T> domain, DoubleRange expected) {
        Function<T, ItemStack> stack = domain.stack();
        return value -> {
            ItemStack candidate = stack.apply(value);
            int maximum = candidate.getMaxDamage();
            return maximum > 0 && expected.contains(100d * (maximum - candidate.getDamageValue()) / maximum);
        };
    }

    private static <T> Predicate<T> enchantmentTag(CriteriaTarget<T> domain, ResourceLocation expected) {
        TagKey<Enchantment> tag = TagKey.create(Registries.ENCHANTMENT, expected);
        Function<T, ItemStack> stack = domain.stack();
        return value -> {
            ItemStack candidate = stack.apply(value);
            return hasEnchantment(candidate, DataComponents.ENCHANTMENTS, tag)
                    || hasEnchantment(candidate, DataComponents.STORED_ENCHANTMENTS, tag);
        };
    }

    private static boolean hasEnchantment(ItemStack stack, DataComponentType<ItemEnchantments> type, TagKey<Enchantment> tag) {
        ItemEnchantments enchantments = stack.get(type);
        if (enchantments != null) {
            for (Holder<Enchantment> enchantment : enchantments.keySet()) {
                if (enchantment.is(tag)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static <T> Predicate<T> and(CriteriaTarget<T> domain, List<Criterion<?>> values) {
        return matchGroup(domain, values, true);
    }

    private static <T> Predicate<T> or(CriteriaTarget<T> domain, List<Criterion<?>> values) {
        return matchGroup(domain, values, false);
    }

    private static <T> Predicate<T> matchGroup(CriteriaTarget<T> domain, List<Criterion<?>> values, boolean matchAll) {
        List<Predicate<T>> matchers = values.stream().map(value -> value.compile(domain)).toList();
        return value -> {
            for (Predicate<T> matcher : matchers) {
                if (matcher.test(value) != matchAll) {
                    return !matchAll;
                }
            }
            return matchAll;
        };
    }

    private static <T> Predicate<T> not(CriteriaTarget<T> domain, List<Criterion<?>> values) {
        return or(domain, values).negate();
    }

    public static void init() {}
}
