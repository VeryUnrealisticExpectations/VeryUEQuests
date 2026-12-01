package dev.veryue.vuequests.models.criteria;

import dev.veryue.vuequests.VeryUEConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;
import java.util.function.Predicate;

public record CriteriaTarget<T>(ResourceLocation key, Function<T, ResourceLocation> id,
                                Predicate<ResourceLocation> validId, Function<ResourceLocation, Component> name,
                                @Nullable Function<ResourceLocation, Predicate<T>> tag,
                                @Nullable Function<T, ItemStack> stack, boolean exactOnly) {
    public static final CriteriaTarget<ItemStack> ITEM = new CriteriaTarget<>(key("item"),
            stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()),
            id -> BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR).isPresent(),
            id -> BuiltInRegistries.ITEM.getOptional(id).map(Item::getDescription).orElseGet(() -> label(id)),
            id -> {
                TagKey<Item> tag = TagKey.create(Registries.ITEM, id);
                return stack -> stack.is(tag);
            }, Function.identity(), false);

    public static final CriteriaTarget<EntityType<?>> ENTITY = new CriteriaTarget<>(key("entity"),
            BuiltInRegistries.ENTITY_TYPE::getKey, id -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).isPresent(),
            id -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(EntityType::getDescription).orElseGet(() -> label(id)),
            id -> {
                TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, id);
                return entity -> entity.is(tag);
            }, null, false);

    public static final CriteriaTarget<Holder<Biome>> BIOME = holders("biome", Registries.BIOME);
    public static final CriteriaTarget<Holder<Structure>> STRUCTURE = holders("structure", Registries.STRUCTURE);
    public static final CriteriaTarget<ResourceLocation> ADVANCEMENT = ids("advancement", false);
    public static final CriteriaTarget<ResourceLocation> DIMENSION = ids("dimension", true);
    public static final CriteriaTarget<ResourceLocation> STATISTIC = ids("statistic", true);

    public CriteriaTarget(ResourceLocation key, Function<T, ResourceLocation> id) {
        this(key, id, ignored -> true, CriteriaTarget::label, null, null, false);
    }

    private static <T> CriteriaTarget<Holder<T>> holders(String name, ResourceKey<Registry<T>> registry) {
        return new CriteriaTarget<>(key(name),
                holder -> holder instanceof Holder.Reference<T> reference ? reference.key().location() : null,
                ignored -> true, CriteriaTarget::label, id -> {
                    TagKey<T> tag = TagKey.create(registry, id);
                    return holder -> holder.is(tag);
                }, null, false);
    }

    private static CriteriaTarget<ResourceLocation> ids(String name, boolean exactOnly) {
        return new CriteriaTarget<>(key(name), Function.identity(), ignored -> true, CriteriaTarget::label, null, null, exactOnly);
    }

    private static Component label(ResourceLocation id) {
        return Component.literal(id.toString());
    }

    private static ResourceLocation key(String name) {
        return ResourceLocation.fromNamespaceAndPath(VeryUEConstants.MOD_ID, name);
    }
}
