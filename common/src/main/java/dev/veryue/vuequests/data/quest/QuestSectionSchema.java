package dev.veryue.vuequests.data.quest;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.templates.TypeTemplate;

import java.util.Map;
import java.util.function.Supplier;

public class QuestSectionSchema extends Schema {
    public QuestSectionSchema(int versionKey, Schema parent) {
        super(versionKey, parent);
    }

    @Override
    public void registerTypes(Schema schema, Map<String, Supplier<TypeTemplate>> entities,
                              Map<String, Supplier<TypeTemplate>> blockEntities) {
        // DataFixerUpper builds a type family from at least one entry point.
        schema.registerType(true, QuestSectionDataFixer.SECTION,
                () -> DSL.optionalFields("quests", DSL.list(QuestSectionDataFixer.QUEST.in(schema))));
        schema.registerType(false, QuestSectionDataFixer.QUEST,
                () -> DSL.optionalFields("objectives", DSL.list(QuestSectionDataFixer.OBJECTIVE.in(schema))));
        schema.registerType(false, QuestSectionDataFixer.OBJECTIVE, DSL::remainder);
    }

    @Override
    public Map<String, Supplier<TypeTemplate>> registerEntities(Schema schema) {
        return Map.of();
    }

    @Override
    public Map<String, Supplier<TypeTemplate>> registerBlockEntities(Schema schema) {
        return Map.of();
    }
}
