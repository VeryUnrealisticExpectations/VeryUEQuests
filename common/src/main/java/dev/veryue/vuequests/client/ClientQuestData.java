package dev.veryue.vuequests.client;

import com.google.common.collect.ImmutableMap;
import dev.veryue.vuequests.client.lang.ClientQuestLanguages;
import dev.veryue.vuequests.client.screens.QuestDetailsScreen;
import dev.veryue.vuequests.client.screens.QuestMenuScreen;
import dev.veryue.vuequests.config.QuestView;
import dev.veryue.vuequests.data.quest.QuestData;
import dev.veryue.vuequests.data.quest.QuestReloadDelegate;
import dev.veryue.vuequests.models.PlayerUser;
import dev.veryue.vuequests.models.objective.QuestObjective;
import dev.veryue.vuequests.models.quest.Quest;
import dev.veryue.vuequests.models.quest.Section;
import dev.veryue.vuequests.models.reward.RewardType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class ClientQuestData {

    private static final SystemToast.SystemToastId OBJECTIVE_COMPLETED = new SystemToast.SystemToastId();
    private static QuestData syncedData = QuestData.EMPTY;
    private static QuestData translatedData = QuestData.EMPTY;
    @Nullable
    private static PlayerUser user;
    private static boolean debugEnabled;
    private static boolean dataReady;
    private static boolean dataUnavailable;
    private static boolean questBookAvailable = true;
    private static Component dataError = Component.empty();

    public static boolean isDataReady() {
        return dataReady;
    }

    public static Component getDataError() {
        return dataError;
    }

    public static boolean isQuestBookAvailable() {
        return questBookAvailable;
    }

    public static void setQuestBookAvailable(boolean available) {
        questBookAvailable = available;
        if (!available) {
            syncedData = QuestData.EMPTY;
            translatedData = QuestData.EMPTY;
            Minecraft client = Minecraft.getInstance();
            if (client != null && (client.gui.screen() instanceof QuestMenuScreen || client.gui.screen() instanceof QuestDetailsScreen)) {
                client.gui.setScreen(null);
            }
        }
    }

    public static void setDataStatus(boolean ready, Component message) {
        boolean changed = dataReady != ready || !dataError.equals(message);
        dataReady = ready;
        dataUnavailable = !ready;
        dataError = message;
        if (!ready) {
            user = null;
            syncedData = QuestData.EMPTY;
            translatedData = QuestData.EMPTY;
        }
        if (changed) {
            ClientTeamData.refresh();
            Minecraft minecraft = Minecraft.getInstance();
            if (!ready && minecraft != null && minecraft.player != null) {
                minecraft.gui.hud.getChat().addClientSystemMessage(message);
            }
        }
    }

    @Nullable
    private static QuestView questView;

    @Nullable
    public static QuestView getQuestView() {
        return questView;
    }

    public static void setQuestView(QuestView view) {
        questView = view;
    }

    public static void update(List<Section> sections, PlayerUser playerUser) {
        if (dataUnavailable || !questBookAvailable) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        QuestData latest = minecraft != null && minecraft.getSingleplayerServer() != null
                ? QuestReloadDelegate.INSTANCE.getData() : indexDefinitions(sections);
        if (syncedData != latest) {
            syncedData = latest;
            refreshTranslations();
        }
        updateProgress(playerUser);
    }

    private static QuestData indexDefinitions(List<Section> sections) {
        if (sections.isEmpty()) {
            return QuestData.EMPTY;
        }
        ImmutableMap.Builder<UUID, Section> sectionIndex = ImmutableMap.builder();
        ImmutableMap.Builder<UUID, Quest> questIndex = ImmutableMap.builder();
        for (Section section : sections) {
            sectionIndex.put(section.sectionUUID(), section);
            for (Quest quest : section.questList()) {
                questIndex.put(quest.questId(), quest);
            }
        }
        return new QuestData(sectionIndex.buildOrThrow(), questIndex.buildOrThrow());
    }

    public static void updateProgress(PlayerUser playerUser) {
        if (dataUnavailable) {
            return;
        }
        PlayerUser previousUser = user;
        user = playerUser;
        if (previousUser != null && previousUser.getUuid().equals(playerUser.getUuid())
                && !previousUser.getCompletedObjectives().containsAll(playerUser.getCompletedObjectives())) {
            showObjectiveCompletionToasts(previousUser, playerUser);
        }
    }

    private static void showObjectiveCompletionToasts(PlayerUser previousUser, PlayerUser playerUser) {
        for (Quest quest : getData().quests().values()) {
            for (QuestObjective<?, ?> objective : quest.objectives()) {
                if (playerUser.hasCompletedObjective(objective) && !previousUser.hasCompletedObjective(objective)) {
                    Minecraft minecraft = Minecraft.getInstance();
                    Component message = Component.empty().append(quest.display().title()).append("\n").append(objective.getActionText());
                    minecraft.gui.toastManager().addToast(new SystemToast(OBJECTIVE_COMPLETED,
                            Component.translatable("toast.vuequests.objective_completed").withStyle(ChatFormatting.GREEN), message));
                }
            }
        }
    }

    public static QuestData getData() {
        return translatedData;
    }

    public static void refreshTranslations() {
        Minecraft minecraft = Minecraft.getInstance();
        translatedData = minecraft == null ? syncedData
                : ClientQuestLanguages.buildTranslations(minecraft, syncedData, minecraft.getResourceManager());
    }

    public static void refreshTranslations(ResourceManager resources) {
        translatedData = ClientQuestLanguages.buildTranslations(Minecraft.getInstance(), syncedData, resources);
    }

    @Nullable
    public static PlayerUser getUser() {
        return user;
    }

    public static boolean prerequisitesMet(Quest quest) {
        return user == null ? quest.dependencies().isEmpty() : getData().prerequisitesMet(quest.questId(), user);
    }

    public static boolean isQuestComplete(Quest quest) {
        return user != null && (user.hasCompletedQuest(quest)
                || (!quest.objectives().isEmpty() && quest.objectives().stream().allMatch(user::hasCompletedObjective)
                && prerequisitesMet(quest)));
    }

    public static boolean isRewardClaimed(RewardType<?> reward) {
        return user != null && user.getClaimedRewards().contains(reward.getRewardId());
    }

    public static boolean canClaimRewards(Quest quest) {
        return user != null && getData().canClaimRewards(quest, user);
    }

    public static boolean isDebugEnabled() {
        return debugEnabled;
    }

    public static void toggleDebug() {
        debugEnabled = !debugEnabled;
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.translatable(debugEnabled
                ? "commands.vuequests.debug.enabled" : "commands.vuequests.debug.disabled"));
    }

    public static void clear() {
        ClientTeamData.clear();
        syncedData = QuestData.EMPTY;
        translatedData = QuestData.EMPTY;
        user = null;
        debugEnabled = false;
        questView = null;
        dataReady = false;
        dataUnavailable = false;
        questBookAvailable = true;
        dataError = Component.empty();
    }
}
