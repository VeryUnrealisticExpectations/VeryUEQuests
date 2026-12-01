package dev.veryue.vuequests.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.models.criteria.ComponentFieldSpec;
import dev.veryue.vuequests.registry.ComponentFields;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record CriteriaCatalog(Map<String, Boolean> components, Map<String, List<String>> tags,
                              Map<String, JsonElement> componentExamples, List<String> numericComponents,
                              Map<String, List<ComponentFieldSpec>> componentFields) {
    public static CriteriaCatalog create(RegistryAccess access) {
        DynamicOps<JsonElement> ops = access.createSerializationContext(JsonOps.INSTANCE);
        Map<String, Boolean> components = new LinkedHashMap<>();
        Map<String, JsonElement> examples = defaultExamples(ops);
        List<String> numeric = new ArrayList<>();
        Map<String, List<ComponentFieldSpec>> fields = new LinkedHashMap<>();
        for (ResourceLocation id : BuiltInRegistries.DATA_COMPONENT_TYPE.keySet().stream().sorted().toList()) {
            DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(id);
            components.put(id.toString(), !type.isTransient());
            if (!type.isTransient() && !examples.containsKey(id.toString())) {
                discoverExample(type.codec(), ops).ifPresent(value -> examples.put(id.toString(), value));
            }
            JsonElement example = examples.get(id.toString());
            if (example != null && numericValue(type.codec(), ops, example)) {
                numeric.add(id.toString());
            }
            List<ComponentFieldSpec> supported = ComponentFields.get(type, access).stream()
                    .flatMap(field -> ComponentFieldSpec.describe(field, ops).stream()).toList();
            if (!supported.isEmpty()) {
                fields.put(id.toString(), supported);
            }
        }
        return new CriteriaCatalog(components, Map.of(
                "item", tags(BuiltInRegistries.ITEM),
                "entity", tags(BuiltInRegistries.ENTITY_TYPE),
                "biome", tags(access.registryOrThrow(Registries.BIOME)),
                "structure", tags(access.registryOrThrow(Registries.STRUCTURE)),
                "enchantment", tags(access.registryOrThrow(Registries.ENCHANTMENT))), examples, numeric, fields);
    }

    private static Map<String, JsonElement> defaultExamples(DynamicOps<JsonElement> ops) {
        Map<String, JsonElement> examples = new LinkedHashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            for (TypedDataComponent<?> component : item.components()) {
                ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component.type());
                if (id != null && !component.type().isTransient() && !examples.containsKey(id.toString())) {
                    try {
                        component.encodeValue(ops).result().ifPresent(value -> examples.put(id.toString(), value));
                    } catch (RuntimeException ignored) {
                        // A component can require a context specific to its mod.
                    }
                }
            }
        }
        return examples;
    }

    private static <C> Optional<JsonElement> discoverExample(Codec<C> codec, DynamicOps<JsonElement> ops) {
        for (JsonElement candidate : List.of(new JsonObject(), new JsonArray(), new JsonPrimitive(0),
                new JsonPrimitive(1), new JsonPrimitive(false), new JsonPrimitive(""))) {
            try {
                Optional<JsonElement> encoded = codec.parse(ops, candidate).flatMap(value -> codec.encodeStart(ops, value)).result();
                if (encoded.isPresent()) {
                    return encoded;
                }
            } catch (RuntimeException ignored) {
                // Continue trying shapes when a codec rejects a speculative value.
            }
        }
        return Optional.empty();
    }

    private static boolean numericValue(Codec<?> codec, DynamicOps<JsonElement> ops, JsonElement example) {
        if (example instanceof JsonPrimitive primitive && primitive.isNumber()) {
            return true;
        }
        try {
            return codec.parse(ops, example).result().filter(Number.class::isInstance).isPresent();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static List<String> tags(Registry<?> registry) {
        return registry.getTagNames().map(key -> "#" + key.location()).sorted().toList();
    }
}
