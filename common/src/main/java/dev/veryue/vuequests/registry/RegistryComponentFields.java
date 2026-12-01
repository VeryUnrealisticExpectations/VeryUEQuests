package dev.veryue.vuequests.registry;

import dev.veryue.vuequests.models.criteria.ComponentField;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

record RegistryComponentFields<C, R>(String prefix, ResourceKey<? extends Registry<R>> registry,
                                    Function<ResourceLocation, ComponentField<C, ?>> create) {
    Optional<ComponentField<C, ?>> find(List<String> path) {
        if (path.size() != 2 || !prefix.equals(path.getFirst())) {
            return Optional.empty();
        }
        String key = path.get(1);
        ResourceLocation id = ResourceLocation.tryParse(key);
        return id != null && id.toString().equals(key) ? Optional.of(create.apply(id)) : Optional.empty();
    }

    Stream<ComponentField<C, ?>> fields(RegistryAccess access) {
        return access.registryOrThrow(registry).keySet().stream().sorted().map(create);
    }
}
