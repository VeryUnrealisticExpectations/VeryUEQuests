package dev.veryue.vuequests.editor;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record CriteriaCatalog(Map<String, Boolean> components, Map<String, List<String>> tags) {
    public static CriteriaCatalog create(RegistryAccess access) {
        Map<String, Boolean> components = new LinkedHashMap<>();
        for (Identifier id : BuiltInRegistries.DATA_COMPONENT_TYPE.keySet().stream().sorted().toList()) {
            components.put(id.toString(), !BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id).isTransient());
        }
        return new CriteriaCatalog(components, Map.of(
                "item", tags(BuiltInRegistries.ITEM),
                "entity", tags(BuiltInRegistries.ENTITY_TYPE),
                "biome", tags(access.lookupOrThrow(Registries.BIOME)),
                "structure", tags(access.lookupOrThrow(Registries.STRUCTURE)),
                "enchantment", tags(access.lookupOrThrow(Registries.ENCHANTMENT))));
    }

    private static List<String> tags(Registry<?> registry) {
        return registry.getTags().map(tag -> "#" + tag.key().location()).sorted().toList();
    }
}
