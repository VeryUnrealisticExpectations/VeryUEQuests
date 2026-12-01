package dev.veryue.vuequests.data.quest;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.models.quest.Quest;
import dev.veryue.vuequests.models.quest.Section;
import dev.veryue.vuequests.platform.PlatformHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public abstract class QuestLoader {
    public abstract QuestLoadResult loadQuests(ResourceManager resourceManager, HolderLookup.Provider registryLookup);

    protected QuestLoadResult decodeSections(Map<String, ? extends JsonElement> definitions, Map<String, String> failures,
                                             HolderLookup.Provider registryLookup) {
        var ops = registryLookup.createSerializationContext(JsonOps.INSTANCE);
        ImmutableMap.Builder<UUID, Section> sections = ImmutableMap.builder();
        ImmutableMap.Builder<UUID, Quest> quests = ImmutableMap.builder();
        Map<UUID, String> sectionSources = new HashMap<>();
        Map<UUID, String> questSources = new HashMap<>();
        Map<UUID, String> objectiveSources = new HashMap<>();
        Map<UUID, String> rewardSources = new HashMap<>();
        List<String> upgradedSections = new ArrayList<>();
        for (Map.Entry<String, ? extends JsonElement> entry : definitions.entrySet()) {
            String source = entry.getKey();
            try {
                JsonElement json = entry.getValue();
                String modLoaded = QuestSectionVersions.requiredMod(json);
                if (!modLoaded.isEmpty() && !PlatformHelper.INSTANCE.isModLoaded(modLoaded)) {
                    continue;
                }
                if (!QuestSectionVersions.current(json)) {
                    json = QuestSectionDataFixer.upgrade(json.getAsJsonObject());
                    upgradedSections.add(source);
                }
                Section section = QuestSectionVersions.CODEC.parse(ops, json).getOrThrow();
                if (section.disabled()) {
                    continue;
                }
                UUID sectionId = section.sectionUUID();
                if (checkId(sectionSources, sectionId, source, "section", failures)) {
                    sections.put(sectionId, section);
                }
                for (Quest quest : section.questList()) {
                    if (!quest.sectionUUID().equals(sectionId)) {
                        recordFailure(failures, source, "Quest " + quest.questId() + " belongs to a different section");
                    }
                    if (checkId(questSources, quest.questId(), source, "quest", failures)) {
                        quests.put(quest.questId(), quest);
                    }
                    quest.objectives().forEach(objective -> checkId(objectiveSources, objective.getObjectiveId(), source, "objective", failures));
                    quest.rewards().forEach(reward -> checkId(rewardSources, reward.getRewardId(), source, "reward", failures));
                }
            } catch (RuntimeException exception) {
                recordFailure(failures, source, failureMessage(exception));
            }
        }

        QuestData data = QuestData.EMPTY;
        if (failures.isEmpty()) {
            var loadedQuests = quests.buildOrThrow();
            Map<UUID, List<UUID>> dependents = QuestData.indexDependents(loadedQuests,
                    (id, problem) -> recordFailure(failures, questSources.get(id), problem));
            if (failures.isEmpty()) {
                data = new QuestData(sections.buildOrThrow(), loadedQuests, dependents);
            }
        }
        return new QuestLoadResult(data, upgradedSections, Collections.unmodifiableMap(failures));
    }

    private static boolean checkId(Map<UUID, String> sources, UUID id, String source, String type, Map<String, String> failures) {
        String first = sources.putIfAbsent(id, source);
        if (first == null) {
            return true;
        }
        String problem = "Duplicate " + type + " UUID " + id;
        if (!first.equals(source)) {
            recordFailure(failures, first, problem + " also in " + source);
        }
        recordFailure(failures, source, problem + (first.equals(source) ? "" : " also in " + first));
        return false;
    }

    private static void recordFailure(Map<String, String> failures, String source, String problem) {
        failures.merge(source, problem, (first, next) -> first + "\n    " + next);
    }

    static String failureMessage(Throwable failure) {
        String message = failure.getMessage();
        Throwable cause = failure.getCause();
        if (cause != null && cause.getMessage() != null && (message == null || !message.contains(cause.getMessage()))) {
            return message == null ? cause.getMessage() : message + ": " + cause.getMessage();
        }
        return message == null ? failure.getClass().getSimpleName() : message;
    }
}
