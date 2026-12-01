package dev.veryue.vuequests.data.quest;

import dev.veryue.vuequests.VeryUEConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.profiling.Profiler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class QuestReloadDelegate {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(VeryUEConstants.MOD_ID, "quests");
    public static final QuestReloadDelegate INSTANCE = new QuestReloadDelegate(new FlatFileQuestLoader());

    private static final Logger LOGGER = LoggerFactory.getLogger(VeryUEConstants.MOD_ID);
    private static final String WARNING_BORDER = "=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-=-";

    private volatile QuestLoader loader;
    private volatile QuestLoadResult result = QuestLoadResult.EMPTY;

    public QuestReloadDelegate(QuestLoader loader) {
        this.loader = loader;
    }

    public void setLoader(QuestLoader loader) {
        this.loader = loader;
    }

    public QuestLoadResult reload(QuestLoader loader, ResourceManager resourceManager, HolderLookup.Provider registryLookup) {
        QuestLoadResult loaded = prepare(loader, resourceManager, registryLookup);
        this.loader = loader;
        publish(loaded);
        return loaded;
    }

    public CompletableFuture<Void> reload(PreparationBarrier preparationBarrier, ResourceManager resourceManager,
                                          HolderLookup.Provider registryLookup, Executor backgroundExecutor, Executor gameExecutor) {
        QuestLoader activeLoader = loader;
        return CompletableFuture.supplyAsync(() -> {
            ProfilerFiller preparationsProfiler = Profiler.get();
            preparationsProfiler.push(ID.toString());
            try {
                return prepare(activeLoader, resourceManager, registryLookup);
            } finally {
                preparationsProfiler.pop();
            }
        }, backgroundExecutor).thenCompose(preparationBarrier::wait).thenAcceptAsync(loaded -> {
            ProfilerFiller reloadProfiler = Profiler.get();
            reloadProfiler.push(ID.toString());
            try {
                publish(loaded);
            } finally {
                reloadProfiler.pop();
            }
        }, gameExecutor);
    }

    public QuestData getData() {
        return result.data();
    }

    public QuestLoadResult getResult() {
        return result;
    }

    private QuestLoadResult prepare(QuestLoader loader, ResourceManager resources, HolderLookup.Provider lookup) {
        try {
            return loader.loadQuests(resources, lookup);
        } catch (RuntimeException exception) {
            LOGGER.error("Could not read the VUE Quests source", exception);
            return new QuestLoadResult(QuestData.EMPTY, List.of(), Map.of("Quest source", QuestLoader.failureMessage(exception)));
        }
    }

    private void publish(QuestLoadResult loaded) {
        result = loaded;
        if (!loaded.available() || !loaded.upgradedSections().isEmpty()) {
            LOGGER.warn(WARNING_BORDER);
            if (!loaded.available()) {
                LOGGER.warn("VUE Quests could not load the complete quest set. The quest book is unavailable.");
                loaded.failures().forEach((section, reason) -> LOGGER.warn("  {}: {}", section, reason));
            }
            if (!loaded.upgradedSections().isEmpty()) {
                LOGGER.warn("These quest sections use an older format and were converted in memory:");
                loaded.upgradedSections().forEach(section -> LOGGER.warn("  {}", section));
            }
            if (!loaded.available()) {
                LOGGER.warn("Fix the sections that could not load and run /vuequests reload.");
            }
            LOGGER.warn(WARNING_BORDER);
        }
        if (loaded.available()) {
            LOGGER.info("Loaded {} quest sections and {} quests", loaded.data().sections().size(), loaded.data().quests().size());
        }
    }

    public void clear() {
        result = QuestLoadResult.EMPTY;
    }
}
