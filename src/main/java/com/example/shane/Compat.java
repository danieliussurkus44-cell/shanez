package com.example.shane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

// Мелкие помощники, которые находят нужные методы и поля игры по их сигнатуре.
// Так мод меньше зависит от точных названий в конкретной версии.
public final class Compat {

    private static Method camPos;
    private static boolean camPosInit = false;

    private static Method fovMethod;
    private static boolean fovInit = false;

    private static Method addEntity1, addEntity2;
    private static boolean addInit = false;

    private static Method handMethod;
    private static boolean handInit = false;

    private static Field cullField;
    private static boolean cullInit = false;
    private static Field worldRendererField;
    private static Method terrainUpdate;
    private static boolean terrainInit = false;

    private static Field optionValue;
    private static boolean optionInit = false;

    private static Object guiPipeline;
    private static Method drawTex;
    private static boolean drawWithColor = false;
    private static boolean drawInit = false;
    private static final Map<Identifier, Boolean> ICON_EXISTS = new HashMap<>();

    private static Field prevYawField, prevPitchField;
    private static boolean prevInit = false;

    private Compat() {}

    // Позиция камеры (точно такая же, как у мира в этом кадре)
    public static Vec3d cameraPos(Camera cam) {
        try {
            if (!camPosInit) {
                camPosInit = true;
                for (Method m : Camera.class.getMethods()) {
                    if (m.getParameterCount() == 0 && m.getReturnType() == Vec3d.class) {
                        camPos = m;
                        break;
                    }
                }
            }
            if (camPos != null) return (Vec3d) camPos.invoke(cam);
        } catch (Throwable ignored) {
        }
        return null;
    }

    // Реальный угол обзора, который использует мир (с эффектом бега и т.д.)
    public static double fov(MinecraftClient mc, Camera cam, float pt) {
        double base = mc.options.getFov().getValue();
        try {
            if (!fovInit) {
                fovInit = true;
                for (Method m : GameRenderer.class.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    Class<?> r = m.getReturnType();
                    if (p.length == 3 && p[0] == Camera.class && p[1] == float.class && p[2] == boolean.class
                            && (r == double.class || r == float.class)) {
                        m.setAccessible(true);
                        fovMethod = m;
                        break;
                    }
                }
            }
            if (fovMethod != null && cam != null) {
                Object r = fovMethod.invoke(mc.gameRenderer, cam, pt, true);
                if (r instanceof Number n) {
                    double v = n.doubleValue();
                    if (v > 1.0 && v < 179.0) return v;
                }
            }
        } catch (Throwable ignored) {
        }
        return base;
    }

