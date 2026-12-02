package dev.veryue.vuequests.data.quest;

import com.google.common.collect.ImmutableMap;
import dev.veryue.vuequests.models.ObjectiveContext;
import dev.veryue.vuequests.models.QuestObjectiveProgress;
import dev.veryue.vuequests.models.User;
import dev.veryue.vuequests.models.objective.QuestObjective;
import dev.veryue.vuequests.models.objective.QuestObjectiveSerializer;
import dev.veryue.vuequests.models.quest.Quest;
import dev.veryue.vuequests.models.quest.Section;
import dev.veryue.vuequests.models.reward.RewardAttribute;
import dev.veryue.vuequests.models.reward.RewardType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;
import java.util.function.BiConsumer;

public class QuestData {
    public static final QuestData EMPTY = new QuestData(ImmutableMap.of(), ImmutableMap.of());

    private final Map<UUID, Section> sections;
    private final Map<UUID, Quest> quests;
    private final List<Quest> rootQuests;
    private final Map<UUID, List<UUID>> dependents;
    private final Map<QuestObjectiveSerializer<?>, List<Quest>> questsByObjectiveType;

    public QuestData(Map<UUID, Section> sections, Map<UUID, Quest> quests) {
        this(sections, quests, indexDependents(quests));
    }

    QuestData(Map<UUID, Section> sections, Map<UUID, Quest> quests, Map<UUID, List<UUID>> dependents) {
        this.sections = sections;
        this.quests = quests;
        this.rootQuests = quests.values().stream()
                .filter(quest -> quest.dependencies().isEmpty())
                .toList();
        this.dependents = dependents;
        this.questsByObjectiveType = indexObjectiveTypes(this.quests);
    }

    public Map<UUID, Section> sections() {
        return sections;
    }

    public Map<UUID, Quest> quests() {
        return quests;
    }

    public List<Quest> questsByObjectiveType(QuestObjectiveSerializer<?> objectiveType) {
        return questsByObjectiveType.getOrDefault(objectiveType, List.of());
    }

    public List<UUID> dependentsOf(UUID questId) {
        return dependents.getOrDefault(questId, List.of());
    }

    public boolean handleQuestTriggerChanges(User user, QuestObjectiveSerializer<?> objectiveType, ObjectiveContext context) {
        ProfilerFiller profiler = Profiler.get();
        profiler.push("vuequests.trigger_dispatch");
        try {
            return handleQuestTrigger(user, objectiveType, context, null, null);
        } finally {
            profiler.pop();
        }
    }

    private boolean handleQuestTrigger(User user, QuestObjectiveSerializer<?> objectiveType, ObjectiveContext context,
                                       UUID questId, UUID objectiveId) {
        boolean changed = false;
        for (Quest quest : questsByObjectiveType(objectiveType)) {
            if ((questId != null && !questId.equals(quest.questId())) || !prerequisitesMet(quest.questId(), user)) {
                continue;
            }

            int objectivesCompleted = 0;
            for (QuestObjective<?, ?> objective : quest.objectives()) {
                if (user.hasCompletedObjective(objective)) {
                    objectivesCompleted++;
                } else if (objectiveType.equals(objective.getType()) && (objectiveId == null || objectiveId.equals(objective.getObjectiveId()))) {
                    Object previous = progressValue(user, objective);
                    if (handleObjectiveTrigger(user, objective, context)) {
                        objectivesCompleted++;
                        changed = true;
                    } else if (!Objects.equals(previous, progressValue(user, objective))) {
                        changed = true;
                    }
                }
            }
            if (objectivesCompleted == quest.objectives().size()) {
                user.grantQuestCompletion(quest);
            }
        }

        return changed;
    }

    private <T, P> P progressValue(User user, QuestObjective<T, P> objective) {
        QuestObjectiveProgress<T, P> progress = user.getObjectiveProgress(objective);
        return progress == null ? null : progress.getCurrentProgress();
    }

