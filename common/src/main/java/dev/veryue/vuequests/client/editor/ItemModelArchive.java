package dev.veryue.vuequests.client.editor;

import dev.veryue.vuequests.editor.QuestEditorAssets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class ItemModelArchive {
    private static final List<String> DIRECTORIES = List.of("atlases", "blockstates", "items", "models", "textures");
    private static final List<String> RENDERER_FILES = List.of("colors", "culling", "default_blockstates_preferred",
            "default_blockstates", "items", "lighting", "offsets", "waterlogging");
    private static final int MAX_ENTRIES = 32_768;
    private static final int MAX_BYTES = 24 * 1024 * 1024;
    private static final int MAX_RESOURCE_BYTES = 8 * 1024 * 1024;

    static Map<ResourceLocation, Resource> collect(ResourceManager manager) {
        Map<ResourceLocation, Resource> resources = new HashMap<>();
        for (String directory : DIRECTORIES) {
            resources.putAll(manager.listResources(directory, id -> !id.getPath().startsWith("textures/gui/")
                    && (id.getPath().endsWith(".json") || id.getPath().endsWith(".png"))));
            if (resources.size() > MAX_ENTRIES) {
                return Map.of();
            }
        }
        // ResourceManager lists texture metadata separately from its visible file map.
        List<ResourceLocation> metadata = resources.keySet().stream().filter(id -> id.getPath().endsWith(".png"))
                .map(id -> id.withSuffix(".mcmeta")).toList();
        for (ResourceLocation id : metadata) {
            manager.getResource(id).ifPresent(resource -> resources.put(id, resource));
        }
        for (String name : RENDERER_FILES) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("block-model-renderer", name + ".json");
            manager.getResource(id).ifPresent(resource -> resources.put(id, resource));
        }
        return resources.size() <= MAX_ENTRIES ? resources : Map.of();
    }

    static byte[] encode(Map<ResourceLocation, Resource> resources, String revision) {
        if (resources.isEmpty() || !revision.equals(QuestEditorAssets.revision())) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream archive = new ZipOutputStream(bytes)) {
            archive.setLevel(Deflater.BEST_SPEED);
            int remaining = MAX_BYTES;
            for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
                ResourceLocation id = entry.getKey();
                int limit = Math.min(MAX_RESOURCE_BYTES, remaining);
                try (InputStream input = entry.getValue().open()) {
                    byte[] resource = input.readNBytes(limit + 1);
                    if (resource.length > limit) {
                        return null;
                    }
                    remaining -= resource.length;
                    archive.putNextEntry(new ZipEntry("assets/" + id.getNamespace() + "/" + id.getPath()));
                    archive.write(resource);
                    archive.closeEntry();
                }
            }
        } catch (IOException exception) {
            return null;
        }
        return revision.equals(QuestEditorAssets.revision()) ? bytes.toByteArray() : null;
    }
}
