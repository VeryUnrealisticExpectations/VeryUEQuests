package dev.veryue.vuequests.editor;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record CriteriaCatalog(Map<String, Boolean> components, Map<String, List<String>> tags) {
    public static CriteriaCatalog create(RegistryAccess access) {
        Map<String, Boolean> components = new LinkedHashMap<>();
        for (ResourceLocation id : BuiltInRegistries.DATA_COMPONENT_TYPE.keySet().stream().sorted().toList()) {
            components.put(id.toString(), !BuiltInRegistries.DATA_COMPONENT_TYPE.get(id).isTransient());
        }
        return new CriteriaCatalog(components, Map.of(
                "item", tags(BuiltInRegistries.ITEM),
                "entity", tags(BuiltInRegistries.ENTITY_TYPE),
                "biome", tags(access.registryOrThrow(Registries.BIOME)),
                "structure", tags(access.registryOrThrow(Registries.STRUCTURE)),
                "enchantment", tags(access.registryOrThrow(Registries.ENCHANTMENT))));
    }

    private static List<String> tags(Registry<?> registry) {
        return registry.getTagNames().map(key -> "#" + key.location()).sorted().toList();
    }
}
