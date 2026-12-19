package com.example.shane;

import com.example.shane.modules.AimAssist;
import com.example.shane.modules.CameraFix;
import com.example.shane.modules.Esp;
import com.example.shane.modules.Freecam;
import com.example.shane.modules.Fullbright;
import com.example.shane.modules.HudModule;
import com.example.shane.modules.Nametags;
import com.example.shane.modules.Predictions;
import com.example.shane.modules.SeeInvisibles;
import com.example.shane.modules.Triggerbot;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class ShaneClient implements ClientModInitializer {

    // Sprint
    public static boolean sprint = false;

    // Interface
    public static int accent = 0x654DC4;    // menu accent color (RGB)

    public static final int[] PALETTE = {
            0xFFFFFF, 0xAAAAAA, 0xFF5555, 0xAA0000,
            0xFFAA00, 0xFFFF55, 0x55FF55, 0x00AA00,
            0x55FFFF, 0x00AAAA, 0x5555FF, 0x0000AA,
            0xFF55FF, 0xAA00AA, 0xFF77AA, 0x555555
    };

    public static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("shane", "main"));

    public static KeyBinding keyAim, keyTrigger, keyGui, keyEsp, keySprint, keyInvis,
            keyNametags, keyFreecam, keyHud, keyPredictions, keyFullbright;

    private static KeyBinding reg(String id, int key) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyBinding(id, InputUtil.Type.KEYSYM, key, CATEGORY));
    }

    @Override
    public void onInitializeClient() {
        keyAim = reg("key.shane.aim", GLFW.GLFW_KEY_R);
        keyTrigger = reg("key.shane.trigger", GLFW.GLFW_KEY_G);
        keyGui = reg("key.shane.gui", GLFW.GLFW_KEY_RIGHT_SHIFT);
        keyEsp = reg("key.shane.esp", GLFW.GLFW_KEY_V);
        keySprint = reg("key.shane.sprint", GLFW.GLFW_KEY_UNKNOWN);
        keyInvis = reg("key.shane.invis", GLFW.GLFW_KEY_UNKNOWN);
        keyNametags = reg("key.shane.nametags", GLFW.GLFW_KEY_UNKNOWN);
        keyFreecam = reg("key.shane.freecam", GLFW.GLFW_KEY_UNKNOWN);
        keyHud = reg("key.shane.hud", GLFW.GLFW_KEY_UNKNOWN);
        keyPredictions = reg("key.shane.predictions", GLFW.GLFW_KEY_UNKNOWN);
        keyFullbright = reg("key.shane.fullbright", GLFW.GLFW_KEY_UNKNOWN);

        Esp.register();
        Nametags.register();
        HudModule.register();
        Predictions.register();
        AimAssist.register();

        // при выходе из игры возвращаем настройки игрока (камера, гамма)
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            CameraFix.restore(client);
            Fullbright.restore(client);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (keyAim.wasPressed()) {
                AimAssist.enabled = !AimAssist.enabled;
                msg(client, "Aim Assist: " + (AimAssist.enabled ? "ON" : "OFF"));
            }
            while (keyTrigger.wasPressed()) {
                Triggerbot.enabled = !Triggerbot.enabled;
                msg(client, "Triggerbot: " + (Triggerbot.enabled ? "ON" : "OFF"));
            }
            while (keyEsp.wasPressed()) {
                Esp.enabled = !Esp.enabled;
                msg(client, "ESP: " + (Esp.enabled ? "ON" : "OFF"));
            }
            while (keySprint.wasPressed()) {
                sprint = !sprint;
                msg(client, "Sprint: " + (sprint ? "ON" : "OFF"));
            }
            while (keyInvis.wasPressed()) {
                SeeInvisibles.enabled = !SeeInvisibles.enabled;
                msg(client, "See Invisibles: " + (SeeInvisibles.enabled ? "ON" : "OFF"));
            }
            while (keyNametags.wasPressed()) {
                Nametags.enabled = !Nametags.enabled;
                msg(client, "Nametags: " + (Nametags.enabled ? "ON" : "OFF"));
            }
            while (keyFreecam.wasPressed()) {
                Freecam.enabled = !Freecam.enabled;
                msg(client, "Freecam: " + (Freecam.enabled ? "ON" : "OFF"));
            }
            while (keyHud.wasPressed()) {
                HudModule.enabled = !HudModule.enabled;
                msg(client, "Hud: " + (HudModule.enabled ? "ON" : "OFF"));
            }
            while (keyPredictions.wasPressed()) {
                Predictions.enabled = !Predictions.enabled;
                msg(client, "Predictions: " + (Predictions.enabled ? "ON" : "OFF"));
            }
            while (keyFullbright.wasPressed()) {
                Fullbright.enabled = !Fullbright.enabled;
                msg(client, "Fullbright: " + (Fullbright.enabled ? "ON" : "OFF"));
            }
            while (keyGui.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new ShaneScreen());
                }
            }

            CameraFix.tick(client);
            Fullbright.tick(client);
            HudModule.tick(client);
            Freecam.tick(client);

            if (client.player == null || client.world == null || client.currentScreen != null) {
                AimAssist.reset();
                return;
            }

            AimAssist.tick(client);
            Triggerbot.tick(client);
            if (sprint) sprint(client);
        });
    }

    // Auto sprint: sprint whenever moving forward
    private static void sprint(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (client.options.forwardKey.isPressed()
                && !player.isSneaking()
                && player.getHungerManager().getFoodLevel() > 6) {
            player.setSprinting(true);
        }
    }

    private static void msg(MinecraftClient client, String s) {
        if (client.player != null) client.player.sendMessage(Text.literal(s), true);
    }
}