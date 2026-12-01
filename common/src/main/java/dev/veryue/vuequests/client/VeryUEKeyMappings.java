package dev.veryue.vuequests.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.veryue.vuequests.client.screens.GraphQuestScreen;
import dev.veryue.vuequests.client.screens.LinearQuestScreen;
import dev.veryue.vuequests.client.screens.QuestMenuNavigation;
import dev.veryue.vuequests.client.screens.QuestMenuPage;
import dev.veryue.vuequests.client.screens.QuestSettingsScreen;
import dev.veryue.vuequests.config.QuestView;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.function.Consumer;

import static dev.veryue.vuequests.VeryUEConstants.MOD_ID;

public class VeryUEKeyMappings {

    public static final KeyMapping OPEN_QUEST_MENU = new KeyMapping(
            "key." + MOD_ID + ".open_quest_menu",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_J,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "quests"))
    );

    public static void onClientTick(Minecraft client, QuestMenuActions questActions, Consumer<CustomPacketPayload> sendToServer,
                                    QuestCanvasKeyMappings canvasKeys, QuestMenuKeyMappings menuKeys) {
        while (OPEN_QUEST_MENU.consumeClick()) {
            QuestView view = ClientQuestData.getQuestView();
            if (client.player != null && client.gui.screen() == null && view != null) {
                if (!ClientQuestData.isQuestBookAvailable()) {
                    client.player.sendOverlayMessage(Component.translatableWithFallback("screen.vuequests.quest_book_unavailable",
                            "The quest book is unavailable. An administrator can fix the sections and reload quests."));
                    continue;
                }
                QuestMenuNavigation navigation = new QuestMenuNavigation(menuKeys, List.of(
                        new QuestMenuPage(Component.translatable("screen.vuequests.quests"), menu -> view == QuestView.LIST
                                ? new LinearQuestScreen(questActions, menu)
                                : new GraphQuestScreen(questActions, canvasKeys, menu)),
                        new QuestMenuPage(Component.translatable("screen.vuequests.settings"), menu -> new QuestSettingsScreen(menu, sendToServer))
                ));
                Screen screen = navigation.select(0);
                client.gui.setScreen(screen);
                if (client.gui.screen() == screen) {
                    questActions.opened().run();
                }
            }
        }
    }
}
