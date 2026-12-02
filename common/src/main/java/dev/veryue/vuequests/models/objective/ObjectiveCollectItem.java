package dev.veryue.vuequests.models.objective;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.vuequests.models.ObjectiveContext;
import dev.veryue.vuequests.models.QuestObjectiveProgress;
import dev.veryue.vuequests.models.User;
import dev.veryue.vuequests.models.criteria.Criteria;
import dev.veryue.vuequests.models.criteria.CriteriaTarget;
import dev.veryue.vuequests.registry.QuestObjectiveTypes;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;

public class ObjectiveCollectItem extends CountedQuestObjective<ItemStackTemplate> {
    public static final MapCodec<ObjectiveCollectItem> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("objective_id").forGetter(ObjectiveCollectItem::getObjectiveId),
            Criteria.codec(CriteriaTarget.ITEM).fieldOf("criteria").forGetter(ObjectiveCollectItem::getCriteria),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(ObjectiveCollectItem::getCount)
    ).apply(instance, ObjectiveCollectItem::new));

    private final Criteria<ItemStack> criteria;

    public ObjectiveCollectItem(UUID objectiveId, ItemStack stack) {
        this(objectiveId, stack, stack.getCount());
    }

    public ObjectiveCollectItem(UUID objectiveId, ItemStack stack, int count) {
        this(objectiveId, Criteria.exact(CriteriaTarget.ITEM, BuiltInRegistries.ITEM.getKey(stack.getItem())), count);
    }

    public ObjectiveCollectItem(UUID objectiveId, Criteria<ItemStack> criteria, int count) {
        super(objectiveId, exactItemTemplate(criteria, Items.CHEST), count);
        this.criteria = criteria;
    }

    @Override
    public Criteria<ItemStack> getCriteria() {
        return criteria;
    }

    @Deprecated
    public ObjectiveCollectItem(UUID objectiveId, Item ignoredIcon, ItemStack stack) {
        this(objectiveId, stack);
    }

    public ItemStack getStack() {
        return getValue().create();
    }

    @Override
    public ItemStack getIconStack() {
        return getValue().create();
    }

    @Override
    public List<ItemStack> getIconStacks() {
        return matchingItemIcons(criteria);
    }

    @Override
    public Component getActionText() {
        return Component.translatable("screen.vuequests.objective.collect", getCount(), criteria.description());
    }

    @Override
    public void incrementObjectiveProgress(User user, QuestObjectiveProgress<ItemStackTemplate, Integer> progress, ObjectiveContext context) {
        ServerPlayer player = context.getParamOrNull(ObjectiveContext.PLAYER);
        if (player == null) {
            return;
        }

        Inventory inventory = player.getInventory();
        int current = getProgressCount(progress.getCurrentProgress());
        int count = getCount();
        if (current >= count) {
            return;
        }

        int itemCount = 0;
        for (int slot = 0; slot < inventory.getContainerSize() && itemCount < count; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && criteria.meetsCriteria(stack, context.matching())) {
                itemCount += Math.min(count - itemCount, stack.getCount());
            }
        }
        if (itemCount > current) {
            progress.setCurrentProgress(itemCount);
        }
    }

    @Override
    public QuestObjectiveSerializer<Integer> getType() {
        return QuestObjectiveTypes.COLLECT_ITEM;
    }
}
