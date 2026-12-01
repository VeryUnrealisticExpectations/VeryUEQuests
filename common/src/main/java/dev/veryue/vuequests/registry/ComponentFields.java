package dev.veryue.vuequests.registry;

import dev.veryue.vuequests.models.criteria.ComponentField;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;

import java.util.*;
import java.util.stream.Stream;

public class ComponentFields {
    private static final Map<DataComponentType<?>, Map<List<String>, ComponentField<?, ?>>> FIELDS = new HashMap<>();
    private static final Map<DataComponentType<?>, Map<String, RegistryComponentFields<?, ?>>> REGISTRY_FIELDS = new HashMap<>();

    static {
        VanillaComponentFields.register();
    }

    /**
     * Registers a field during common mod initialization on both the client and server.
     * The path is the saved field identifier within the component and must be unique.
     */
    public static synchronized <C, V> void register(ComponentField<C, V> field) {
        Map<List<String>, ComponentField<?, ?>> fields = FIELDS.computeIfAbsent(field.component(), component -> new LinkedHashMap<>());
        if (fields.putIfAbsent(field.path(), field) != null) {
            throw new IllegalArgumentException("A field is already registered for " + field.component() + " at " + field.path());
        }
    }

    public static synchronized Optional<ComponentField<?, ?>> get(DataComponentType<?> component, List<String> path) {
        ComponentField<?, ?> exact = FIELDS.getOrDefault(component, Map.of()).get(path);
        if (exact != null || path.isEmpty()) {
            return Optional.ofNullable(exact);
        }
        RegistryComponentFields<?, ?> family = REGISTRY_FIELDS.getOrDefault(component, Map.of()).get(path.getFirst());
        return family == null ? Optional.empty() : family.find(path).map(field -> field);
    }

    public static synchronized <C, R> void register(DataComponentType<C> component, RegistryComponentFields<C, R> family) {
        Map<String, RegistryComponentFields<?, ?>> families = REGISTRY_FIELDS.computeIfAbsent(component, key -> new LinkedHashMap<>());
        if (families.putIfAbsent(family.prefix(), family) != null) {
            throw new IllegalArgumentException("A component field family is already registered for " + component + " at " + family.prefix());
        }
    }

    public static synchronized Collection<ComponentField<?, ?>> get(DataComponentType<?> component) {
        return (FIELDS.getOrDefault(component, Map.of()).values());
    }

    public static synchronized List<ComponentField<?, ?>> get(DataComponentType<?> component, RegistryAccess access) {
        Stream<ComponentField<?, ?>> registryFields = REGISTRY_FIELDS.getOrDefault(component, Map.of()).values().stream()
                .flatMap(family -> family.fields(access));
        return Stream.concat(get(component).stream(), registryFields).toList();
    }

}
