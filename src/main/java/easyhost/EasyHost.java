package easyhost;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.HttpUtil;

public class EasyHost implements ClientModInitializer {
    private static boolean allowOffline = false;

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            IntegratedServer server = client.getSingleplayerServer();
            if (!(screen instanceof PauseScreen) || server == null || server.isPublished()) return;

            Button host = Button.builder(Component.literal("Хост для друзей"), b -> {
                b.active = false;
                host(client, server);
            }).bounds(6, 6, 150, 20).build();

            Button offline = Button.builder(offlineLabel(), b -> {
                allowOffline = !allowOffline;
                b.setMessage(offlineLabel());
            }).bounds(6, 30, 150, 20).build();

            Screens.getButtons(screen).add(host);
            Screens.getButtons(screen).add(offline);
        });
    }

    private static Component offlineLabel() {
        return Component.literal("Без лицензии: " + (allowOffline ? "ВКЛ" : "ВЫКЛ"));
    }

    private static void host(Minecraft client, IntegratedServer server) {
        server.setUsesAuthentication(!allowOffline);
        boolean ok = server.publishServer(server.getWorldData().getGameType(),
                server.getWorldData().getAllowCommands(), HttpUtil.getAvailablePort());
        client.setScreen(null);
        client.updateTitle();
        client.gui.getChat().addMessage(Component.literal(ok
                ? "Мир открыт, ждём адрес..."
                : "Не получилось открыть мир"));
    }
}
