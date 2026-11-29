package com.example.cheattest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class CheatTestMod implements ClientModInitializer {
    private static KeyBinding guiKey;

    @Override
    public void onInitializeClient() {
        ModuleManager.init();
        guiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cheattest.gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.cheattest"));

        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            for (Module m : ModuleManager.MODULES) {
                if (m.name.equals("ChatHelpers") && m.enabled) {
                    MinecraftClient.getInstance().getNetworkHandler().sendChatMessage(message + " [AC-Test]");
                    return false;
                }
            }
            return true;
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            boolean on = false;
            for (Module m : ModuleManager.MODULES) if (m.name.equals("AutoReconnect") && m.enabled) on = true;
            if (!on) return;
            ServerInfo info = mc.getCurrentServerEntry();
            if (info == null) return;
            mc.execute(() -> {
                try { Thread.sleep(50); } catch (InterruptedException ignored) {}
                ConnectScreen.connect(mc.currentScreen, mc, net.minecraft.client.network.ServerAddress.parse(info.address), info, false, null);
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (guiKey.wasPressed()) {
                if (mc.currentScreen == null) mc.setScreen(new CheatScreen());
            }
            if (mc.player == null || mc.world == null) return;
            for (Module m : ModuleManager.MODULES) {
                if (m.enabled) m.onTick(mc);
            }
        });
    }
}
