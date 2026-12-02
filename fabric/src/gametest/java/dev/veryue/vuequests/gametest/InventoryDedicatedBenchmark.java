package dev.veryue.vuequests.gametest;

import com.mojang.authlib.GameProfile;
import dev.veryue.vuequests.VeryUEMod;
import dev.veryue.vuequests.data.quest.QuestData;
import dev.veryue.vuequests.data.quest.QuestReloadDelegate;
import dev.veryue.vuequests.models.User;
import dev.veryue.vuequests.models.criteria.Criteria;
import dev.veryue.vuequests.models.objective.ObjectiveCollectItem;
import dev.veryue.vuequests.models.quest.Quest;
import dev.veryue.vuequests.models.quest.QuestDisplay;
import dev.veryue.vuequests.models.quest.QuestPosition;
import dev.veryue.vuequests.network.QuestScreenOpenedPayload;
import dev.veryue.vuequests.testfixture.InventoryCriteriaFixture;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class InventoryDedicatedBenchmark {
    static void run(ClientGameTestContext context, TestServerContext server) {
        InventoryBenchmarkReport report = new InventoryBenchmarkReport();
        report.serverMode = "dedicated-localhost-client-with-four-native-server-players";
        report.warmupIterations = 20;
        List<ServerPlayer> players = new ArrayList<>();
        List<EmbeddedChannel> channels = new ArrayList<>();
        QuestData original = server.computeOnServer(instance -> {
            QuestTestAssertions.check(instance.isDedicatedServer());
            QuestData data = QuestReloadDelegate.INSTANCE.getData();
            Criteria<ItemStack> criteria = InventoryCriteriaFixture.heavy(instance.registryAccess(), 8192);
            Map<UUID, Quest> quests = new LinkedHashMap<>();
            for (int index = 0; index < 100; index++) {
                UUID id = InventoryCriteriaFixture.id("dedicated-concurrent-quest-" + index);
                ObjectiveCollectItem objective = new ObjectiveCollectItem(InventoryCriteriaFixture.id("dedicated-concurrent-objective-" + index), criteria, 100000);
                quests.put(id, new Quest(new QuestPosition(0, 0), new QuestDisplay("", "", "", Items.BOOK, ""),
                        InventoryCriteriaFixture.id("dedicated-concurrent-section"), id, List.of(objective), List.of(), List.of()));
            }
            QuestReloadDelegate.INSTANCE.reload(new QuestTestLoader(new QuestData(Map.of(), quests)), instance.getResourceManager(), instance.registryAccess());
            for (int index = 0; index < 4; index++) {
                CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "inventory-perf" + index), false);
                ServerPlayer player = new ServerPlayer(instance, instance.overworld(), cookie.gameProfile(), cookie.clientInformation());
                Connection connection = new Connection(PacketFlow.SERVERBOUND);
                channels.add(new EmbeddedChannel(connection));
                instance.getPlayerList().placeNewPlayer(connection, player, cookie);
                InventoryBenchmarkNetworking.advertiseProgress(player);
                players.add(player);
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    player.getInventory().setItem(slot, InventoryCriteriaFixture.stack(8192, 5, false));
                }
            }
            return data;
        });
        try {
            for (int index = 0; index < 120; index++) {
                int sample = index;
                int[] measuredTick = new int[1];
                InventoryTickProbe.run(context, () -> {
                    measuredTick[0] = players.getFirst().level().getServer().getTickCount();
                    reset(players);
                    Runnable refresh = () -> players.forEach(player -> QuestScreenOpenedPayload.INSTANCE.handle(player));
                    if (sample < 20) {
                        refresh.run();
                    } else {
                        report.measure("dedicated-four-players", "same-tick-refresh", "warm", sample - 20, 1, refresh);
                    }
                    channels.forEach(InventoryBenchmarkNetworking::drain);
                });
                context.waitTicks(1);
                if (index >= 20) {
                    server.runOnServer(instance -> {
                        long[] times = instance.getTickTimesNanos();
                        report.tickNanos.put("dedicated-four-players-sample-" + sample,
                                times[Math.floorMod(measuredTick[0], times.length)]);
                    });
                }
            }
            server.runOnServer(instance -> {
                reset(players);
                InventoryTestCounters.registries = instance.registryAccess();
                report.replay(new InventoryWorkload("dedicated-four-players", 100, 100, 8192, "full", "nbt", false, 4),
                        "same-tick-refresh", InventoryCriteriaFixture.encodedBytes(InventoryCriteriaFixture.payload(8192, false, false)),
                        () -> players.forEach(player -> QuestScreenOpenedPayload.INSTANCE.handle(player)));
                QuestTestAssertions.equal(InventoryTestCounters.matches,
                        (long) players.getFirst().getInventory().getContainerSize() * 100 * 4);
                QuestTestAssertions.equal(InventoryTestCounters.packets, 4L);
            });
            report.write();
        } finally {
            server.runOnServer(instance -> {
                for (ServerPlayer player : players) {
                    player.connection.disconnect(Component.empty());
                    instance.getPlayerList().remove(player);
                }
                QuestReloadDelegate.INSTANCE.reload(new QuestTestLoader(original), instance.getResourceManager(), instance.registryAccess());
            });
        }
    }

    static void reset(List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            User user = VeryUEMod.INSTANCE.getUser(player.getUUID()).orElseThrow();
            user.getQuestObjectiveProgress().clear();
            user.getCompletedObjectives().clear();
            user.getCompletedQuests().clear();
        }
    }
}
