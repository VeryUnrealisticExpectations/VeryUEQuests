package dev.veryue.vuequests;

import dev.veryue.vuequests.client.ClientQuestData;
import dev.veryue.vuequests.client.ClientTeamData;
import dev.veryue.vuequests.command.*;
import dev.veryue.vuequests.data.quest.QuestReloadDelegate;
import dev.veryue.vuequests.editor.QuestEditorServer;
import dev.veryue.vuequests.network.*;
import dev.veryue.vuequests.platform.NeoForgePlatformHelper;
import dev.veryue.vuequests.platform.PlatformHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.StatAwardEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.ProgressType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import static dev.veryue.vuequests.VeryUEConstants.MOD_ID;

@Mod(MOD_ID)
public class VeryUEQuestsNeoForge extends VeryUEMod {

    public VeryUEQuestsNeoForge(IEventBus eventBus) {
        ((NeoForgePlatformHelper) PlatformHelper.INSTANCE).init(eventBus);
        VeryUERegistries.init();
        eventBus.addListener(this::registerPayloads);
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
        NeoForge.EVENT_BUS.addListener(this::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(this::onServerStarting);
        //NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(this::onServerStopping);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(this::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(this::onAdvancementProgress);
        NeoForge.EVENT_BUS.addListener(this::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(this::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onStatAward);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onExperiencePointsChanged);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onExperienceLevelsChanged);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        QuestProgressCommands.register(event.getDispatcher(), this::syncProgress);
        QuestDebugCommand.register(event.getDispatcher(), this::sendDebugToggle);
        QuestExportCommand.register(event.getDispatcher());
        QuestReloadCommand.register(event.getDispatcher(), this::reloadServerConfig);
        QuestWebEditorCommand.register(event.getDispatcher());
    }

