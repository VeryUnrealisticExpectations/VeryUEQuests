package dev.veryue.vuequests.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.VeryUERegistries;
import dev.veryue.vuequests.data.quest.QuestData;
import dev.veryue.vuequests.data.quest.QuestSectionDataFixer;
import dev.veryue.vuequests.data.quest.QuestSectionVersions;
import dev.veryue.vuequests.editor.QuestEditorStorage.Document;
import dev.veryue.vuequests.editor.api.QuestApiService;
import dev.veryue.vuequests.editor.api.models.QuestApiDocument;
import dev.veryue.vuequests.editor.api.models.responses.MutationResponse;
import dev.veryue.vuequests.models.quest.Quest;
import dev.veryue.vuequests.models.quest.Section;
import dev.veryue.vuequests.platform.PlatformHelper;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.stats.StatType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class QuestEditorService {

    // Section bodies use the game's extensible codecs; a Gson mirror would discard fields supplied by other mods.
    public record SaveRequest(String revision, List<JsonObject> sections) { }
    public record Snapshot(List<JsonObject> sections, String revision, String minecraftVersion, String assetRevision,
                           Catalog catalog) { }
    public record RegistryEntry(String id, String name, String item) { }
    public record TypeEntry(String id, List<String> fields) { }
    public record Catalog(List<RegistryEntry> items, List<RegistryEntry> blocks, List<RegistryEntry> entities,
                          List<String> advancements, List<String> lootTables, List<RegistryEntry> attributes,
                          List<String> dimensions, List<String> biomes, List<String> structures, List<StatisticTypeEntry> statisticTypes,
                          List<TypeEntry> objectiveTypes, List<TypeEntry> rewardTypes, CriteriaCatalog criteria) { }

    public static class ConflictException extends IllegalStateException {
        public ConflictException(String message) { super(message); }
    }

    private final MinecraftServer server;

    public QuestEditorService(MinecraftServer server) {
        this.server = server;
    }

    public QuestApiService api() { return new QuestApiService(server, this); }

    private QuestEditorStorage storage() {
        return QuestEditorStorage.forServer(server);
    }

    public CompletableFuture<Snapshot> load() {
        return server.submit(() -> {
            Document document = storage().read(server.getResourceManager());
            List<JsonObject> current = document.sections().stream().map(QuestEditorService::editorView).toList();
            return new Snapshot(current, document.revision(), SharedConstants.getCurrentVersion().name(),
                    QuestEditorAssets.revision(), createCatalog());
        });
    }

    public CompletableFuture<JsonObject> validateComponent(JsonObject request) {
        return server.submit(() -> {
            if (!request.has("component")) {
                throw new IllegalArgumentException("Supply a component.");
            }
            ComponentSerialization.CODEC.parse(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), request.get("component"))
                    .getOrThrow(IllegalArgumentException::new);
            JsonObject response = new JsonObject();
            response.addProperty("valid", true);
            response.add("component", request.get("component").deepCopy());
            return response;
        });
    }

    public CompletableFuture<Snapshot> save(SaveRequest request) {
        return persist(previous -> {
            if (request.revision() == null) {
                throw new IllegalArgumentException("Supply the editor document revision.");
            }
            checkRevision(previous, request.revision());
            return request.sections();
        }).thenCompose(ignored -> load());
    }

    public <T> CompletableFuture<MutationResponse<T>> mutate(String revision, Function<QuestApiDocument, T> mutation) {
        AtomicReference<T> result = new AtomicReference<>();
        return persist(previous -> {
            checkRevision(previous, revision);
            QuestApiDocument document = new QuestApiDocument(previous.sections(),
                    server.registryAccess().createSerializationContext(JsonOps.INSTANCE), PlatformHelper.INSTANCE::isModLoaded);
            result.set(mutation.apply(document));
            return document.encode();
        }).thenApply(savedRevision -> new MutationResponse<>(result.get(), savedRevision));
    }

    private static void checkRevision(Document previous, String revision) {
        if (revision != null && !previous.revision().equals(revision)) {
            throw new ConflictException("Quests changed since this document loaded. Reload before saving.");
        }
    }

    private CompletableFuture<String> persist(Function<Document, List<JsonObject>> prepare) {
        return write(() -> server.submit(() -> {
            QuestEditorStorage storage = storage();
            Document previous = storage.read(server.getResourceManager());
            List<JsonObject> sections = prepareSections(previous, prepare.apply(previous));
            validate(sections, server.registryAccess().createSerializationContext(JsonOps.INSTANCE), PlatformHelper.INSTANCE::isModLoaded);
            try {
                storage.save(previous, sections);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
            return storage.packsToReload(server);
        }).thenCompose(server::reloadResources).thenCompose(ignored -> server.submit(() ->
                storage().read(server.getResourceManager()).revision())));
    }

    private static <T> CompletableFuture<T> write(Supplier<CompletableFuture<T>> action) {
        if (!QuestEditorStorage.WRITING.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(new ConflictException("A quest save is already in progress."));
        }
        try {
            return action.get().whenComplete((result, failure) -> QuestEditorStorage.WRITING.set(false));
        } catch (RuntimeException exception) {
            QuestEditorStorage.WRITING.set(false);
            return CompletableFuture.failedFuture(exception);
        }
    }

    private static JsonObject editorView(JsonObject raw) {
        String mod = QuestSectionVersions.requiredMod(raw);
        return mod.isEmpty() || PlatformHelper.INSTANCE.isModLoaded(mod) ? QuestSectionDataFixer.upgrade(raw) : raw;
    }

    private static List<JsonObject> prepareSections(Document previous, List<JsonObject> requested) {
        if (requested == null) {
            throw new IllegalArgumentException("Supply a quest section list.");
        }
        List<JsonObject> sections = new ArrayList<>();
        for (JsonObject section : requested) {
            UUID id = UUID.fromString(section.get("section_id").getAsString());
            JsonObject existing = previous.deleted().contains(id) ? null : previous.definitions().get(id);
            if (existing != null && (section.equals(existing) || section.equals(editorDefaults(editorView(existing))))) {
                sections.add(existing);
            } else if (!QuestSectionVersions.current(section)) {
                if (existing != null) {
                    throw new IllegalArgumentException("Missing current data_version for section " + id);
                }
                JsonObject created = section.deepCopy();
                created.addProperty(QuestSectionVersions.FIELD, QuestSectionVersions.CURRENT);
                sections.add(created);
            } else {
                sections.add(section);
            }
        }
        return sections;
    }

    private static JsonObject editorDefaults(JsonObject section) {
        JsonObject normalized = section.deepCopy();
        normalized.asMap().putIfAbsent("modLoaded", new JsonPrimitive(""));
        normalized.asMap().putIfAbsent("disabled", new JsonPrimitive(false));
        normalized.asMap().putIfAbsent("priority", new JsonPrimitive(0));
        normalized.asMap().putIfAbsent("quests", new JsonArray());
        for (JsonElement entry : normalized.getAsJsonArray("quests")) {
            JsonObject quest = entry.getAsJsonObject();
            quest.asMap().putIfAbsent("objectives", new JsonArray());
            quest.asMap().putIfAbsent("rewards", new JsonArray());
            quest.asMap().putIfAbsent("dependencies", new JsonArray());
        }
        return normalized;
    }

    public static void validate(List<JsonObject> sections, RegistryOps<JsonElement> ops, Predicate<String> isModLoaded) {
        if (sections == null || sections.size() > 2048) {
            throw new IllegalArgumentException("Supply a quest section list with at most 2048 sections.");
        }
        Set<UUID> sectionIds = new HashSet<>();
        Set<UUID> objectiveIds = new HashSet<>();
        Set<UUID> rewardIds = new HashSet<>();
        Map<UUID, Quest> quests = new HashMap<>();
        var sectionIdCodec = UUIDUtil.STRING_CODEC.fieldOf("section_id").codec();
        for (JsonObject json : sections) {
            String requiredMod = Section.MOD_LOADED_CODEC.codec().parse(ops, json).getOrThrow(IllegalArgumentException::new);
            boolean available = requiredMod.isEmpty() || isModLoaded.test(requiredMod);
            Section section = available ? QuestSectionVersions.CODEC.parse(ops, QuestSectionDataFixer.upgrade(json))
                    .getOrThrow(IllegalArgumentException::new) : null;
            UUID sectionId = section == null ? sectionIdCodec.parse(ops, json).getOrThrow(IllegalArgumentException::new) : section.sectionUUID();
            if (!sectionIds.add(sectionId)) {
                throw new IllegalArgumentException("Duplicate section UUID " + sectionId);
            }
            // Match the loader: unavailable mods may supply registry values that cannot be decoded here.
            if (section == null || section.disabled()) {
                continue;
            }
            for (Quest quest : section.questList()) {
                UUID id = quest.questId();
                if (!sectionId.equals(quest.sectionUUID())) {
                    throw new IllegalArgumentException("Quest " + id + " belongs to a different section.");
                }
                if (quests.putIfAbsent(id, quest) != null) {
                    throw new IllegalArgumentException("Duplicate quest UUID " + id);
                }
                for (var objective : quest.objectives()) {
                    if (!objectiveIds.add(objective.getObjectiveId())) {
                        throw new IllegalArgumentException("Duplicate objective UUID " + objective.getObjectiveId());
                    }
                }
                for (var reward : quest.rewards()) {
                    if (!rewardIds.add(reward.getRewardId())) {
                        throw new IllegalArgumentException("Duplicate reward UUID " + reward.getRewardId());
                    }
                }
            }
        }
        QuestData.indexDependents(quests);
    }

    private Catalog createCatalog() {
        List<RegistryEntry> items = BuiltInRegistries.ITEM.keySet().stream().sorted().map(id ->
                new RegistryEntry(id.toString(), new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString(), null)).toList();
        List<RegistryEntry> blocks = BuiltInRegistries.BLOCK.keySet().stream().sorted().map(id -> {
            Block block = BuiltInRegistries.BLOCK.getValue(id);
            return new RegistryEntry(id.toString(), block.getName().getString(),
                    block.asItem() == Items.AIR ? null : BuiltInRegistries.ITEM.getKey(block.asItem()).toString());
        }).toList();
        List<RegistryEntry> entities = BuiltInRegistries.ENTITY_TYPE.keySet().stream().sorted().map(id -> {
            EntityType<?> entity = BuiltInRegistries.ENTITY_TYPE.getValue(id);
            Item egg = SpawnEggItem.byId(entity).map(Holder::value).orElse(null);
            return new RegistryEntry(id.toString(), entity.getDescription().getString(), egg == null ? null : BuiltInRegistries.ITEM.getKey(egg).toString());
        }).toList();
        List<String> advancements = server.getAdvancements().getAllAdvancements().stream()
                .map(AdvancementHolder::id).map(Identifier::toString).sorted().toList();
        List<String> lootTables = server.reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE).listElementIds().map(ResourceKey::identifier)
                .map(Identifier::toString).sorted().toList();
        AttributeSupplier playerAttributes = DefaultAttributes.getSupplier(EntityTypes.PLAYER);
        List<RegistryEntry> attributes = BuiltInRegistries.ATTRIBUTE.listElements().filter(playerAttributes::hasAttribute)
                .map(holder -> new RegistryEntry(holder.key().identifier().toString(),
                        Component.translatable(holder.value().getDescriptionId()).getString(), null))
                .sorted(Comparator.comparing(RegistryEntry::id)).toList();
        List<TypeEntry> objectives = VeryUERegistries.QUEST_OBJECTIVE_TYPES.keySet().stream().sorted().map(id ->
                new TypeEntry(id.toString(), VeryUERegistries.QUEST_OBJECTIVE_TYPES.getValue(id).codec().keys(JsonOps.INSTANCE).map(JsonElement::getAsString).toList())).toList();
        List<TypeEntry> rewards = VeryUERegistries.REWARD_TYPES.keySet().stream().sorted().map(id ->
                new TypeEntry(id.toString(), VeryUERegistries.REWARD_TYPES.getValue(id).codec().keys(JsonOps.INSTANCE).map(JsonElement::getAsString).toList())).toList();
        List<String> dimensions = server.levelKeys().stream().map(key -> key.identifier().toString()).sorted().toList();
        List<String> biomes = server.registryAccess().lookupOrThrow(Registries.BIOME).keySet().stream().map(Identifier::toString).sorted().toList();
        List<String> structures = server.registryAccess().lookupOrThrow(Registries.STRUCTURE).keySet().stream().map(Identifier::toString).sorted().toList();
        List<StatisticTypeEntry> statistics = BuiltInRegistries.STAT_TYPE.keySet().stream().sorted().map(id -> {
            StatType<?> type = BuiltInRegistries.STAT_TYPE.getValue(id);
            return new StatisticTypeEntry(id.toString(), type.getDisplayName().getString(),
                    type.getRegistry().keySet().stream().map(Identifier::toString).sorted().toList());
        }).toList();
        return new Catalog(items, blocks, entities, advancements, lootTables, attributes,
                dimensions, biomes, structures, statistics, objectives, rewards, CriteriaCatalog.create(server.registryAccess()));
    }
}