    public boolean interactWithObjective(User user, ServerPlayer player, UUID questId, UUID objectiveId) {
        Quest quest = quests.get(questId);
        if (quest == null || !user.containsPlayer(player.getUUID()) || !prerequisitesMet(questId, user)) {
            return false;
        }
        for (QuestObjective<?, ?> objective : quest.objectives()) {
            if (objectiveId.equals(objective.getObjectiveId()) && objective.requiresInteraction() && !user.hasCompletedObjective(objective)) {
                ObjectiveContext context = ObjectiveContext.createContext(player.level())
                        .withParameter(ObjectiveContext.PLAYER, player)
                        .withParameter(ObjectiveContext.INTERACTION, objectiveId).build();
                return handleQuestTrigger(user, objective.getType(), context, questId, objectiveId);
            }
        }
        return false;
    }

    private <T, TYPE> boolean handleObjectiveTrigger(User user, QuestObjective<T, TYPE> objective, ObjectiveContext context) {
        ProfilerFiller profiler = Profiler.get();
        profiler.push(() -> "vuequests.objective/" + objective.getObjectiveId());
        try {
            boolean completedObjective = false;
            QuestObjectiveProgress<T, TYPE> progress = user.incrementObjectiveProgress(objective, context);
            if (progress.isComplete(objective)) {
                user.completeObjective(objective);
                completedObjective = true;
            }
            return completedObjective;
        } finally {
            profiler.pop();
        }
    }

    public boolean prerequisitesMet(UUID questId, User user) {
        Quest quest = quests.get(questId);
        if (quest == null) {
            return false;
        }
        for (UUID prerequisite : quest.dependencies()) {
            if (!user.hasCompletedQuest(quests.get(prerequisite))) {
                return false;
            }
        }
        return true;
    }

    public boolean canClaimRewards(Quest quest, User user) {
        return prerequisitesMet(quest.questId(), user)
                && quest.objectives().stream().allMatch(user::hasCompletedObjective);
    }

    public boolean tryClaimReward(User user, ServerPlayer player, UUID questId, UUID rewardId) {
        Quest quest = quests.get(questId);
        if (quest == null || !user.containsPlayer(player.getUUID())
                || user.getClaimedRewards(player.getUUID()).contains(rewardId) || !canClaimRewards(quest, user)) {
            return false;
        }
        for (RewardType<?> reward : quest.rewards()) {
            if (reward.getRewardId().equals(rewardId)) {
                return user.tryClaimReward(reward, player);
            }
        }
        return false;
    }

    public void restoreAttributeRewards(User user, ServerPlayer player) {
        Map<Identifier, RewardAttribute> claimed = new HashMap<>();
        Set<UUID> playerRewards = user.getClaimedRewards(player.getUUID());
        if (!playerRewards.isEmpty()) {
            for (Quest quest : quests.values()) {
                for (RewardType<?> reward : quest.rewards()) {
                    if (reward instanceof RewardAttribute attribute && playerRewards.contains(attribute.getRewardId())) {
                        claimed.putIfAbsent(attribute.getModifierId(), attribute);
                    }
                }
            }
        }

        AttributeMap attributes = player.getAttributes();
        BuiltInRegistries.ATTRIBUTE.listElements().filter(attributes::hasAttribute).forEach(holder -> {
            AttributeInstance instance = attributes.getInstance(holder);
            for (AttributeModifier modifier : instance.getModifiers()) {
                if (RewardAttribute.isRewardModifier(modifier.id())) {
                    RewardAttribute reward = claimed.get(modifier.id());
                    if (reward == null || !reward.getValue().equals(holder.key().identifier())) {
                        instance.removeModifier(modifier.id());
                    }
                }
            }
        });
        claimed.values().forEach(reward -> reward.tryGiveReward(player));
    }

