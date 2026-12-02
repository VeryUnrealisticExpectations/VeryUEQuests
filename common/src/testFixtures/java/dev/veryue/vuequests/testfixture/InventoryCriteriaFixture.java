package dev.veryue.vuequests.testfixture;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.models.criteria.Criteria;
import dev.veryue.vuequests.models.criteria.CriteriaTarget;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.UUID;

public class InventoryCriteriaFixture {
    public static final long SEED = 2631201L;
    public static final int DEPTH = 4;

    public static UUID id(String name) {
        return UUID.nameUUIDFromBytes((SEED + ":" + name).getBytes(StandardCharsets.UTF_8));
    }

    public static CompoundTag payload(int bytes, boolean reversed, boolean mismatch) {
        CompoundTag result = new CompoundTag();
        if (reversed) {
            result.putString("version", "fixture");
        }
        CompoundTag cursor = result;
        for (int depth = 0; depth < DEPTH; depth++) {
            CompoundTag child = new CompoundTag();
            cursor.put("nested", child);
            cursor = child;
        }
        byte[] random = new byte[Math.max(8, bytes / 2)];
        new Random(SEED).nextBytes(random);
        StringBuilder text = new StringBuilder();
        for (byte value : random) {
            text.append(Character.forDigit((value >>> 4) & 15, 16));
            text.append(Character.forDigit(value & 15, 16));
        }
        JsonArray list = new JsonArray();
        for (int index = 0; index < 8; index++) {
            list.add(text.substring(index * text.length() / 8, (index + 1) * text.length() / 8));
        }
        if (mismatch) {
            list.set(7, new JsonPrimitive(list.get(7).getAsString() + "!"));
        }
        cursor.put("ordered", JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, list));
        if (!reversed) {
            result.putString("version", "fixture");
        }
        return result;
    }

    public static int encodedBytes(CompoundTag tag) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.write(tag, new DataOutputStream(bytes));
            return bytes.size();
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public static ItemStack stack(int bytes, int count, boolean mismatch) {
        ItemStack stack = new ItemStack(Items.DIAMOND, count);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(payload(bytes, false, mismatch)));
        return stack;
    }

    public static JsonObject exact(String id) {
        JsonObject node = new JsonObject();
        node.addProperty("type", "exact");
        node.addProperty("value", id);
        return node;
    }

    public static JsonObject component(String component) {
        JsonObject node = new JsonObject();
        node.addProperty("type", "data_component");
        JsonObject value = new JsonObject();
        value.addProperty("component", component);
        node.add("value", value);
        return node;
    }

    public static JsonObject customData(int bytes) {
        JsonObject node = component("minecraft:custom_data");
        JsonObject check = new JsonObject();
        check.add("path", new JsonArray());
        check.add("equals", NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, payload(bytes, false, false)));
        JsonArray checks = new JsonArray();
        checks.add(check);
        node.getAsJsonObject("value").add("fields", checks);
        return node;
    }

    public static JsonObject group(String type, JsonElement... children) {
        JsonObject node = new JsonObject();
        node.addProperty("type", type);
        JsonArray values = new JsonArray();
        for (JsonElement child : children) {
            values.add(child);
        }
        node.add("value", values);
        return node;
    }

    public static Criteria<ItemStack> decode(HolderLookup.Provider registries, JsonElement json) {
        return Criteria.codec(CriteriaTarget.ITEM).parse(registries.createSerializationContext(JsonOps.INSTANCE), json).getOrThrow();
    }

    public static Criteria<ItemStack> heavy(HolderLookup.Provider registries, int bytes) {
        return decode(registries, group("and", exact("minecraft:diamond"), customData(bytes)));
    }
}
