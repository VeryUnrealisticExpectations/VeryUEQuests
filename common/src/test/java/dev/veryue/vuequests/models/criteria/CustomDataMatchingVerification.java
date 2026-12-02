package dev.veryue.vuequests.models.criteria;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.models.ObjectiveContext;
import dev.veryue.vuequests.models.criteria.nbt.CustomDataField;
import dev.veryue.vuequests.models.criteria.nbt.NbtValue;
import dev.veryue.vuequests.models.criteria.nbt.PreparedNbtPredicate;
import dev.veryue.vuequests.registry.CriteriaTypes;
import dev.veryue.vuequests.testfixture.InventoryCriteriaFixture;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.EndTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

public class CustomDataMatchingVerification {
    private static int checks;

    public static int verify(HolderLookup.Provider registries) {
        checks = 0;
        verifyEqualityOracle();
        verifyPreparedExpected();
        verifyContext(registries);
        verifyContextPropagation();
        verifyLegacyEquality();
        verifyExtensionEquality();
        return checks;
    }

    static void verifyEqualityOracle() {
        ListTag numericList = new ListTag();
        numericList.add(IntTag.valueOf(1));
        numericList.add(DoubleTag.valueOf(2));
        CompoundTag nested = new CompoundTag();
        nested.putString("text", "value");
        nested.putInt("number", 1);
        List<Tag> values = List.of(
                ByteTag.valueOf((byte) 1), ShortTag.valueOf((short) 1), IntTag.valueOf(1), LongTag.valueOf(1),
                FloatTag.valueOf(1), DoubleTag.valueOf(1), IntTag.valueOf(0), DoubleTag.valueOf(-0d),
                LongTag.valueOf(9007199254740992L), LongTag.valueOf(9007199254740993L), DoubleTag.valueOf(9007199254740992d),
                LongTag.valueOf(Long.MIN_VALUE), LongTag.valueOf(Long.MAX_VALUE),
                FloatTag.valueOf(Float.NaN), DoubleTag.valueOf(Double.NaN), DoubleTag.valueOf(Double.POSITIVE_INFINITY),
                DoubleTag.valueOf(Double.NEGATIVE_INFINITY), StringTag.valueOf("1"), StringTag.valueOf(""),
                new ByteArrayTag(new byte[]{1, 2}), new IntArrayTag(new int[]{1, 2}), new LongArrayTag(new long[]{1, 2}),
                numericList, new IntArrayTag(new int[]{2, 1}), new ByteArrayTag(new byte[0]),
                new IntArrayTag(new int[0]), new LongArrayTag(new long[0]), new ListTag(),
                nested, new CompoundTag(), EndTag.INSTANCE);
        for (Tag left : values) {
            CompoundTag expected = wrap(left);
            Predicate<CompoundTag> matcher = new CustomDataField().compile(expected);
            for (Tag right : values) {
                CompoundTag actual = wrap(right);
                boolean oracle = NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, expected)
                        .equals(NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, actual));
                check(matcher.test(actual) == oracle, "Native equality matches the former JSON comparison");
            }
        }
        CompoundTag reversed = new CompoundTag();
        reversed.putDouble("number", 1);
        reversed.putString("text", "value");
        check(new PreparedNbtPredicate(nested).test(reversed), "Compound key order and numeric representations");
        reversed.putBoolean("extra", true);
        check(!new PreparedNbtPredicate(nested).test(reversed), "Extra compound keys reject equality");
    }

    static CompoundTag wrap(Tag value) {
        CompoundTag tag = new CompoundTag();
        tag.put("value", value);
        return tag;
    }

    static void verifyPreparedExpected() {
        CompoundTag expected = wrap(IntTag.valueOf(1));
        Predicate<CompoundTag> matcher = new CustomDataField().compile(expected);
        expected.putInt("value", 2);
        check(matcher.test(wrap(DoubleTag.valueOf(1))), "Expected values prepare once at compilation");
        check(!matcher.test(expected), "Later expected-tag mutation does not change the compiled matcher");
    }

    static void verifyContext(HolderLookup.Provider registries) {
        ItemStack stack = InventoryCriteriaFixture.stack(1024, 1, false);
        CustomData component = stack.get(DataComponents.CUSTOM_DATA);
        Criteria<ItemStack> shared = InventoryCriteriaFixture.heavy(registries, 1024);
        Criteria<ItemStack> distinct = InventoryCriteriaFixture.heavy(registries, 1024);
        Function<CustomData, NbtValue> prepare = value -> NbtValue.prepare(value.copyTag());
        ObjectiveContext first = ObjectiveContext.createContext(null)
                .withParameter(ObjectiveContext.INTERACTION, UUID.randomUUID()).build();
        CriteriaContext evaluation = first.matching();
        NbtValue outer = evaluation.read(component, prepare);
        check(outer == evaluation.read(component, prepare), "Extraction reused within one refresh");
        check(shared.meetsCriteria(stack, evaluation) && distinct.meetsCriteria(stack, evaluation), "Shared extraction serves distinct criteria");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(1024, false, true)));
        check(!shared.meetsCriteria(stack, evaluation), "Component replacement invalidates extraction without changing item ID");
        stack.set(DataComponents.CUSTOM_DATA, component);
        check(shared.meetsCriteria(stack, evaluation), "Restoring the immutable component retains its correct value");
        CustomData equalComponent = CustomData.of(component.copyTag());
        check(outer != evaluation.read(equalComponent, prepare), "Cache keys use component identity rather than deep hashing");
        ObjectiveContext nested = ObjectiveContext.createContext(null).build();
        check(outer != nested.matching().read(component, prepare), "Nested dispatches have separate extraction caches");
        check(outer == evaluation.read(component, prepare), "Nested dispatches leave the enclosing context intact");
        check(first.matching() == evaluation, "Objectives in one refresh share the supplied matching state");
        CompoundTag detached = new CustomDataField().apply(component, stack).orElseThrow();
        detached.putString("version", "changed externally");
        check(shared.meetsCriteria(stack, evaluation), "The public field getter remains a defensive copy");
        check(outer != ObjectiveContext.createContext(null).build().matching().read(component, prepare), "New refresh contexts have independent caches");
        check(CriteriaContext.UNCACHED.read(component, prepare) != CriteriaContext.UNCACHED.read(component, prepare), "Uncached matching retains no data");
        Function<CustomData, String> text = CustomData::toString;
        check(evaluation.read(component, text).equals(component.toString()), "Different typed extractors have independent entries");
        try {
            evaluation.read(component, value -> {
                throw new IllegalStateException("expected fixture failure");
            });
        } catch (IllegalStateException expected) {
            check(expected.getMessage().equals("expected fixture failure"), "Predicate failure is preserved");
        }
        check(outer != ObjectiveContext.createContext(null).build().matching().read(component, prepare), "Failed refreshes do not leak into a new context");
        JsonObject changedDefinition = InventoryCriteriaFixture.customData(1024);
        changedDefinition.getAsJsonObject("value").getAsJsonArray("fields").get(0).getAsJsonObject()
                .add("equals", NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, InventoryCriteriaFixture.payload(1024, false, true)));
        Criteria<ItemStack> reloaded = InventoryCriteriaFixture.decode(registries, changedDefinition);
        check(shared.meetsCriteria(stack, evaluation) && !reloaded.meetsCriteria(stack, evaluation), "Reloaded criteria compile their own expected value");
        stack.remove(DataComponents.CUSTOM_DATA);
        check(!shared.meetsCriteria(stack, evaluation), "Missing components remain nonmatching");
    }

    static void verifyContextPropagation() {
        CriteriaContext context = new CriteriaContext();
        var type = new CriteriaType<CriteriaContext>(_ -> true, false, _ -> Codec.BOOL.xmap(_ -> context, _ -> true),
                CustomDataMatchingVerification::requiresContext, (_, _) -> Component.empty());
        Criterion<?> child = new Criterion<>(type, context);
        Criterion<?> inverted = new Criterion<>(CriteriaTypes.NOT, List.of(child));
        Criteria<ItemStack> criteria = new Criteria<>(CriteriaTarget.ITEM, new Criterion<>(CriteriaTypes.AND, List.of(
                new Criterion<>(CriteriaTypes.OR, List.of(child)), new Criterion<>(CriteriaTypes.NOT, List.of(inverted)))));
        ItemStack stack = new ItemStack(Items.DIAMOND);
        check(criteria.meetsCriteria(stack, context), "Nested AND, OR and NOT forward the same explicit context");
        check(!criteria.meetsCriteria(stack, new CriteriaContext()), "Compiled matchers do not capture a previous evaluation context");
    }

    static <T> BiPredicate<T, CriteriaContext> requiresContext(CriteriaTarget<T> target, CriteriaContext expected) {
        return (value, context) -> context == expected;
    }

    static void verifyLegacyEquality() {
        CompoundTag expected = wrap(IntTag.valueOf(1));
        var condition = new ComponentCondition<>(DataComponents.CUSTOM_DATA, Optional.of(CustomData.of(expected)));
        BiPredicate<ItemStack, CriteriaContext> matcher = condition.compile();
        ItemStack stack = new ItemStack(Items.DIAMOND);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(expected));
        check(matcher.test(stack, CriteriaContext.UNCACHED), "Legacy whole-component equality still matches identical native data");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(wrap(DoubleTag.valueOf(1))));
        check(!matcher.test(stack, CriteriaContext.UNCACHED), "Legacy whole-component equality retains strict native numeric types");
    }

    static void verifyExtensionEquality() {
        int[] calls = new int[1];
        ComponentFieldType<Integer> extension = ComponentFieldType.value(Codec.INT, (expected, actual) -> {
            calls[0]++;
            return expected.equals(actual);
        });
        Predicate<Integer> matcher = extension.compileEquality(1);
        check(matcher.test(1), "Existing equality implementations retain their results");
        check(!matcher.test(2) && calls[0] == 2, "Third-party equality predicates are not memoized");
        int[] reads = new int[1];
        var field = new ComponentField<>(DataComponents.MAX_STACK_SIZE, List.of(), "Extension stack size",
                ComponentFieldType.value(Codec.INT), () -> 64, (component, stack) -> {
                    reads[0]++;
                    return Optional.of(component);
                });
        ComponentFieldCheck fieldCheck = new ComponentFieldCheck(List.of(),
                Optional.of(new Dynamic<>(JsonOps.INSTANCE, new JsonPrimitive(64))), Optional.empty());
        BiPredicate<ItemStack, CriteriaContext> fieldMatcher = field.compile(fieldCheck).getOrThrow();
        ItemStack stack = new ItemStack(Items.DIAMOND);
        CriteriaContext evaluation = new CriteriaContext();
        check(fieldMatcher.test(stack, evaluation) && fieldMatcher.test(stack, evaluation) && reads[0] == 2,
                "Ordinary extension getters execute for every comparison with an evaluation context");
        stack.remove(DataComponents.MAX_STACK_SIZE);
        check(!fieldMatcher.test(stack, evaluation) && reads[0] == 2, "Missing extension components skip the getter");
    }

    static void check(boolean passed, String description) {
        checks++;
        if (!passed) {
            throw new AssertionError(description);
        }
    }
}