    // Добавить сущность в клиентский мир
    public static boolean addEntity(ClientWorld world, Entity e) {
        try {
            if (!addInit) {
                addInit = true;
                for (Method m : ClientWorld.class.getMethods()) {
                    if (!m.getName().equals("addEntity")) continue;
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 1 && Entity.class.isAssignableFrom(p[0])) addEntity1 = m;
                    else if (p.length == 2 && p[0] == int.class && Entity.class.isAssignableFrom(p[1])) addEntity2 = m;
                }
            }
            if (addEntity1 != null) {
                addEntity1.invoke(world, e);
                return true;
            }
            if (addEntity2 != null) {
                addEntity2.invoke(world, e.getId(), e);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // Показывать или прятать руку от первого лица
    public static void setRenderHand(MinecraftClient mc, boolean value) {
        try {
            if (!handInit) {
                handInit = true;
                for (Method m : GameRenderer.class.getMethods()) {
                    if (m.getName().equals("setRenderHand") && m.getParameterCount() == 1
                            && m.getParameterTypes()[0] == boolean.class) {
                        handMethod = m;
                        break;
                    }
                }
            }
            if (handMethod != null) handMethod.invoke(mc.gameRenderer, value);
        } catch (Throwable ignored) {
        }
    }

    // Отсечка невидимых чанков (мешает видеть сквозь стены из Freecam)
    public static boolean getChunkCulling(MinecraftClient mc) {
        try {
            initCull();
            if (cullField != null) return cullField.getBoolean(mc);
        } catch (Throwable ignored) {
        }
        return true;
    }

    public static void setChunkCulling(MinecraftClient mc, boolean value) {
        try {
            initCull();
            if (cullField != null) cullField.setBoolean(mc, value);

            // просим игру пересчитать, какие чанки рисовать
            if (!terrainInit) {
                terrainInit = true;
                try {
                    worldRendererField = MinecraftClient.class.getDeclaredField("worldRenderer");
                    worldRendererField.setAccessible(true);
                    Object wr = worldRendererField.get(mc);
                    if (wr != null) {
                        for (Method m : wr.getClass().getMethods()) {
                            if (m.getName().equals("scheduleTerrainUpdate") && m.getParameterCount() == 0) {
                                terrainUpdate = m;
                                break;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (terrainUpdate != null && worldRendererField != null) {
                Object wr = worldRendererField.get(mc);
                if (wr != null) terrainUpdate.invoke(wr);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void initCull() {
        if (cullInit) return;
        cullInit = true;
        for (Field f : MinecraftClient.class.getDeclaredFields()) {
            if (f.getName().equals("chunkCullingEnabled") && f.getType() == boolean.class) {
                f.setAccessible(true);
                cullField = f;
                break;
            }
        }
    }

    // Записать значение настройки напрямую, минуя проверку диапазона (нужно для гаммы больше 1)
    public static void setOptionRaw(SimpleOption<?> option, Object value) {
        try {
            if (!optionInit) {
                optionInit = true;
                for (Field f : SimpleOption.class.getDeclaredFields()) {
                    int mod = f.getModifiers();
                    if (!Modifier.isStatic(mod) && !Modifier.isFinal(mod) && f.getType() == Object.class) {
                        f.setAccessible(true);
                        optionValue = f;
                        break;
                    }
                }
            }
            if (optionValue != null) optionValue.set(option, value);
        } catch (Throwable ignored) {
        }
    }

    // Умеем ли мы сдвигать "прошлый" поворот сущности (нужно, чтобы поворот каждый кадр был плавным)
    public static boolean canSyncRotation() {
        initPrev();
        return prevYawField != null && prevPitchField != null;
    }

    // Сдвинуть "прошлый" поворот вместе с текущим, как это делает мышь.
    // Тогда камера смещается ровно на dYaw/dPitch без рывков между тиками
    public static void shiftPrevRotation(Entity e, float dYaw, float dPitch) {
        try {
            initPrev();
            if (prevYawField != null) prevYawField.setFloat(e, prevYawField.getFloat(e) + dYaw);
            if (prevPitchField != null) prevPitchField.setFloat(e, prevPitchField.getFloat(e) + dPitch);
        } catch (Throwable ignored) {
        }
    }

    private static void initPrev() {
        if (prevInit) return;
        prevInit = true;
        for (Field f : Entity.class.getDeclaredFields()) {
            if (f.getType() != float.class) continue;
            String n = f.getName();
            if (n.equals("prevYaw") || n.equals("lastYaw")) {
                f.setAccessible(true);
                prevYawField = f;
            } else if (n.equals("prevPitch") || n.equals("lastPitch")) {
                f.setAccessible(true);
                prevPitchField = f;
            }
        }
    }

    // Нарисовать PNG-значок (квадрат size x size из текстуры texSize x texSize), окрашенный цветом argb.
    // Возвращает false, если файла нет или в этой версии игры не удалось вызвать отрисовку
    // (тогда вызывающий код рисует запасной значок фигурами)
    public static boolean drawIcon(DrawContext ctx, Identifier tex, int x, int y, int size, int texSize, int argb) {
        try {
            if (!drawInit) {
                drawInit = true;
                initDraw();
            }
            if (drawTex == null) return false;

            Boolean exists = ICON_EXISTS.get(tex);
            if (exists == null) {
                exists = MinecraftClient.getInstance().getResourceManager().getResource(tex).isPresent();
                ICON_EXISTS.put(tex, exists);
            }
            if (!exists) return false;

            if (drawWithColor) {
                drawTex.invoke(ctx, guiPipeline, tex, x, y, 0f, 0f, size, size, texSize, texSize, texSize, texSize, argb);
            } else {
                drawTex.invoke(ctx, guiPipeline, tex, x, y, 0f, 0f, size, size, texSize, texSize, texSize, texSize);
            }
            return true;
        } catch (Throwable t) {
            drawTex = null;
            return false;
        }
    }

    private static void initDraw() {
        String[] classNames = {
                "net.minecraft.client.gl.RenderPipelines",
                "net.minecraft.client.render.RenderPipelines"
        };
        for (String cn : classNames) {
            try {
                Class<?> c = Class.forName(cn);
                guiPipeline = c.getField("GUI_TEXTURED").get(null);
                if (guiPipeline != null) break;
            } catch (Throwable ignored) {
            }
        }
        if (guiPipeline == null) return;

        for (Method m : DrawContext.class.getMethods()) {
            if (!m.getName().equals("drawTexture")) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length < 12 || p.length > 13) continue;
            if (!p[0].isInstance(guiPipeline) || p[1] != Identifier.class) continue;
            if (p[2] != int.class || p[4] != float.class || p[10] != int.class || p[11] != int.class) continue;

            if (p.length == 13 && p[12] == int.class) {
                drawTex = m;
                drawWithColor = true;
                return;
            }
            if (p.length == 12 && drawTex == null) {
                drawTex = m;
                drawWithColor = false;
            }
        }
    }
}