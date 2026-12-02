package dev.veryue.vuequests.models.objective;

import dev.veryue.vuequests.models.criteria.CriteriaContext;
import com.mojang.serialization.Codec;
import dev.veryue.vuequests.VeryUERegistries;
import dev.veryue.vuequests.models.ObjectiveContext;
import dev.veryue.vuequests.models.QuestObjectiveProgress;
import dev.veryue.vuequests.models.User;
import dev.veryue.vuequests.models.criteria.Criteria;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public abstract class QuestObjective<T, TYPE> {

    public static final Codec<QuestObjective<?, ?>> CODEC = Codec.lazyInitialized(() -> VeryUERegistries.QUEST_OBJECTIVE_TYPES
            .byNameCodec()
            .dispatch("type", QuestObjective::getType, QuestObjectiveSerializer::codec));

    private final UUID objectiveId;
    private final T value;

    public QuestObjective(UUID objectiveId, T value) {
        this.objectiveId = objectiveId;
        this.value = value;
    }

    @Deprecated
    public QuestObjective(UUID objectiveId, Item ignoredIcon, T value) {
        this(objectiveId, value);
    }

    public UUID getObjectiveId() {
        return objectiveId;
    }

    public Item getIcon() {
        return getIconStack().getItem();
    }

    public ItemStack getIconStack() {
        return new ItemStack(Items.PAPER);
    }

    public List<ItemStack> getIconStacks() {
        return List.of(getIconStack());
    }

    protected static ItemStackTemplate exactItemTemplate(Criteria<ItemStack> criteria, Item fallback) {
        Identifier id = criteria.exactId();
        Item item = id == null ? fallback : BuiltInRegistries.ITEM.getOptional(id).orElse(fallback);
        return new ItemStackTemplate(item);
    }

    protected List<ItemStack> matchingItemIcons(Criteria<ItemStack> criteria) {
        if (criteria.exactId() != null) {
            return List.of(getIconStack());
        }
        List<ItemStack> matching = BuiltInRegistries.ITEM.stream()
                .map(Item::getDefaultInstance)
                .filter(stack -> !stack.isEmpty() && criteria.meetsCriteria(stack, CriteriaContext.UNCACHED))
                .toList();
        return matching.isEmpty() ? List.of(getIconStack()) : matching;
    }

    public Component getActionText() {
        return Component.translatable("screen.vuequests.objective.generic", getIconStack().getHoverName());
    }

    public Component getProgressText(@Nullable User user) {
        return progressText(user, false);
    }

    public Component getIconLabel(@Nullable User user) {
        return progressText(user, true);
    }

    private Component progressText(@Nullable User user, boolean iconLabel) {
        QuestObjectiveProgress<T, TYPE> progress = user == null ? null : user.getObjectiveProgress(this);
        boolean complete = isComplete(user, progress);
        TYPE currentProgress = progress == null ? null : progress.getCurrentProgress();
        MutableComponent text = iconLabel ? formatIconLabel(currentProgress, complete) : formatProgress(currentProgress, complete);
        return text.withStyle(complete ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
    }

    public double getProgressFraction(@Nullable User user) {
        QuestObjectiveProgress<T, TYPE> progress = user == null ? null : user.getObjectiveProgress(this);
        return isComplete(user, progress) ? 1 : Mth.clamp(formatProgressFraction(progress == null ? null : progress.getCurrentProgress()), 0, 1);
    }

    private boolean isComplete(@Nullable User user, @Nullable QuestObjectiveProgress<T, TYPE> progress) {
        return user != null && (user.hasCompletedObjective(this) || (progress != null && progress.isComplete(this)));
    }

    protected double formatProgressFraction(@Nullable TYPE progress) {
        return 0;
    }

    protected MutableComponent formatIconLabel(@Nullable TYPE progress, boolean complete) {
        return formatProgress(progress, complete);
    }

    protected MutableComponent formatProgress(@Nullable TYPE progress, boolean complete) {
        return Component.translatable(complete ? "screen.vuequests.progress.done" : "screen.vuequests.progress.pending");
    }

    public T getValue() {
        return value;
    }

    @Nullable
    public Criteria<?> getCriteria() {
        return null;
    }

    public boolean hasBroadCriteria() {
        Criteria<?> criteria = getCriteria();
        return criteria != null && criteria.exactId() == null;
    }

    public boolean requiresInteraction() {
        return false;
    }

    public abstract void incrementObjectiveProgress(User user, QuestObjectiveProgress<T, TYPE> objectiveProgress, ObjectiveContext context);

    public abstract boolean isComplete(QuestObjectiveProgress<T, TYPE> progress);

    public abstract QuestObjectiveSerializer<TYPE> getType();
}
