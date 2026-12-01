package dev.veryue.vuequests.data.quest;

import com.google.gson.JsonObject;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.resources.ResourceManager;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class ConfigQuestLoader extends QuestLoader {

    private final QuestConfigStorage storage;

    public ConfigQuestLoader(Path directory) {
        storage = new QuestConfigStorage(directory);
    }

    @Override
    public QuestLoadResult loadQuests(ResourceManager resourceManager, HolderLookup.Provider registryLookup) {
        Map<String, String> failures = new LinkedHashMap<>();
        Map<String, JsonObject> definitions = new LinkedHashMap<>();
        storage.read((path, failure) -> failures.put(storage.sourceName(path), failureMessage(failure)))
                .forEach((path, json) -> definitions.put(storage.sourceName(path), json));
        return decodeSections(definitions, failures, registryLookup);
    }
}
