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
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.jetbrains.annotations.Nullable;
import java.util.UUID;

public class ObjectiveSlayEntity extends CountedQuestObjective<EntityType<?>> {

    public static final MapCodec<ObjectiveSlayEntity> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("objective_id").forGetter(ObjectiveSlayEntity::getObjectiveId),
            Criteria.codec(CriteriaTarget.ENTITY).fieldOf("criteria").forGetter(ObjectiveSlayEntity::getCriteria),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(ObjectiveSlayEntity::getCount)
    ).apply(instance, ObjectiveSlayEntity::new));

    private final Criteria<EntityType<?>> criteria;

    public ObjectiveSlayEntity(UUID objectiveId, EntityType<?> entityType) {
        this(objectiveId, entityType, 1);
    }

    public ObjectiveSlayEntity(UUID objectiveId, EntityType<?> entityType, int count) {
        this(objectiveId, Criteria.exact(CriteriaTarget.ENTITY, BuiltInRegistries.ENTITY_TYPE.getKey(entityType)), count);
    }

    public ObjectiveSlayEntity(UUID objectiveId, Criteria<EntityType<?>> criteria, int count) {
        super(objectiveId, criteria.exactId() == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(criteria.exactId()).orElse(null), count);
        this.criteria = criteria;
    }

    @Override
    public Criteria<EntityType<?>> getCriteria() {
        return criteria;
    }

    @Deprecated
    public ObjectiveSlayEntity(UUID objectiveId, Item ignoredIcon, EntityType<?> entityType) {
        this(objectiveId, entityType);
    }

    @Nullable
    public EntityType<?> getEntityType() {
        return getValue();
    }

    @Override
    public ItemStack getIconStack() {
        return new ItemStack(Items.IRON_SWORD);
    }

    @Override
    public Component getActionText() {
        return Component.translatable("screen.vuequests.objective.slay", getCount(), criteria.description());
    }

    @Override
    public void incrementObjectiveProgress(User user, QuestObjectiveProgress<EntityType<?>, Integer> objectiveProgress, ObjectiveContext context) {
        Entity entity = context.getParamOrNull(ObjectiveContext.ENTITY);
        int currentProgress = getProgressCount(objectiveProgress.getCurrentProgress());
        if (entity != null && currentProgress < getCount() && criteria.meetsCriteria(entity.getType(), context.matching())) {
            objectiveProgress.setCurrentProgress(currentProgress + 1);
        }
    }

    @Override
    public QuestObjectiveSerializer<Integer> getType() {
        return QuestObjectiveTypes.ENTITY;
    }
}
