package dev.veryue.vuequests.models.criteria;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Optional;

public record ComponentFieldCheck(List<String> path, Optional<Dynamic<?>> expected, Optional<DoubleRange> range) {
    public static final Codec<ComponentFieldCheck> CODEC = RecordCodecBuilder.<ComponentFieldCheck>create(instance -> instance.group(
            Codec.STRING.listOf().fieldOf("path").forGetter(ComponentFieldCheck::path),
            Codec.PASSTHROUGH.optionalFieldOf("equals").forGetter(ComponentFieldCheck::expected),
            DoubleRange.codec(-Double.MAX_VALUE, Double.MAX_VALUE).optionalFieldOf("range").forGetter(ComponentFieldCheck::range)
    ).apply(instance, ComponentFieldCheck::new)).validate(ComponentFieldCheck::validate);

    private DataResult<ComponentFieldCheck> validate() {
        if (!validPath(path) || expected.isPresent() == range.isPresent()) {
            return DataResult.error(() -> "A component field needs one comparison and a valid path");
        }
        return DataResult.success(this);
    }

    static boolean validPath(List<String> path) {
        return path.size() <= 16 && path.stream().noneMatch(String::isBlank);
    }

    public Component describe(String label) {
        String comparison = range.map(bounds -> bounds.format("")).orElseGet(() -> {
            JsonElement value = expected.orElseThrow().convert(JsonOps.INSTANCE).getValue();
            return "= " + (value.isJsonPrimitive() ? value.getAsString() : value.toString());
        });
        return Component.literal(label + " " + comparison);
    }
}
