package dev.veryue.vuequests.gametest;

import dev.veryue.vuequests.data.quest.QuestData;
import dev.veryue.vuequests.data.quest.QuestReloadDelegate;
import dev.veryue.vuequests.models.criteria.Criteria;
import dev.veryue.vuequests.models.criteria.nbt.CustomDataView;
import dev.veryue.vuequests.models.objective.ObjectiveCollectItem;
import dev.veryue.vuequests.models.objective.ObjectiveSubmitItem;
import dev.veryue.vuequests.models.quest.Quest;
import dev.veryue.vuequests.models.reward.RewardItem;
import dev.veryue.vuequests.testfixture.InventoryCriteriaFixture;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class QuestInventoryGameTests {
    @GameTest(maxTicks = 100)
    public void heavyCollectMutationAndMonotonicProgress(GameTestHelper helper) {
        Criteria<ItemStack> criteria = InventoryCriteriaFixture.heavy(helper.getLevel().registryAccess(), 8192);
        var scenario = new QuestTestScenario<>(helper, new ObjectiveCollectItem(
                InventoryCriteriaFixture.id("collect-correctness"), criteria, 5));
        scenario.player.getInventory().setItem(0, InventoryCriteriaFixture.stack(8192, 7, true));
        scenario.player.getInventory().setItem(1, new ItemStack(Items.DIAMOND, 7));
        scenario.openMenu();
        scenario.assertNoProgress();
        ItemStack mutable = InventoryCriteriaFixture.stack(8192, 2, false);
        helper.assertTrue((Object) mutable.get(DataComponents.CUSTOM_DATA) instanceof CustomDataView, "native custom-data projection is installed");
        scenario.player.getInventory().setItem(35, mutable);
        scenario.openMenu();
        scenario.assertProgress(2);
        helper.assertValueEqual(mutable.getCount(), 2, "collect retains matching items");
        mutable.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(8192, false, true)));
        scenario.openMenu();
        scenario.assertProgress(2);
        mutable.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(8192, true, false)));
        mutable.setCount(5);
        scenario.openMenu();
        scenario.assertComplete(5);
        helper.assertValueEqual(mutable.getCount(), 5, "collect does not consume");
        InventoryTestCounters.reset();
        InventoryTestCounters.selectedObjective = scenario.objective.getObjectiveId();
        InventoryTestCounters.selectedInventory = scenario.player.getInventory();
        InventoryTestCounters.start();
        try {
            scenario.openMenu();
        } finally {
            InventoryTestCounters.stop();
            InventoryTestCounters.selectedObjective = null;
            InventoryTestCounters.selectedInventory = null;
        }
        helper.assertValueEqual(InventoryTestCounters.matches, 0L, "completed objectives skip matching");
        helper.assertValueEqual(InventoryTestCounters.customDataExtractions, 0L, "completed objectives skip extraction");
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void heavySubmitPartialConsumptionAndReward(GameTestHelper helper) {
        Criteria<ItemStack> criteria = InventoryCriteriaFixture.heavy(helper.getLevel().registryAccess(), 8192);
        RewardItem reward = new RewardItem(InventoryCriteriaFixture.id("heavy-reward"), new ItemStack(Items.EMERALD, 3));
        var scenario = new QuestTestScenario<>(helper, new ObjectiveSubmitItem(
                InventoryCriteriaFixture.id("submit-correctness"), criteria, 5), List.of(reward));
        scenario.player.getInventory().setItem(0, InventoryCriteriaFixture.stack(8192, 7, true));
        scenario.player.getInventory().setItem(1, new ItemStack(Items.DIAMOND, 7));
        scenario.player.getInventory().setItem(2, InventoryCriteriaFixture.stack(8192, 2, false));
        helper.assertFalse(scenario.claim(reward), "early reward rejected");
        scenario.openMenu();
        helper.assertTrue(scenario.interact(), "partial submission");
        scenario.assertProgress(2);
        helper.assertTrue(scenario.player.getInventory().getItem(2).isEmpty(), "matching stack consumed");
        scenario.player.getInventory().setItem(35, InventoryCriteriaFixture.stack(8192, 7, false));
        helper.assertTrue(scenario.interact(), "final submission");
        scenario.assertComplete(5);
        helper.assertValueEqual(scenario.player.getInventory().getItem(35).getCount(), 4, "only remaining target consumed");
        helper.assertValueEqual(scenario.player.getInventory().getItem(0).getCount(), 7, "wrong NBT retained");
        helper.assertValueEqual(scenario.player.getInventory().getItem(1).getCount(), 7, "missing component retained");
        InventoryTestCounters.reset();
        InventoryTestCounters.selectedInventory = scenario.player.getInventory();
        InventoryTestCounters.start();
        try {
            helper.assertFalse(scenario.interact(), "completed submit rejected");
        } finally {
            InventoryTestCounters.stop();
            InventoryTestCounters.selectedInventory = null;
        }
        helper.assertValueEqual(InventoryTestCounters.slots, 0L, "completed submit skips inventory");
        helper.assertTrue(scenario.claim(reward), "item reward delivered");
        helper.assertFalse(scenario.claim(reward), "repeat claim rejected");
        helper.assertValueEqual(scenario.player.getInventory().countItem(Items.EMERALD), 3, "reward delivered once");
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void blockedObjectivesSkipInventory(GameTestHelper helper) {
        Criteria<ItemStack> criteria = InventoryCriteriaFixture.heavy(helper.getLevel().registryAccess(), 1024);
        var collect = new QuestTestScenario<>(helper, new ObjectiveCollectItem(
                InventoryCriteriaFixture.id("blocked-collect"), criteria, 5));
        var submit = new QuestTestScenario<>(helper, new ObjectiveSubmitItem(
                InventoryCriteriaFixture.id("blocked-submit"), criteria, 5));
        QuestData current = QuestReloadDelegate.INSTANCE.getData();
        Map<UUID, Quest> quests = new HashMap<>(current.quests());
        Quest original = submit.quest;
        quests.put(original.questId(), new Quest(original.position(), original.display(), original.sectionUUID(),
                original.questId(), original.objectives(), original.rewards(), List.of(collect.quest.questId())));
        submit.publish(new QuestData(current.sections(), quests));
        submit.player.getInventory().setItem(0, InventoryCriteriaFixture.stack(1024, 10, false));
        InventoryTestCounters.reset();
        InventoryTestCounters.selectedInventory = submit.player.getInventory();
        InventoryTestCounters.start();
        try {
            helper.assertFalse(submit.interact(), "blocked submit rejected");
        } finally {
            InventoryTestCounters.stop();
            InventoryTestCounters.selectedInventory = null;
        }
        helper.assertValueEqual(InventoryTestCounters.slots, 0L, "blocked submit skips inventory");
        helper.assertValueEqual(submit.player.getInventory().getItem(0).getCount(), 10, "blocked submit retains items");
        Quest blockedCollect = new Quest(collect.quest.position(), collect.quest.display(), collect.quest.sectionUUID(),
                collect.quest.questId(), collect.quest.objectives(), collect.quest.rewards(), List.of(submit.quest.questId()));
        quests.put(collect.quest.questId(), blockedCollect);
        quests.put(submit.quest.questId(), original);
        collect.publish(new QuestData(current.sections(), quests));
        InventoryTestCounters.reset();
        InventoryTestCounters.selectedObjective = collect.objective.getObjectiveId();
        InventoryTestCounters.selectedInventory = collect.player.getInventory();
        InventoryTestCounters.start();
        try {
            collect.openMenu();
        } finally {
            InventoryTestCounters.stop();
            InventoryTestCounters.selectedObjective = null;
            InventoryTestCounters.selectedInventory = null;
        }
        helper.assertValueEqual(InventoryTestCounters.matches, 0L, "blocked collect skips matching");
        helper.assertValueEqual(InventoryTestCounters.customDataExtractions, 0L, "blocked collect skips extraction");
        helper.succeed();
    }
}
