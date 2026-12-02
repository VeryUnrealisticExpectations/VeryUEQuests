package dev.veryue.vuequests.gametest;

import dev.veryue.vuequests.client.ClientQuestData;
import dev.veryue.vuequests.models.PlayerUser;
import dev.veryue.vuequests.models.QuestObjectiveProgress;

import java.util.UUID;

public class InventoryRenderedProgress {
    private static String questSection;
    private static UUID objectiveId;
    private static int expected;
    private static boolean enabled;
    public static volatile long frameNanos;

    public static void begin(UUID quest, UUID objective, int progress) {
        questSection = "vuequests.quest_details/" + quest;
        objectiveId = objective;
        expected = progress;
        frameNanos = 0;
        enabled = true;
        InventoryProfiler.collectFrames(InventoryRenderedProgress::rendered);
    }

    public static void stop() {
        enabled = false;
        InventoryProfiler.stopFrames();
    }

    private static void rendered(String section) {
        if (!enabled || !section.equals(questSection)) {
            return;
        }
        PlayerUser user = ClientQuestData.getUser();
        QuestObjectiveProgress<?, ?> progress = user == null ? null : user.getQuestObjectiveProgress().get(objectiveId);
        if (progress != null && Integer.valueOf(expected).equals(progress.getCurrentProgress())) {
            frameNanos = System.nanoTime();
            stop();
        }
    }
}
