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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;

public class ObjectiveSubmitItem extends CountedQuestObjective<ItemStackTemplate> {
    public static final MapCodec<ObjectiveSubmitItem> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("objective_id").forGetter(ObjectiveSubmitItem::getObjectiveId),
            Criteria.codec(CriteriaTarget.ITEM).fieldOf("criteria").forGetter(ObjectiveSubmitItem::getCriteria),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(ObjectiveSubmitItem::getCount)
    ).apply(instance, ObjectiveSubmitItem::new));

    private final Criteria<ItemStack> criteria;

    public ObjectiveSubmitItem(UUID objectiveId, ItemStack stack, int count) {
        this(objectiveId, Criteria.exact(CriteriaTarget.ITEM, BuiltInRegistries.ITEM.getKey(stack.getItem())), count);
    }

    public ObjectiveSubmitItem(UUID objectiveId, Criteria<ItemStack> criteria, int count) {
        super(objectiveId, exactItemTemplate(criteria, Items.HOPPER), count);
        this.criteria = criteria;
    }

    @Override
    public Criteria<ItemStack> getCriteria() {
        return criteria;
    }

    @Override
    public boolean requiresInteraction() {
        return true;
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
        return Component.translatable("screen.vuequests.objective.submit", getCount(), criteria.description());
    }

    @Override
    public void incrementObjectiveProgress(User user, QuestObjectiveProgress<ItemStackTemplate, Integer> progress, ObjectiveContext context) {
        ServerPlayer player = context.getParamOrNull(ObjectiveContext.PLAYER);
        if (player == null || !getObjectiveId().equals(context.getParamOrNull(ObjectiveContext.INTERACTION))) {
            return;
        }

        Inventory inventory = player.getInventory();
        int current = Math.max(0, getProgressCount(progress.getCurrentProgress()));
        int submitted = current;
        for (int slot = 0; slot < inventory.getContainerSize() && submitted < getCount(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && criteria.meetsCriteria(stack, context.matching())) {
                int taken = Math.min(getCount() - submitted, stack.getCount());
                stack.shrink(taken);
                submitted += taken;
            }
        }
        if (submitted > current) {
            progress.setCurrentProgress(submitted);
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    @Override
    public QuestObjectiveSerializer<Integer> getType() {
        return QuestObjectiveTypes.SUBMIT_ITEM;
    }
}
