package dev.veryue.vuequests.data.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.DSL.TypeReference;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;

public class QuestSectionDataFixer {
    static final TypeReference SECTION = () -> "vuequests:section";
    static final TypeReference QUEST = () -> "vuequests:quest";
    static final TypeReference OBJECTIVE = () -> "vuequests:objective";
    private static final DataFixer FIXER = createFixer();

    private static DataFixer createFixer() {
        DataFixerBuilder builder = new DataFixerBuilder(QuestSectionVersions.CURRENT);
        builder.addSchema(0, QuestSectionSchema::new);
        Schema criteriaSchema = builder.addSchema(1, Schema::new);
        builder.addFixer(new QuestObjectiveCriteriaFix(criteriaSchema));
        return builder.build().fixer();
    }

    public static JsonObject upgrade(JsonObject source) {
        int version = QuestSectionVersions.version(source);
        if (version == QuestSectionVersions.CURRENT) {
            return source;
        }

        var section = FIXER.update(SECTION, new Dynamic<JsonElement>(JsonOps.INSTANCE, source), version, QuestSectionVersions.CURRENT);
        return section.set(QuestSectionVersions.FIELD, section.createInt(QuestSectionVersions.CURRENT)).getValue().getAsJsonObject();
    }
}
