package dev.veryue.vuequests.gametest;

import dev.veryue.vuequests.models.criteria.CriteriaContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.QuestBenchmarkAccess;
import dev.veryue.vuequests.data.quest.QuestData;
import dev.veryue.vuequests.data.quest.QuestReloadDelegate;
import dev.veryue.vuequests.models.ObjectiveContext;
import dev.veryue.vuequests.models.criteria.Criteria;
import dev.veryue.vuequests.models.criteria.CriteriaTarget;
import dev.veryue.vuequests.models.criteria.Criterion;
import dev.veryue.vuequests.models.criteria.ComponentCondition;
import dev.veryue.vuequests.models.objective.ObjectiveAcknowledge;
import dev.veryue.vuequests.models.objective.ObjectiveCollectItem;
import dev.veryue.vuequests.models.objective.ObjectiveSubmitItem;
import dev.veryue.vuequests.models.quest.Quest;
import dev.veryue.vuequests.models.quest.QuestDisplay;
import dev.veryue.vuequests.models.quest.QuestPosition;
import dev.veryue.vuequests.network.InteractQuestObjectivePayload;
import dev.veryue.vuequests.network.QuestScreenOpenedPayload;
import dev.veryue.vuequests.registry.QuestObjectiveTypes;
import dev.veryue.vuequests.registry.CriteriaTypes;
import dev.veryue.vuequests.testfixture.InventoryCriteriaFixture;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class QuestInventoryBenchmark {
    private static volatile Object result;
    final int samples = Integer.getInteger("vuequests.tests.benchmarkSamples", 200);
    final int warmup = Integer.getInteger("vuequests.tests.benchmarkWarmup", 100);
    Runnable tickProbe;

    @GameTest(maxTicks = 100000)
    public void inventoryBaseline(GameTestHelper helper) {
        if (!Boolean.getBoolean("vuequests.tests.inventoryBenchmark")) {
            helper.succeed();
            return;
        }
        helper.assertTrue(samples >= 100 && warmup >= 20, "sufficient benchmark samples and warmup");
        InventoryBenchmarkReport report = new InventoryBenchmarkReport();
        QuestData original = QuestReloadDelegate.INSTANCE.getData();
        QuestTestCleanup.add(helper, () -> QuestReloadDelegate.INSTANCE.reload(new QuestTestLoader(original),
                helper.getLevel().getServer().getResourceManager(), helper.getLevel().registryAccess()));
        List<QuestTestScenario<?, ?>> players = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            players.add(new QuestTestScenario<>(helper, new ObjectiveAcknowledge(InventoryCriteriaFixture.id("benchmark-player-" + index))));
            InventoryBenchmarkNetworking.advertiseProgress(players.getLast().player);
        }
        InventoryTestCounters.registries = helper.getLevel().registryAccess();
        GameTestSequence sequence = helper.startSequence();
        for (InventoryWorkload workload : workloads()) {
            sequence.thenExecute(() -> run(helper, report, workload, players)).thenIdle(1)
                    .thenExecute(() -> tickProbe.run()).thenIdle(1).thenExecute(() -> {
                long[] ticks = helper.getLevel().getServer().getTickTimesNanos();
                report.tickNanos.put(workload.name(), ticks[Math.floorMod(helper.getLevel().getServer().getTickCount() - 1, ticks.length)]);
                report.write();
            });
        }
        sequence.thenSucceed();
    }

    List<InventoryWorkload> workloads() {
        List<InventoryWorkload> workloads = new ArrayList<>();
        for (int objectives : new int[]{0, 1, 25, 100, 250}) {
            workloads.add(new InventoryWorkload("exact-" + objectives, objectives, objectives, 0, "full", "exact", false, 1));
        }
        for (int bytes : new int[]{64, 1024, 8192}) {
            workloads.add(new InventoryWorkload("nbt-" + bytes, 100, 100, bytes, "full", "nbt", false, 1));
        }
        for (String layout : new String[]{"empty", "half", "none", "early", "late", "spread", "missing", "reordered"}) {
            workloads.add(new InventoryWorkload("layout-" + layout, 100, 100, 1024, layout, "nbt", false, 1));
        }
        workloads.add(new InventoryWorkload("presence", 100, 100, 1024, "full", "presence", false, 1));
        workloads.add(new InventoryWorkload("distinct", 100, 100, 1024, "full", "nbt", true, 1));
        workloads.add(new InventoryWorkload("eligibility", 250, 25, 1024, "full", "nbt", false, 1));
        workloads.add(new InventoryWorkload("nested", 100, 100, 1024, "none", "nested", false, 1));
        workloads.add(new InventoryWorkload("cheap-reject", 100, 100, 8192, "full", "reject", false, 1));
        workloads.add(new InventoryWorkload("tag-reject", 100, 100, 8192, "full", "tag", false, 1));
        workloads.add(new InventoryWorkload("mixed-enchantments", 100, 100, 1024, "full", "mixed", false, 1));
        workloads.add(new InventoryWorkload("same-tick-four-players", 100, 100, 8192, "full", "nbt", false, 4));
        if (Boolean.getBoolean("vuequests.tests.benchmarkLarge")) {
            workloads.add(new InventoryWorkload("nbt-32768", 100, 100, 32768, "full", "nbt", false, 1));
        }
        String selected = System.getProperty("vuequests.tests.benchmarkWorkload", "");
        if (!selected.isBlank()) {
            List<InventoryWorkload> matching = workloads.stream().filter(workload -> workload.name().equals(selected)).toList();
            if (matching.isEmpty()) {
                throw new IllegalArgumentException("Unknown inventory workload " + selected);
            }
            return matching;
        }
        return workloads;
    }

    void run(GameTestHelper helper, InventoryBenchmarkReport report, InventoryWorkload workload, List<QuestTestScenario<?, ?>> players) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        JsonObject json = criterion(workload);
        Runnable decode = () -> result = InventoryCriteriaFixture.decode(registries, json);
        report.measure(workload.name(), "codec-and-compilation", "first", 0, 1, decode);
        Criteria<ItemStack> criteria = InventoryCriteriaFixture.decode(registries, json);
        ComponentCondition<?> condition = ComponentCondition.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE),
                InventoryCriteriaFixture.customData(Math.max(64, workload.bytes())).get("value")).getOrThrow();
        Criterion<?> prepared = new Criterion<>(CriteriaTypes.DATA_COMPONENT, condition);
        Runnable compile = () -> result = new Criteria<>(CriteriaTarget.ITEM,
                prepared);
        ItemStack candidate = item(helper, workload, !workload.layout().equals("none"));
        Runnable matcher = () -> {
            int matches = 0;
            for (int index = 0; index < 128; index++) {
                if (criteria.meetsCriteria(candidate, CriteriaContext.UNCACHED)) {
                    matches++;
                }
            }
            result = matches;
        };
        report.measure(workload.name(), "matcher", "first", 0, 128, matcher);
        for (int index = 0; index < warmup; index++) {
            decode.run();
            compile.run();
        }
        for (int index = 0; index < warmup; index++) {
            matcher.run();
        }
        for (int index = 0; index < samples; index++) {
            report.measure(workload.name(), "codec-and-compilation", "warm", index, 1, decode);
            report.measure(workload.name(), "prepared-nbt-predicate-compilation", "warm", index, 1, compile);
            report.measure(workload.name(), "matcher", "warm", index, 128, matcher);
        }
        int target = workload.layout().equals("early") || workload.layout().equals("late") ? 5 : 100000;
        Map<UUID, Quest> quests = new LinkedHashMap<>();
        UUID section = InventoryCriteriaFixture.id("benchmark-section");
        UUID gateId = InventoryCriteriaFixture.id("benchmark-gate");
        Quest gate = new Quest(new QuestPosition(0, 0), new QuestDisplay("", "", "", Items.BOOK, ""), section, gateId,
                List.of(new ObjectiveAcknowledge(InventoryCriteriaFixture.id("benchmark-gate-objective"))), List.of(), List.of());
        quests.put(gateId, gate);
        List<ObjectiveCollectItem> objectives = new ArrayList<>();
        for (int index = 0; index < workload.loaded(); index++) {
            Criteria<ItemStack> selected = workload.distinct() ? InventoryCriteriaFixture.decode(registries,
                    InventoryCriteriaFixture.group("and", json, InventoryCriteriaFixture.group("or",
                            InventoryCriteriaFixture.exact("minecraft:diamond"), namespace("benchmark" + index)))) : criteria;
            ObjectiveCollectItem objective = new ObjectiveCollectItem(InventoryCriteriaFixture.id("benchmark-objective-" + index), selected, target);
            objectives.add(objective);
            UUID id = InventoryCriteriaFixture.id("benchmark-quest-" + index);
            quests.put(id, new Quest(new QuestPosition(0, 0), gate.display(), section, id, List.of(objective), List.of(),
                    index < workload.eligible() ? List.of() : List.of(gateId)));
        }
        QuestData data = new QuestData(Map.of(), quests);
        players.get(0).publish(data);
        List<QuestTestScenario<?, ?>> active = players.subList(0, workload.players());
        for (QuestTestScenario<?, ?> player : active) {
            fill(helper, player.player, workload);
            reset(player);
        }
        Runnable dispatch = () -> {
            for (QuestTestScenario<?, ?> player : active) {
                ObjectiveContext context = ObjectiveContext.createContext(player.player.level())
                        .withParameter(ObjectiveContext.PLAYER, player.player).build();
                result = data.handleQuestTriggerChanges(player.user, QuestObjectiveTypes.COLLECT_ITEM, context);
            }
        };
        Runnable refresh = () -> active.forEach(player -> QuestScreenOpenedPayload.INSTANCE.handle(player.player));
        Runnable sync = () -> active.forEach(player -> QuestBenchmarkAccess.syncProgress(player.player));
        report.measure(workload.name(), "collect-dispatch", "first", 0, 1, dispatch);
        for (int index = 0; index < warmup + samples; index++) {
            active.forEach(this::reset);
            if (index < warmup) {
                dispatch.run();
            } else {
                report.measure(workload.name(), "collect-dispatch", "warm", index - warmup, 1, dispatch);
            }
        }
        for (int index = 0; index < samples; index++) {
            active.forEach(this::reset);
            report.measure(workload.name(), "full-refresh-changed", "warm", index, 1, refresh);
            report.measure(workload.name(), "full-refresh-unchanged", "warm", index, 1, refresh);
            report.measure(workload.name(), "progress-sync", "warm", index, 1, sync);
            report.measure(workload.name(), "idle-no-refresh", "warm", index, 1, () -> result = active.size());
            active.forEach(player -> InventoryBenchmarkNetworking.drain(player.channel));
        }
        int bytes = workload.bytes() == 0 ? 0 : InventoryCriteriaFixture.encodedBytes(InventoryCriteriaFixture.payload(workload.bytes(), false, false));
        active.forEach(this::reset);
        report.replay(workload, "collect-dispatch", bytes, dispatch);
        long expectedChecks = InventoryTestCounters.matches;
        long expectedExtractions = InventoryTestCounters.customDataExtractions;
        helper.assertTrue(workload.eligible() == 0 || workload.layout().equals("empty") || expectedChecks > 0, "nonempty workload evaluated");
        if (workload.tree().equals("nbt")) {
            int slots = active.getFirst().player.getInventory().getContainerSize();
            int extracted = switch (workload.layout()) {
                case "empty", "missing" -> 0;
                case "early" -> 1;
                case "half" -> slots / 2;
                default -> slots;
            };
            helper.assertValueEqual(expectedExtractions, (long) extracted * active.size(), "one extraction per visited custom-data component across objectives");
            helper.assertValueEqual(InventoryTestCounters.nbtChecks, expectedExtractions * workload.eligible(), "every eligible objective still compares its own expected data");
        } else if (List.of("exact", "presence", "reject", "tag").contains(workload.tree())) {
            helper.assertValueEqual(expectedExtractions, 0L, "simple criteria avoid custom-data extraction");
        }
        active.forEach(this::reset);
        report.replay(workload, "full-refresh-changed", bytes, refresh);
        if (expectedProgressForPackets(workload)) {
            helper.assertValueEqual(InventoryTestCounters.packets, (long) active.size(), "changed refresh sends progress");
            helper.assertTrue(InventoryTestCounters.packetBytes > 0, "progress payload encoded");
        }
        report.replay(workload, "full-refresh-unchanged", bytes, refresh);
        helper.assertValueEqual(InventoryTestCounters.packets, 0L, "unchanged refresh stays quiet");
        active.forEach(this::reset);
        report.replay(workload, "collect-repeat", bytes, dispatch);
        helper.assertValueEqual(InventoryTestCounters.matches, expectedChecks, "reset preserves matcher workload");
        helper.assertValueEqual(InventoryTestCounters.customDataExtractions, expectedExtractions, "each refresh extracts its own data");
        int occupied = workload.layout().equals("empty") ? 0 : workload.layout().equals("half")
                ? active.get(0).player.getInventory().getContainerSize() / 2 : active.get(0).player.getInventory().getContainerSize();
        int expectedProgress = switch (workload.layout()) {
            case "empty", "none", "missing" -> 0;
            case "early", "late" -> 5;
            case "spread" -> occupied;
            default -> occupied * 5;
        };
        if (workload.tree().equals("reject") || workload.tree().equals("tag")) {
            expectedProgress = 0;
        }
        if (!objectives.isEmpty() && workload.eligible() > 0) {
            Integer progress = active.get(0).user.getObjectiveProgress(objectives.get(0)).getCurrentProgress();
            helper.assertValueEqual(progress == null ? 0 : progress, Math.min(target, expectedProgress), "fixture progress");
        }
        if (workload.name().equals("nbt-8192")) {
            ItemStack mutable = active.get(0).player.getInventory().getItem(0);
            for (int index = 0; index < samples; index++) {
                mutable.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(8192, false, index % 2 == 0)));
                active.forEach(this::reset);
                report.measure(workload.name(), "custom-data-mutation", "warm", index, 1, dispatch);
            }
            submission(helper, report, workload, players.get(0), criteria);
        }
        players.get(0).publish(data);
        for (QuestTestScenario<?, ?> player : active) {
            fill(helper, player.player, workload);
        }
        tickProbe = () -> {
            active.forEach(this::reset);
            refresh.run();
        };
    }

    JsonObject criterion(InventoryWorkload workload) {
        JsonObject heavy = InventoryCriteriaFixture.customData(Math.max(64, workload.bytes()));
        return switch (workload.tree()) {
            case "exact" -> InventoryCriteriaFixture.exact("minecraft:diamond");
            case "presence" -> InventoryCriteriaFixture.component("minecraft:custom_data");
            case "reject" -> InventoryCriteriaFixture.group("and", InventoryCriteriaFixture.exact("minecraft:emerald"), heavy);
            case "tag" -> {
                JsonObject tag = InventoryCriteriaFixture.exact("#minecraft:logs");
                tag.addProperty("type", "tag");
                yield InventoryCriteriaFixture.group("and", tag, heavy);
            }
            case "nested" -> InventoryCriteriaFixture.group("and", InventoryCriteriaFixture.group("or", heavy, heavy),
                    InventoryCriteriaFixture.group("not", InventoryCriteriaFixture.exact("minecraft:emerald")));
            case "mixed" -> InventoryCriteriaFixture.group("and", heavy, JsonParser.parseString("""
                    {"type":"and","value":[{"type":"durability","value":{"min":50}},
                    {"type":"data_component","value":{"component":"minecraft:enchantments","fields":[
                    {"path":["levels","minecraft:sharpness"],"equals":2}]}}]}
                    """));
            default -> InventoryCriteriaFixture.group("and", InventoryCriteriaFixture.exact("minecraft:diamond"), heavy);
        };
    }

    boolean expectedProgressForPackets(InventoryWorkload workload) {
        return workload.eligible() > 0 && !List.of("empty", "none", "missing").contains(workload.layout())
                && !List.of("reject", "tag").contains(workload.tree());
    }

    JsonObject namespace(String value) {
        JsonObject node = new JsonObject();
        node.addProperty("type", "namespace");
        node.addProperty("value", value);
        return node;
    }

    ItemStack item(GameTestHelper helper, InventoryWorkload workload, boolean match) {
        ItemStack stack = workload.bytes() == 0 || workload.layout().equals("missing") ? new ItemStack(Items.DIAMOND, 5)
                : InventoryCriteriaFixture.stack(workload.bytes(), workload.layout().equals("spread") ? 1 : 5, !match);
        if (workload.tree().equals("mixed")) {
            stack = ItemStack.CODEC.parse(helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE),
                    JsonParser.parseString("""
                            {"id":"minecraft:diamond_sword","count":5,"components":{"minecraft:enchantments":{"minecraft:sharpness":2}}}
                            """)).getOrThrow();
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(workload.bytes(), false, !match)));
        }
        if (workload.layout().equals("reordered")) {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(workload.bytes(), true, false)));
        }
        return stack;
    }

    void fill(GameTestHelper helper, ServerPlayer player, InventoryWorkload workload) {
        player.getInventory().clearContent();
        if (workload.layout().equals("empty")) {
            return;
        }
        int size = player.getInventory().getContainerSize();
        int occupied = workload.layout().equals("half") ? size / 2 : size;
        for (int slot = 0; slot < occupied; slot++) {
            boolean match = !workload.layout().equals("none") && (!workload.layout().equals("early") || slot == 0)
                    && (!workload.layout().equals("late") || slot == size - 1);
            ItemStack stack = item(helper, workload, match);
            player.getInventory().setItem(slot, stack);
        }
    }

    void reset(QuestTestScenario<?, ?> player) {
        player.user.getQuestObjectiveProgress().clear();
        player.user.getCompletedObjectives().clear();
        player.user.getCompletedQuests().clear();
    }

    void submission(GameTestHelper helper, InventoryBenchmarkReport report, InventoryWorkload workload,
                    QuestTestScenario<?, ?> player, Criteria<ItemStack> criteria) {
        ObjectiveSubmitItem objective = new ObjectiveSubmitItem(InventoryCriteriaFixture.id("benchmark-submit"), criteria, 5);
        UUID questId = InventoryCriteriaFixture.id("benchmark-submit-quest");
        Quest quest = new Quest(new QuestPosition(0, 0), new QuestDisplay("", "", "", Items.BOOK, ""),
                InventoryCriteriaFixture.id("benchmark-section"), questId, List.of(objective), List.of(), List.of());
        Map<UUID, Quest> quests = new LinkedHashMap<>(QuestReloadDelegate.INSTANCE.getData().quests());
        quests.put(questId, quest);
        player.publish(new QuestData(Map.of(), quests));
        InteractQuestObjectivePayload request = new InteractQuestObjectivePayload(questId, objective.getObjectiveId());
        Runnable submit = () -> result = request.handle(player.player);
        ItemStack partial = InventoryCriteriaFixture.stack(8192, 2, false);
        ItemStack complete = InventoryCriteriaFixture.stack(8192, 7, false);
        for (int index = 0; index < samples + warmup; index++) {
            reset(player);
            player.player.getInventory().clearContent();
            player.player.getInventory().setItem(35, partial.copy());
            if (index < warmup) {
                submit.run();
                continue;
            }
            report.measure(workload.name(), "submit-partial", "warm", index - warmup, 1, submit);
            player.player.getInventory().setItem(35, complete.copy());
            report.measure(workload.name(), "submit-completion", "warm", index - warmup, 1, submit);
            report.measure(workload.name(), "submit-repeat-rejected", "warm", index - warmup, 1, submit);
            report.measure(workload.name(), "submit-followup-refresh", "warm", index - warmup, 1, player::openMenu);
            report.measure(workload.name(), "submit-progress-sync", "warm", index - warmup, 1,
                    () -> QuestBenchmarkAccess.syncProgress(player.player));
            helper.assertTrue(player.user.hasCompletedQuest(quest), "submission completes quest");
            helper.assertValueEqual(player.player.getInventory().getItem(35).getCount(), 4, "submission consumes target only");
            InventoryBenchmarkNetworking.drain(player.channel);
        }
    }
}