    @Override
    protected void syncServerConfig(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new QuestViewSyncPayload(getServerConfig().questView()));
    }

    @Override
    protected void sendPayload(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    private boolean sendDebugToggle(ServerPlayer player) {
        if (!player.connection.hasChannel(QuestDebugTogglePayload.TYPE)) {
            return false;
        }
        PacketDistributor.sendToPlayer(player, QuestDebugTogglePayload.INSTANCE);
        return true;
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToServer(CreateTeamPayload.TYPE, CreateTeamPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleTeamRequest(player, payload);
                    }
                })
                .playToServer(RenameTeamPayload.TYPE, RenameTeamPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleTeamRequest(player, payload);
                    }
                })
                .playToServer(ChangeTeamSettingPayload.TYPE, ChangeTeamSettingPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleTeamRequest(player, payload);
                    }
                })
                .playToServer(InviteTeamPlayerPayload.TYPE, InviteTeamPlayerPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleTeamRequest(player, payload);
                    }
                })
                .playToServer(RespondTeamInvitationPayload.TYPE, RespondTeamInvitationPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleTeamRequest(player, payload);
                    }
                })
                .playToServer(LeaveTeamPayload.TYPE, LeaveTeamPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleTeamRequest(player, payload);
                    }
                })
                .playToServer(KickTeamMemberPayload.TYPE, KickTeamMemberPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleTeamRequest(player, payload);
                    }
                })
                .playToClient(TeamSyncPayload.TYPE, TeamSyncPayload.STREAM_CODEC,
                        (payload, context) -> ClientTeamData.update(payload))
                .playToClient(TeamActionResultPayload.TYPE, TeamActionResultPayload.STREAM_CODEC,
                        (payload, context) -> ClientTeamData.complete(payload))
                .playToClient(PersonalDataStatusPayload.TYPE, PersonalDataStatusPayload.STREAM_CODEC,
                        (payload, context) -> ClientQuestData.setDataStatus(payload.ready(), payload.message()))
                .playToClient(QuestSyncPayload.TYPE, QuestSyncPayload.STREAM_CODEC,
                        (payload, context) -> ClientQuestData.update(payload.sections(), payload.user()))
                .playToClient(QuestViewSyncPayload.TYPE, QuestViewSyncPayload.STREAM_CODEC,
                        (payload, context) -> ClientQuestData.setQuestView(payload.view()))
                .optional()
                .playToClient(QuestAvailabilityPayload.TYPE, QuestAvailabilityPayload.STREAM_CODEC,
                        (payload, context) -> ClientQuestData.setQuestBookAvailable(payload.available()))
                .playToClient(QuestProgressSyncPayload.TYPE, QuestProgressSyncPayload.STREAM_CODEC,
                        (payload, context) -> ClientQuestData.updateProgress(payload.user()))
                .playToClient(QuestDebugTogglePayload.TYPE, QuestDebugTogglePayload.STREAM_CODEC,
                        (payload, context) -> ClientQuestData.toggleDebug())
                .playToServer(QuestScreenOpenedPayload.TYPE, QuestScreenOpenedPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        payload.handle(player);
                        syncQuests(player);
                    }
                })
                .playToServer(InteractQuestObjectivePayload.TYPE, InteractQuestObjectivePayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player && payload.handle(player)) {
                        syncProgress(player);
                        checkPlayerObjectives(player);
                    }
                })
                .playToServer(ClaimQuestRewardPayload.TYPE, ClaimQuestRewardPayload.STREAM_CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player && payload.handle(player)) {
                        syncProgress(player);
                    }
                });
    }

    private void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) {
            ServerPlayer player = event.getPlayer();
            if (getUser(player.getUUID()).isPresent()) {
                syncQuests(player);
            }
        } else {
            for (ServerPlayer player : event.getPlayerList().getPlayers()) {
                syncServerConfig(player);
                restoreAttributeRewards(player);
                syncQuests(player);
            }
        }
    }

    /*private void onServerStarted(ServerStartedEvent event) {
        QuestEditorServer.start(event.getServer());
    }*/

    private void onServerStarting(ServerStartingEvent event) {
        start(event.getServer());
    }

    private void onPlayerLoggedIn(PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            onPlayerLogin(player);
            syncServerConfig(player);
            syncQuests(player);
        }
    }

    private void onPlayerRespawn(PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            restoreAttributeRewards(player);
            checkPlayerObjectives(player);
        }
    }

    private void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            unloadPlayer(player.getUUID());
        }
    }

    private void onLivingDeath(LivingDeathEvent event) {
        onEntityDeath(event.getEntity(), event.getSource());
    }

    private void onAdvancementProgress(AdvancementProgressEvent event) {
        if (event.getProgressType() == ProgressType.GRANT && event.getAdvancementProgress().isDone()
                && event.getEntity() instanceof ServerPlayer player) {
            onAdvancementEarned(player, event.getAdvancement().id());
        }
    }

    private void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            onPlayerMoved(player);
        }
    }

    private void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            onPlayerMoved(player);
            onExperienceChanged(player);
        }
    }

    private void onStatAward(StatAwardEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // The event happens before the update, so run it later
            player.level().getServer().schedule(new TickTask(player.level().getServer().getTickCount(), () -> {
                if (!event.isCanceled()) {
                    onStatisticChanged(player, event.getStat());
                }
            }));
        }
    }

    private void onExperiencePointsChanged(PlayerXpEvent.XpChange event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.level().getServer().schedule(new TickTask(player.level().getServer().getTickCount(), () -> {
                if (!event.isCanceled()) {
                    onExperienceChanged(player);
                }
            }));
        }
    }

    private void onExperienceLevelsChanged(PlayerXpEvent.LevelChange event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.level().getServer().schedule(new TickTask(player.level().getServer().getTickCount(), () -> {
                if (!event.isCanceled()) {
                    onExperienceChanged(player);
                }
            }));
        }
    }

    private void onAddReloadListeners(AddServerReloadListenersEvent event) {
        loadServerConfig(FMLPaths.CONFIGDIR.get().resolve(MOD_ID + ".json"));
        event.addListener(QuestReloadDelegate.ID, new QuestReloadListener());
    }

    private void onServerStopping(ServerStoppingEvent event) {
        stop();
        QuestEditorServer.stop();
        QuestReloadDelegate.INSTANCE.clear();
    }
}
