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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

public class ObjectiveTravelDimension extends BooleanQuestObjective<Identifier> {
    public static final MapCodec<ObjectiveTravelDimension> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("objective_id").forGetter(ObjectiveTravelDimension::getObjectiveId),
            Criteria.codec(CriteriaTarget.DIMENSION).fieldOf("criteria").forGetter(ObjectiveTravelDimension::getCriteria)
    ).apply(instance, ObjectiveTravelDimension::new));

    private final Criteria<Identifier> criteria;

    public ObjectiveTravelDimension(UUID objectiveId, Identifier dimension) {
        this(objectiveId, Criteria.exact(CriteriaTarget.DIMENSION, dimension));
    }

    public ObjectiveTravelDimension(UUID objectiveId, Criteria<Identifier> criteria) {
        super(objectiveId, criteria.exactId());
        this.criteria = criteria;
    }

    @Override
    public Criteria<Identifier> getCriteria() {
        return criteria;
    }

    @Override
    public ItemStack getIconStack() {
        return new ItemStack(Items.OBSIDIAN);
    }

    @Override
    public Component getActionText() {
        return Component.translatable("screen.vuequests.objective.dimension", criteria.description());
    }

    @Override
    public void incrementObjectiveProgress(User user, QuestObjectiveProgress<Identifier, Boolean> progress, ObjectiveContext context) {
        if (criteria.meetsCriteria(context.getLevel().dimension().identifier(), context.matching())) {
            progress.setCurrentProgress(true);
        }
    }

    @Override
    public QuestObjectiveSerializer<Boolean> getType() {
        return QuestObjectiveTypes.TRAVEL_DIMENSION;
    }
}
