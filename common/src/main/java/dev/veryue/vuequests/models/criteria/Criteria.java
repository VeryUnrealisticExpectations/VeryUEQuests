package dev.veryue.vuequests.models.criteria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.veryue.vuequests.VeryUEConstants;
import dev.veryue.vuequests.VeryUERegistries;
import dev.veryue.vuequests.registry.CriteriaTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.profiling.Profiler;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiPredicate;

public class Criteria<T> {
    public static final int MAX_DEPTH = 16;
    private static final Codec<CriteriaType<?>> TYPE_CODEC = Codec.STRING.flatXmap(Criteria::lookupType, Criteria::typeName);

    private final CriteriaTarget<T> target;
    private final Criterion<?> tree;
    private final BiPredicate<T, CriteriaContext> matcher;
    private volatile Component description;

    public Criteria(CriteriaTarget<T> target, Criterion<?> tree) {
        this.target = target;
        this.tree = tree;
        matcher = tree.compile(target);
    }

    public static <T> Codec<Criteria<T>> codec(CriteriaTarget<T> target) {
        return nodeCodec(target, 1).xmap(tree -> new Criteria<>(target, tree), criteria -> criteria.tree);
    }

    private static Codec<Criterion<?>> nodeCodec(CriteriaTarget<?> target, int depth) {
        return Codec.lazyInitialized(() -> {
            Codec<Criterion<?>> children = nodeCodec(target, depth + 1);
            return TYPE_CODEC.validate(type -> validateType(type, target, depth))
                    .<Criterion<?>>dispatch("type", Criterion::type, type -> type.codec(children))
                    .validate(node -> validateTargetId(node, target));
        });
    }

    private static DataResult<CriteriaType<?>> lookupType(String name) {
        Identifier id = name.indexOf(':') >= 0 ? Identifier.tryParse(name)
                : Identifier.tryBuild(VeryUEConstants.MOD_ID, name);
        CriteriaType<?> type = id == null ? null : VeryUERegistries.CRITERIA_TYPES.getValue(id);
        return type == null ? DataResult.error(() -> "Unknown criterion type " + name) : DataResult.success(type);
    }

    private static DataResult<String> typeName(CriteriaType<?> type) {
        Identifier id = VeryUERegistries.CRITERIA_TYPES.getKey(type);
        if (id == null) {
            return DataResult.error(() -> "Unregistered criterion type");
        }
        return DataResult.success(id.getNamespace().equals(VeryUEConstants.MOD_ID) ? id.getPath() : id.toString());
    }

    private static DataResult<CriteriaType<?>> validateType(CriteriaType<?> type, CriteriaTarget<?> target, int depth) {
        if (depth > MAX_DEPTH || (depth == MAX_DEPTH && type.composite())) {
            return DataResult.error(() -> "Criteria may have at most " + MAX_DEPTH + " levels");
        }
        if (!type.supports(target)) {
            return DataResult.error(() -> "Criterion " + VeryUERegistries.CRITERIA_TYPES.getKey(type) + " is unavailable for " + target.key());
        }
        return DataResult.success(type);
    }

    private static DataResult<Criterion<?>> validateTargetId(Criterion<?> node, CriteriaTarget<?> target) {
        Identifier id = exactId(node);
        if (id != null && (id.getPath().isEmpty() || !target.validId().test(id))) {
            return DataResult.error(() -> "Unknown " + target.key() + " ID " + id);
        }
        return DataResult.success(node);
    }

    public static <T> Criteria<T> exact(CriteriaTarget<T> target, Identifier id) {
        return new Criteria<>(target, new Criterion<>(CriteriaTypes.EXACT, id));
    }

    public static Codec<Identifier> exactIdCodec(CriteriaTarget<Identifier> target) {
        return nodeCodec(target, 1).comapFlatMap(node -> {
            Identifier id = exactId(node);
            return id == null ? DataResult.error(() -> "Expected an exact criterion") : DataResult.success(id);
        }, id -> new Criterion<>(CriteriaTypes.EXACT, id));
    }

    @Nullable
    private static Identifier exactId(Criterion<?> node) {
        return node.type() == CriteriaTypes.EXACT && node.value() instanceof Identifier id ? id : null;
    }

    @Nullable
    public Identifier exactId() {
        return exactId(tree);
    }

    public boolean meetsCriteria(T value, CriteriaContext context) {
        Profiler.get().incrementCounter("vuequests.criteria_matches");
        return matcher.test(value, context);
    }

    public Component description() {
        Component text = description;
        if (text == null) {
            text = tree.describe(target);
            description = text;
        }
        return text;
    }
}