    public List<Quest> accessibleQuests(User user) {
        Set<UUID> completedQuests = user.getCompletedQuests();
        if (completedQuests.isEmpty()) {
            return rootQuests;
        }

        Map<UUID, Integer> completedPrerequisites = new HashMap<>();
        for (UUID completedQuestId : completedQuests) {
            for (UUID dependentId : dependentsOf(completedQuestId)) {
                completedPrerequisites.merge(dependentId, 1, Integer::sum);
            }
        }

        List<Quest> accessible = new ArrayList<>(rootQuests);
        completedPrerequisites.forEach((id, count) -> {
            Quest quest = quests.get(id);
            if (count == quest.dependencies().size()) {
                accessible.add(quest);
            }
        });
        return accessible;
    }

    public List<Quest> accessibleQuests(User user, QuestObjectiveSerializer<?> objectiveType) {
        return questsByObjectiveType(objectiveType).stream()
                .filter(quest -> prerequisitesMet(quest.questId(), user))
                .toList();
    }

    public List<UUID> availableDependents(UUID completedQuestId, User user) {
        Quest completedQuest = quests.get(completedQuestId);
        if (completedQuest == null || !user.hasCompletedQuest(completedQuest)) {
            return List.of();
        }
        return dependentsOf(completedQuestId).stream()
                .filter(id -> !user.hasCompletedQuest(quests.get(id)) && prerequisitesMet(id, user))
                .toList();
    }

    /**
     * Groups quests by objective type, listing each quest once per type.
     * Triggers can use these groups to limit prerequisite checks to quests matching the event.
     */
    private Map<QuestObjectiveSerializer<?>, List<Quest>> indexObjectiveTypes(Map<UUID, Quest> quests) {
        Map<QuestObjectiveSerializer<?>, List<Quest>> index = new HashMap<>();
        for (Quest quest : quests.values()) {
            quest.objectives().stream()
                    .map(QuestObjective::getType)
                    .distinct()
                    .forEach(type -> index.computeIfAbsent(type, ignored -> new ArrayList<>()).add(quest));
        }
        return index;
    }

    /**
     * Validates dependencies and maps each prerequisite UUID to its direct dependent quest UUIDs.
     * Reusing these links narrows completion and access checks to quests connected to the player's progress.
     */
    public static Map<UUID, List<UUID>> indexDependents(Map<UUID, Quest> quests) {
        return indexDependents(quests, (id, problem) -> {
            throw new IllegalArgumentException(problem);
        });
    }

    static Map<UUID, List<UUID>> indexDependents(Map<UUID, Quest> quests, BiConsumer<UUID, String> error) {
        Map<UUID, Integer> remaining = new HashMap<>();
        Map<UUID, List<UUID>> dependents = new HashMap<>();
        ArrayDeque<UUID> ready = new ArrayDeque<>();
        quests.forEach((id, quest) -> {
            Set<UUID> prerequisites = new HashSet<>();
            int required = 0;
            for (UUID prerequisite : quest.dependencies()) {
                if (!prerequisites.add(prerequisite)) {
                    error.accept(id, "Duplicate dependency on quest " + id);
                    continue;
                }
                if (!quests.containsKey(prerequisite)) {
                    error.accept(id, "Quest " + id + " references an unavailable prerequisite " + prerequisite);
                    continue;
                }
                dependents.computeIfAbsent(prerequisite, ignored -> new ArrayList<>()).add(id);
                required++;
            }
            remaining.put(id, required);
            if (required == 0) {
                ready.add(id);
            }
        });

        int visited = 0;
        while (!ready.isEmpty()) {
            UUID next = ready.removeFirst();
            visited++;
            for (UUID dependent : dependents.getOrDefault(next, List.of())) {
                if (remaining.compute(dependent, (id, count) -> count - 1) == 0) {
                    ready.add(dependent);
                }
            }
        }
        if (visited != quests.size()) {
            remaining.forEach((id, count) -> {
                if (count > 0) {
                    error.accept(id, "Quest dependencies must not form a cycle. Quest " + id + " is blocked by a cycle.");
                }
            });
        }

        return dependents;
    }
}
