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
import net.minecraft.world.level.biome.Biome;

import java.util.UUID;

public class ObjectiveTravelBiome extends BooleanQuestObjective<ResourceLocation> {
    public static final MapCodec<ObjectiveTravelBiome> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("objective_id").forGetter(ObjectiveTravelBiome::getObjectiveId),
            Criteria.codec(CriteriaTarget.BIOME).fieldOf("criteria").forGetter(ObjectiveTravelBiome::getCriteria)
    ).apply(instance, ObjectiveTravelBiome::new));

    private final Criteria<Holder<Biome>> criteria;

    public ObjectiveTravelBiome(UUID objectiveId, ResourceLocation biome) {
        this(objectiveId, Criteria.exact(CriteriaTarget.BIOME, biome));
    }

    public ObjectiveTravelBiome(UUID objectiveId, Criteria<Holder<Biome>> criteria) {
        super(objectiveId, criteria.exactId());
        this.criteria = criteria;
    }

    @Override
    public Criteria<Holder<Biome>> getCriteria() {
        return criteria;
    }

    @Override
    public ItemStack getIconStack() {
        return new ItemStack(Items.GRASS_BLOCK);
    }

    @Override
    public Component getActionText() {
        return Component.translatable("screen.vuequests.objective.biome", criteria.description());
    }

    @Override
    public void incrementObjectiveProgress(User user, QuestObjectiveProgress<ResourceLocation, Boolean> progress, ObjectiveContext context) {
        ServerPlayer player = context.getParamOrNull(ObjectiveContext.PLAYER);
        if (player != null && criteria.meetsCriteria(context.getLevel().getBiome(player.blockPosition()))) {
            progress.setCurrentProgress(true);
        }
    }

    @Override
    public QuestObjectiveSerializer<Boolean> getType() {
        return QuestObjectiveTypes.TRAVEL_BIOME;
    }
}
