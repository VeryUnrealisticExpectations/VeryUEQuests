package dev.veryue.vuequests.gametest;

import dev.veryue.vuequests.data.quest.QuestData;
import dev.veryue.vuequests.data.quest.QuestLoader;
import dev.veryue.vuequests.data.quest.QuestLoadResult;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.resources.ResourceManager;
import java.util.List;
import java.util.Map;

public class QuestTestLoader extends QuestLoader {
    private final QuestData data;

    QuestTestLoader(QuestData data) {
        this.data = data;
    }

    @Override
    public QuestLoadResult loadQuests(ResourceManager resourceManager, HolderLookup.Provider registryLookup) {
        return new QuestLoadResult(data, List.of(), Map.of());
    }
}
