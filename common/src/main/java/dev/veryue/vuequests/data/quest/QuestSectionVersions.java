package dev.veryue.vuequests.data.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.veryue.vuequests.models.quest.Section;
import net.minecraft.resources.RegistryOps;

import java.util.function.Function;

public class QuestSectionVersions {
    public static final int CURRENT = 1;
    public static final String FIELD = "data_version";
    public static final Codec<Section> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(CURRENT, CURRENT).fieldOf(FIELD).forGetter(section -> CURRENT),
            Section.MAP_CODEC.forGetter(Function.identity())
    ).apply(instance, (version, section) -> section));

    public static int version(JsonElement section) {
        JsonElement value = section.getAsJsonObject().get(FIELD);
        if (value == null) {
            return 0;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Section data_version must be a supported integer.");
        }
        int version;
        try {
            version = value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Section data_version must be a supported integer.", exception);
        }
        if (version < 0 || version > CURRENT) {
            throw new IllegalArgumentException("Unsupported section data_version " + version + " (current: " + CURRENT + ").");
        }
        return version;
    }

    public static boolean current(JsonElement section) {
        return version(section) == CURRENT;
    }

    public static JsonObject encode(RegistryOps<JsonElement> ops, Section section) {
        return CODEC.encodeStart(ops, section).getOrThrow(IllegalArgumentException::new).getAsJsonObject();
    }

    public static String requiredMod(JsonElement section) {
        return Section.MOD_LOADED_CODEC.codec().parse(JsonOps.INSTANCE, section).getOrThrow(IllegalArgumentException::new);
    }

}
