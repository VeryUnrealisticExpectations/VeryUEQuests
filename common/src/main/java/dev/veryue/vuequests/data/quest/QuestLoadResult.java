package dev.veryue.vuequests.data.quest;

import java.util.List;
import java.util.Map;

public record QuestLoadResult(QuestData data, List<String> upgradedSections, Map<String, String> failures) {
    public static final QuestLoadResult EMPTY = new QuestLoadResult(QuestData.EMPTY, List.of(), Map.of());

    public boolean available() {
        return failures.isEmpty();
    }
}
