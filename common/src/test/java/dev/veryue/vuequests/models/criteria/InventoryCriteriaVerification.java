package dev.veryue.vuequests.models.criteria;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.veryue.vuequests.VeryUERegistries;
import dev.veryue.vuequests.testfixture.InventoryCriteriaFixture;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

public class InventoryCriteriaVerification {
    private static int checks;

    public static void main(String[] arguments) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        HolderLookup.Provider registries = VanillaRegistries.createWorldLookup();
        VeryUERegistries.init();
        VeryUERegistries.CRITERIA_TYPES.freeze();
        VeryUERegistries.QUEST_OBJECTIVE_TYPES.freeze();
        VeryUERegistries.REWARD_TYPES.freeze();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries).forEach(DataComponentInitializers.PendingComponents::apply);
        for (int bytes : new int[]{64, 1024, 8192, 32768}) {
            Criteria<ItemStack> criteria = InventoryCriteriaFixture.heavy(registries, bytes);
            ItemStack stack = InventoryCriteriaFixture.stack(bytes, 1, false);
            check(criteria.meetsCriteria(stack, CriteriaContext.UNCACHED), "Equal nested data " + bytes);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(bytes, true, false)));
            check(criteria.meetsCriteria(stack, CriteriaContext.UNCACHED), "Compound key order " + bytes);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(InventoryCriteriaFixture.payload(bytes, false, true)));
            check(!criteria.meetsCriteria(stack, CriteriaContext.UNCACHED), "In-place component mutation " + bytes);
            check(!criteria.meetsCriteria(new ItemStack(Items.DIAMOND), CriteriaContext.UNCACHED), "Missing component " + bytes);
            check(!criteria.meetsCriteria(new ItemStack(Items.EMERALD), CriteriaContext.UNCACHED), "Wrong ID " + bytes);
        }
        JsonObject heavy = InventoryCriteriaFixture.customData(1024);
        Criteria<ItemStack> nested = InventoryCriteriaFixture.decode(registries, InventoryCriteriaFixture.group("and",
                InventoryCriteriaFixture.group("or", InventoryCriteriaFixture.exact("minecraft:emerald"), heavy),
                InventoryCriteriaFixture.group("not", InventoryCriteriaFixture.exact("minecraft:emerald"))));
        check(nested.meetsCriteria(InventoryCriteriaFixture.stack(1024, 1, false), CriteriaContext.UNCACHED), "Nested Boolean match");
        check(!nested.meetsCriteria(InventoryCriteriaFixture.stack(1024, 1, true), CriteriaContext.UNCACHED), "Nested Boolean rejection");
        verifyNativeValues(registries);
        checks += CustomDataMatchingVerification.verify(registries);
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        try {
            ItemStack large = InventoryCriteriaFixture.stack(32768, 1, false);
            ItemStack.STREAM_CODEC.encode(buffer, large);
            ItemStack decoded = ItemStack.STREAM_CODEC.decode(buffer);
            check(InventoryCriteriaFixture.heavy(registries, 32768).meetsCriteria(decoded, CriteriaContext.UNCACHED), "32 KiB native network codec");
        } finally {
            buffer.release();
        }
        JsonObject mixed = JsonParser.parseString("""
                {"type":"and","value":[
                  {"type":"durability","value":{"min":50,"max":100}},
                  {"type":"or","value":[
                    {"type":"data_component","value":{"component":"minecraft:enchantments","fields":[
                      {"path":["levels","minecraft:sharpness"],"equals":2}]}},
                    {"type":"data_component","value":{"component":"minecraft:stored_enchantments","fields":[
                      {"path":["levels","minecraft:sharpness"],"equals":2}]}}
                  ]}
                ]}
                """).getAsJsonObject();
        Criteria<ItemStack> mixedCriteria = InventoryCriteriaFixture.decode(registries, mixed);
        for (String component : new String[]{"minecraft:enchantments", "minecraft:stored_enchantments"}) {
            ItemStack sword = ItemStack.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE),
                    JsonParser.parseString("""
                            {"id":"minecraft:diamond_sword","components":{"%s":{"minecraft:sharpness":2}}}
                            """.formatted(component))).getOrThrow();
            check(mixedCriteria.meetsCriteria(sword, CriteriaContext.UNCACHED), "Durability with " + component);
            sword.setDamageValue(sword.getMaxDamage() - 1);
            check(!mixedCriteria.meetsCriteria(sword, CriteriaContext.UNCACHED), "Durability rejects " + component);
        }
        check(Criteria.codec(CriteriaTarget.ITEM).parse(registries.createSerializationContext(JsonOps.INSTANCE),
                JsonParser.parseString("{\"type\":\"and\",\"value\":[]}")).error().isPresent(), "Empty group rejected");
        System.out.println("Inventory criteria verification passed: " + checks + " checks.");
    }

    static void verifyNativeValues(HolderLookup.Provider registries) {
        CompoundTag expected = new CompoundTag();
        expected.putInt("number", 1);
        expected.putByteArray("bytes", new byte[]{1, 2, 3});
        expected.putIntArray("ints", new int[]{4, 5});
        expected.putLongArray("longs", new long[]{6, 7});
        JsonObject json = InventoryCriteriaFixture.customData(64);
        json.getAsJsonObject("value").getAsJsonArray("fields").get(0).getAsJsonObject()
                .add("equals", NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, expected));
        Criteria<ItemStack> criteria = InventoryCriteriaFixture.decode(registries, json);
        ItemStack stack = new ItemStack(Items.DIAMOND);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(expected));
        check(criteria.meetsCriteria(stack, CriteriaContext.UNCACHED), "Native arrays preserve JSON equality");
        expected.putDouble("number", 1d);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(expected));
        check(criteria.meetsCriteria(stack, CriteriaContext.UNCACHED), "Supported numeric equality");
        expected.putIntArray("ints", new int[]{5, 4});
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(expected));
        check(!criteria.meetsCriteria(stack, CriteriaContext.UNCACHED), "Ordered arrays reject permutation");
    }

    static void check(boolean passed, String label) {
        checks++;
        if (!passed) {
            throw new AssertionError(label);
        }
    }
}
