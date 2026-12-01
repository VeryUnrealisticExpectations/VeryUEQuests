package dev.veryue.vuequests.models.objective;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.vuequests.models.ObjectiveContext;
import dev.veryue.vuequests.models.QuestObjectiveProgress;
import dev.veryue.vuequests.models.User;
import dev.veryue.vuequests.models.criteria.Criteria;
import dev.veryue.vuequests.models.criteria.CriteriaTarget;
import dev.veryue.vuequests.registry.QuestObjectiveTypes;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.UUID;

public class ObjectiveTravelStructure extends BooleanQuestObjective<ResourceLocation> {
    public static final MapCodec<ObjectiveTravelStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("objective_id").forGetter(ObjectiveTravelStructure::getObjectiveId),
            Criteria.codec(CriteriaTarget.STRUCTURE).fieldOf("criteria").forGetter(ObjectiveTravelStructure::getCriteria)
    ).apply(instance, ObjectiveTravelStructure::new));

    private final Criteria<Holder<Structure>> criteria;

    public ObjectiveTravelStructure(UUID objectiveId, ResourceLocation structure) {
        this(objectiveId, Criteria.exact(CriteriaTarget.STRUCTURE, structure));
    }

    public ObjectiveTravelStructure(UUID objectiveId, Criteria<Holder<Structure>> criteria) {
        super(objectiveId, criteria.exactId());
        this.criteria = criteria;
    }

    @Override
    public Criteria<Holder<Structure>> getCriteria() {
        return criteria;
    }

    @Override
    public ItemStack getIconStack() {
        return new ItemStack(Items.STONE_BRICKS);
    }

    @Override
    public Component getActionText() {
        return Component.translatable("screen.vuequests.objective.structure", criteria.description());
    }

    @Override
    public void incrementObjectiveProgress(User user, QuestObjectiveProgress<ResourceLocation, Boolean> progress, ObjectiveContext context) {
        ServerPlayer player = context.getParamOrNull(ObjectiveContext.PLAYER);
        if (player == null) {
            return;
        }
        if (context.getLevel().structureManager().getStructureWithPieceAt(player.blockPosition(), criteria::meetsCriteria).isValid()) {
            progress.setCurrentProgress(true);
        }
    }

    @Override
    public QuestObjectiveSerializer<Boolean> getType() {
        return QuestObjectiveTypes.TRAVEL_STRUCTURE;
    }
}
