package dev.veryue.vuequests.models.criteria.nbt;

import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.EndTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;

public interface NbtValue {
    boolean sameValue(NbtValue other);

    static NbtValue prepare(Tag tag) {
        if (tag instanceof CompoundTag compound) {
            Map<String, NbtValue> values = new HashMap<>();
            for (Map.Entry<String, Tag> entry : compound.entrySet()) {
                values.put(entry.getKey(), prepare(entry.getValue()));
            }
            return new NbtCompoundValue(values);
        }
        if (tag instanceof CollectionTag collection) {
            NbtValue[] values = new NbtValue[collection.size()];
            for (int index = 0; index < values.length; index++) {
                values[index] = prepare(collection.get(index));
            }
            return new NbtSequenceValue(values);
        }
        if (tag instanceof NumericTag number) {
            boolean integral = tag.getId() >= Tag.TAG_BYTE && tag.getId() <= Tag.TAG_LONG;
            return new NbtNumberValue(integral, number.longValue(), number.doubleValue());
        }
        if (tag instanceof StringTag text) {
            return new NbtStringValue(text.value());
        }
        if (tag instanceof EndTag) {
            return NbtNullValue.INSTANCE;
        }
        throw new IllegalArgumentException("Unsupported NBT tag " + tag.getId());
    }
}

class NbtCompoundValue implements NbtValue {
    private final Map<String, NbtValue> values;
    private final String[] keys;
    private final NbtValue[] entries;

    NbtCompoundValue(Map<String, NbtValue> values) {
        this.values = values;
        keys = values.keySet().toArray(String[]::new);
        entries = new NbtValue[keys.length];
        for (int index = 0; index < keys.length; index++) {
            entries[index] = values.get(keys[index]);
        }
    }

    @Override
    public boolean sameValue(NbtValue other) {
        if (!(other instanceof NbtCompoundValue compound) || values.size() != compound.values.size()) {
            return false;
        }
        for (int index = 0; index < keys.length; index++) {
            NbtValue candidate = compound.values.get(keys[index]);
            if (candidate == null || !entries[index].sameValue(candidate)) {
                return false;
            }
        }
        return true;
    }
}

class NbtSequenceValue implements NbtValue {
    private final NbtValue[] values;

    NbtSequenceValue(NbtValue[] values) {
        this.values = values;
    }

    @Override
    public boolean sameValue(NbtValue other) {
        if (!(other instanceof NbtSequenceValue sequence) || values.length != sequence.values.length) {
            return false;
        }
        for (int index = 0; index < values.length; index++) {
            if (!values[index].sameValue(sequence.values[index])) {
                return false;
            }
        }
        return true;
    }
}

record NbtNumberValue(boolean integral, long integer, double decimal) implements NbtValue {
    @Override
    public boolean sameValue(NbtValue other) {
        if (!(other instanceof NbtNumberValue number)) {
            return false;
        }
        if (integral && number.integral) {
            return integer == number.integer;
        }
        return decimal == number.decimal || (Double.isNaN(decimal) && Double.isNaN(number.decimal));
    }
}

record NbtStringValue(String value) implements NbtValue {
    @Override
    public boolean sameValue(NbtValue other) {
        return other instanceof NbtStringValue text && value.equals(text.value);
    }
}

enum NbtNullValue implements NbtValue {
    INSTANCE;

    @Override
    public boolean sameValue(NbtValue other) {
        return other == INSTANCE;
    }
}
