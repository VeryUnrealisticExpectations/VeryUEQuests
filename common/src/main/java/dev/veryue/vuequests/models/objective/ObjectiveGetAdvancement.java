package dev.veryue.vuequests.models.objective;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.vuequests.models.ObjectiveContext;
import dev.veryue.vuequests.models.QuestObjectiveProgress;
import dev.veryue.vuequests.models.User;
import dev.veryue.vuequests.models.criteria.Criteria;
import dev.veryue.vuequests.models.criteria.CriteriaTarget;
import dev.veryue.vuequests.registry.QuestObjectiveTypes;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

public class ObjectiveGetAdvancement extends BooleanQuestObjective<Identifier> {

    public static final MapCodec<ObjectiveGetAdvancement> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("objective_id").forGetter(ObjectiveGetAdvancement::getObjectiveId),
            Criteria.codec(CriteriaTarget.ADVANCEMENT).fieldOf("criteria").forGetter(ObjectiveGetAdvancement::getCriteria)
    ).apply(instance, ObjectiveGetAdvancement::new));

    private final Criteria<Identifier> criteria;

    public ObjectiveGetAdvancement(UUID objectiveId, Identifier advancement) {
        this(objectiveId, Criteria.exact(CriteriaTarget.ADVANCEMENT, advancement));
    }

    public ObjectiveGetAdvancement(UUID objectiveId, Criteria<Identifier> criteria) {
        super(objectiveId, criteria.exactId());
        this.criteria = criteria;
    }

    @Override
    public Criteria<Identifier> getCriteria() {
        return criteria;
    }

    @Override
    public void incrementObjectiveProgress(User user, QuestObjectiveProgress<Identifier, Boolean> objectiveProgress, ObjectiveContext context) {
        Identifier earned = context.getParamOrNull(ObjectiveContext.ADVANCEMENT);
        if (earned != null) {
            if (criteria.meetsCriteria(earned, context.matching())) {
                objectiveProgress.setCurrentProgress(true);
            }
            return;
        }

        ServerPlayer player = context.getParamOrNull(ObjectiveContext.PLAYER);
        if (player == null) {
            return;
        }
        Identifier exact = criteria.exactId();
        if (exact != null) {
            AdvancementHolder advancement = player.level().getServer().getAdvancements().get(exact);
            if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
                objectiveProgress.setCurrentProgress(true);
            }
            return;
        }
        for (AdvancementHolder advancement : player.level().getServer().getAdvancements().getAllAdvancements()) {
            if (criteria.meetsCriteria(advancement.id(), context.matching()) && player.getAdvancements().getOrStartProgress(advancement).isDone()) {
                objectiveProgress.setCurrentProgress(true);
                return;
            }
        }
    }

    @Override
    public ItemStack getIconStack() {
        return new ItemStack(Items.BOOK);
    }

    @Override
    public Component getActionText() {
        return Component.translatable("screen.vuequests.objective.advancement", criteria.description());
    }

    @Override
    public QuestObjectiveSerializer<Boolean> getType() {
        return QuestObjectiveTypes.ADVANCEMENT;
    }
}
