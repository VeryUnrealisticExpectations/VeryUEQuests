package dev.veryue.vuequests.data.quest;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFix;
import com.mojang.datafixers.TypeRewriteRule;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.datafix.fixes.AbstractArrowPickupFix;

import java.util.Map;
import java.util.Optional;

public class QuestObjectiveCriteriaFix extends DataFix {
    private static final Codec<Integer> STACK_COUNT = ExtraCodecs.intRange(1, 99).orElse(1);
    private static final Map<String, String> TARGET_FIELDS = Map.of(
            "vuequests:collect_item", "item", "vuequests:submit_item", "item",
            "vuequests:entity", "entity", "vuequests:advancement", "advancement",
            "vuequests:travel_biome", "biome", "vuequests:travel_structure", "structure",
            "vuequests:travel_dimension", "dimension", "vuequests:travel_coordinates", "dimension",
            "vuequests:statistic", "statistic");

    public QuestObjectiveCriteriaFix(Schema outputSchema) {
        super(outputSchema, false);
    }

    @Override
    protected TypeRewriteRule makeRule() {
        return fixTypeEverywhereTyped("QuestObjectiveCriteriaFix", getInputSchema().getType(QuestSectionDataFixer.OBJECTIVE),
                typed -> typed.update(DSL.remainderFinder(), QuestObjectiveCriteriaFix::addCriteria));
    }

    public static String previousTargetField(String objectiveType) {
        return TARGET_FIELDS.get(objectiveType);
    }

    private static <T> Dynamic<T> addCriteria(Dynamic<T> objective) {
        String field = previousTargetField(objective.get("type").asString(""));
        if (field == null) {
            return objective;
        }

        Optional<Dynamic<T>> previousTarget = objective.get(field).result();
        boolean hasCriteria = objective.get("criteria").result().isPresent();
        if (hasCriteria && previousTarget.isEmpty()) {
            return objective;
        }

        String context = "Objective " + objective.get("objective_id").asString("(unknown)") + ": ";
        if (hasCriteria) {
            throw new IllegalArgumentException(context + "Both criteria and the older target field " + field + " are present.");
        }

        var target = previousTarget.orElseThrow(() -> new IllegalArgumentException(context + "Missing objective target " + field));
        if (field.equals("item") && target.asString().result().isEmpty()) {
            Optional<Dynamic<T>> count = target.get("count").result();
            if (objective.get("count").result().isEmpty() && count.isPresent()) {
                int value = STACK_COUNT.parse(target.getOps(), count.get().getValue()).getOrThrow();
                objective = objective.set("count", objective.createInt(value));
            }
            target = target.get("id").result().orElseThrow(() -> new IllegalArgumentException(context + "Missing item ID"));
        }

        String id = target.asString().getOrThrow(message -> new IllegalArgumentException(context + "Invalid registry ID in " + field + ": " + message));
        ResourceLocation exact = ResourceLocation.read(id).getOrThrow(message -> new IllegalArgumentException(context + message));
        var criteria = objective.createMap(Map.of(
                objective.createString("type"), objective.createString("exact"),
                objective.createString("value"), objective.createString(exact.toString())));
        return objective.remove(field).set("criteria", criteria);
    }
}
