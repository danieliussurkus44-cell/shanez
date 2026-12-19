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
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

// Меню внутри игры: скруглённый интерфейс, рисуется в реальных пикселях экрана.
// Чтобы добавить модуль в меню, добавь одну запись new Mod(...) в список MODS ниже.
public class ShaneScreen extends Screen {

    // ======================= модель данных =======================

    private enum Kind { SLIDER, TOGGLE, MODE, MULTI, COLOR, BIND }

    private static final class Setting {
        final Kind kind;
        final String name;
        final String desc;
        BooleanSupplier visible = () -> true;

        double min, max, step;
        int decimals;
        String unit = "";
        DoubleSupplier getD;
        DoubleConsumer setD;

        BooleanSupplier getB;
        Consumer<Boolean> setB;

        String[] options;
        int[] palette;
        IntSupplier getI;
        IntConsumer setI;

        Supplier<KeyBinding> kb;

        Setting(Kind kind, String name, String desc) {
            this.kind = kind;
            this.name = name;
            this.desc = desc;
        }

        static Setting slider(String name, String desc, double min, double max, double step,
                              int decimals, String unit, DoubleSupplier get, DoubleConsumer set) {
            Setting s = new Setting(Kind.SLIDER, name, desc);
            s.min = min;
            s.max = max;
            s.step = step;
            s.decimals = decimals;
            s.unit = unit;
            s.getD = get;
            s.setD = set;
            return s;
        }

        static Setting toggle(String name, String desc, BooleanSupplier get, Consumer<Boolean> set) {
            Setting s = new Setting(Kind.TOGGLE, name, desc);
            s.getB = get;
            s.setB = set;
            return s;
        }

        static Setting mode(String name, String desc, String[] options, IntSupplier get, IntConsumer set) {
            Setting s = new Setting(Kind.MODE, name, desc);
            s.options = options;
            s.getI = get;
            s.setI = set;
            return s;
        }

        // Несколько вариантов, которые можно включать по отдельности (битовая маска)
        static Setting multi(String name, String desc, String[] options, IntSupplier get, IntConsumer set) {
            Setting s = new Setting(Kind.MULTI, name, desc);
            s.options = options;
            s.getI = get;
            s.setI = set;
            return s;
        }

        static Setting color(String name, String desc, int[] palette, IntSupplier get, IntConsumer set) {
            Setting s = new Setting(Kind.COLOR, name, desc);
            s.palette = palette;
            s.getI = get;
            s.setI = set;
            return s;
        }

        static Setting bind(String name, String desc, Supplier<KeyBinding> kb) {
            Setting s = new Setting(Kind.BIND, name, desc);
            s.kb = kb;
            return s;
        }

        // показывать настройку только при условии
        Setting when(BooleanSupplier cond) {
            this.visible = cond;
            return this;
        }
    }

    private static final class Mod {
        final String name;
        final int cat;
        final BooleanSupplier enabled;       // null = у модуля нет переключателя
        final Consumer<Boolean> setEnabled;
        final Supplier<KeyBinding> key;      // null = нет бинда
        final List<Setting> settings = new ArrayList<>();
        boolean collapsed = false;

        Mod(String name, int cat, BooleanSupplier enabled, Consumer<Boolean> setEnabled,
            Supplier<KeyBinding> key, Setting... settings) {
            this.name = name;
            this.cat = cat;
            this.enabled = enabled;
            this.setEnabled = setEnabled;
            this.key = key;
            for (Setting s : settings) this.settings.add(s);
        }

        void toggle() {
            if (enabled != null) setEnabled.accept(!enabled.getAsBoolean());
        }
    }

    private static final String[] CATS = {"All", "Combat", "Movement", "Player", "Render", "Visual", "Client"};

    private static final int[] ACCENTS = {
            0xE5484D, 0xF76B15, 0xFFD60A, 0x30A46C, 0x65D2F5, 0x3E63DD, 0x654DC4
    };

    private static final String[] TARGET_OPTIONS = {"Игроки", "Враждебные", "Мирные"};
    private static final String[] ESP_TARGET_OPTIONS = {"Игроки", "Враждебные", "Мирные", "Предметы"};
    private static final String[] INFO_OPTIONS = {"FPS", "Пинг", "BPS", "Время"};

    // ======= СПИСОК МОДУЛЕЙ: сюда добавляются новые функции (индекс категории: см. CATS) =======
    // Названия модулей на английском, названия настроек и описания на русском
    private static final List<Mod> MODS = List.of(
            new Mod("Aim Assist", 1,
                    () -> AimAssist.enabled, v -> AimAssist.enabled = v, () -> ShaneClient.keyAim,
                    Setting.mode("Режим", "Обычный: просто наводится на цели. Умный: работает несколько секунд после твоего удара.",
                            new String[]{"Обычный", "Умный"},
                            () -> AimAssist.mode, v -> AimAssist.mode = v),
                    Setting.slider("Время после удара", "Сколько секунд аим работает после твоего удара.",
                                    1, 10, 1, 0, " с",
                                    () -> AimAssist.smartSeconds, v -> AimAssist.smartSeconds = (int) v)
                            .when(() -> AimAssist.mode == AimAssist.MODE_SMART),
                    Setting.slider("Дальность", "Максимальное расстояние до цели.",
                            1, 6, 0.5, 1, " бл.",
                            () -> AimAssist.range, v -> AimAssist.range = v),
                    Setting.slider("Угол захвата", "Цели вне этого угла обзора игнорируются.",
                            10, 180, 5, 0, "°",
                            () -> AimAssist.fov, v -> AimAssist.fov = (float) v),
                    Setting.slider("Плавность", "Время наведения на цель. Больше — мягче и медленнее.",
                            0.05, 0.60, 0.01, 2, " с",
                            () -> AimAssist.smoothTime, v -> AimAssist.smoothTime = (float) v),
                    Setting.slider("Макс. скорость", "Ограничение скорости поворота прицела.",
                            60, 720, 10, 0, "°/с",
                            () -> AimAssist.maxSpeed, v -> AimAssist.maxSpeed = (float) v),
                    Setting.mode("Точка прицеливания", "Куда наводится прицел.",
                            new String[]{"Тело", "Голова"},
                            () -> AimAssist.point, v -> AimAssist.point = v),
                    Setting.mode("Сортировка целей", "Кого выбрать, если целей несколько.",
                            new String[]{"Угол", "Дистанция", "Здоровье"},
                            () -> AimAssist.sort, v -> AimAssist.sort = v),
                    Setting.toggle("Блокировать мышь", "Пока аим наводится, камеру мышью не повернуть.",
                            () -> AimAssist.lockMouse, v -> AimAssist.lockMouse = v),
                    Setting.multi("Цели", "Кого выбирать целью.", TARGET_OPTIONS,
                            () -> AimAssist.targets, v -> AimAssist.targets = v),
                    Setting.toggle("Только на виду", "Не наводиться на цели за стенами и блоками.",
                            () -> AimAssist.requireSight, v -> AimAssist.requireSight = v),
                    Setting.toggle("Только с оружием", "Работать, только когда в руке меч, топор, булава или трезубец.",
                            () -> AimAssist.weaponOnly, v -> AimAssist.weaponOnly = v),
                    Setting.toggle("Не во время еды", "Не наводиться, пока ешь или используешь предмет.",
                            () -> AimAssist.pauseWhileUsing, v -> AimAssist.pauseWhileUsing = v)),

            new Mod("Triggerbot", 1,
                    () -> Triggerbot.enabled, v -> Triggerbot.enabled = v, () -> ShaneClient.keyTrigger,
                    Setting.mode("Режим", "Обычный: бьёт цель под прицелом. Комбо: удары мечом в спринте. Криты: сам прыгает и бьёт только критом.",
                            new String[]{"Обычный", "Комбо", "Криты"},
                            () -> Triggerbot.mode, v -> Triggerbot.mode = v),
                    Setting.toggle("Ждать перезарядку", "Бить только при полной перезарядке оружия.",
                                    () -> Triggerbot.waitCooldown, v -> Triggerbot.waitCooldown = v)
                            .when(() -> Triggerbot.mode != Triggerbot.MODE_CRITS),
                    Setting.toggle("Криты в комбо", "В комбо бить ещё и критом, когда ты в падении после прыжка.",
                                    () -> Triggerbot.comboCrits, v -> Triggerbot.comboCrits = v)
                            .when(() -> Triggerbot.mode == Triggerbot.MODE_COMBO),
                    Setting.toggle("Прыгать автоматически", "Сам прыгать, когда цель под прицелом, чтобы бить критом.",
                                    () -> Triggerbot.autoJump, v -> Triggerbot.autoJump = v)
                            .when(() -> Triggerbot.mode == Triggerbot.MODE_CRITS),
                    Setting.multi("Цели", "Кого бить.", TARGET_OPTIONS,
                            () -> Triggerbot.targets, v -> Triggerbot.targets = v),
                    Setting.toggle("Бить через траву", "Попадать по цели, если между вами трава, цветы и другие неплотные блоки.",
                            () -> Triggerbot.throughGrass, v -> Triggerbot.throughGrass = v),
                    Setting.toggle("Бить во время еды", "Бить, даже когда ешь или используешь предмет.",
                            () -> Triggerbot.whileUsing, v -> Triggerbot.whileUsing = v),
                    Setting.toggle("Только с оружием", "Бить, только когда в руке меч, топор, булава или трезубец.",
                            () -> Triggerbot.weaponOnly, v -> Triggerbot.weaponOnly = v)),

            new Mod("Sprint", 2,
                    () -> ShaneClient.sprint, v -> ShaneClient.sprint = v, () -> ShaneClient.keySprint),

            new Mod("Freecam", 3,
                    () -> Freecam.enabled, v -> Freecam.enabled = v, () -> ShaneClient.keyFreecam,
                    Setting.slider("Скорость X", "Скорость полёта по горизонтали.",
                            1, 40, 1, 0, " бл/с",
                            () -> Freecam.speedXZ, v -> Freecam.speedXZ = (float) v),
                    Setting.slider("Скорость Y", "Скорость подъёма (Space) и спуска (Shift).",
                            1, 40, 1, 0, " бл/с",
                            () -> Freecam.speedY, v -> Freecam.speedY = (float) v),
                    Setting.toggle("Лететь по взгляду", "Вперёд — туда, куда смотришь, включая вверх и вниз.",
                            () -> Freecam.followLook, v -> Freecam.followLook = v),
                    Setting.toggle("Показывать себя", "На земле остаётся твоя копия с ником, пока камера летает.",
                            () -> Freecam.showBody, v -> Freecam.showBody = v)),

            new Mod("ESP", 4,
                    () -> Esp.enabled, v -> Esp.enabled = v, () -> ShaneClient.keyEsp,
                    Setting.mode("Режим", "Как выделяются цели сквозь стены.",
                            new String[]{"Свечение", "Бокс"},
                            () -> Esp.mode, v -> Esp.mode = v),
                    Setting.multi("Цели", "Кого и что подсвечивать.", ESP_TARGET_OPTIONS,
                            () -> Esp.targets, v -> Esp.targets = v),
                    Setting.toggle("Цвет по типу", "Свой цвет для игроков, мобов и предметов.",
                            () -> Esp.byType, v -> Esp.byType = v),
                    Setting.color("Цвет", "Цвет подсветки.", ShaneClient.PALETTE,
                                    () -> Esp.color, v -> Esp.color = v)
                            .when(() -> !Esp.byType),
                    Setting.color("Цвет игроков", "", ShaneClient.PALETTE,
                                    () -> Esp.colPlayers, v -> Esp.colPlayers = v)
                            .when(() -> Esp.byType),
                    Setting.color("Цвет враждебных", "", ShaneClient.PALETTE,
                                    () -> Esp.colHostile, v -> Esp.colHostile = v)
                            .when(() -> Esp.byType),
                    Setting.color("Цвет мирных", "", ShaneClient.PALETTE,
                                    () -> Esp.colPassive, v -> Esp.colPassive = v)
                            .when(() -> Esp.byType),
                    Setting.color("Цвет предметов", "", ShaneClient.PALETTE,
                                    () -> Esp.colItems, v -> Esp.colItems = v)
                            .when(() -> Esp.byType),
                    Setting.toggle("Заливка", "Закрашивать силуэт куба цветом.",
                                    () -> Esp.boxFill, v -> Esp.boxFill = v)
                            .when(() -> Esp.mode == 1),
                    Setting.slider("Прозрачность заливки", "Больше — плотнее заливка.",
                                    10, 80, 5, 0, "%",
                                    () -> Esp.fillOpacity, v -> Esp.fillOpacity = (int) v)
                            .when(() -> Esp.mode == 1 && Esp.boxFill),
                    Setting.toggle("Обводка", "Рёбра куба по хитбоксу.",
                                    () -> Esp.boxOutline, v -> Esp.boxOutline = v)
                            .when(() -> Esp.mode == 1)),

            new Mod("Nametags", 4,
                    () -> Nametags.enabled, v -> Nametags.enabled = v, () -> ShaneClient.keyNametags,
                    Setting.slider("Масштаб", "Размер плашки с ником над целью.",
                            0.6, 2.0, 0.1, 1, "x",
                            () -> Nametags.scale, v -> Nametags.scale = (float) v),
                    Setting.toggle("Здоровье", "Показывать здоровье в скобках (цвет зависит от количества).",
                            () -> Nametags.showHealth, v -> Nametags.showHealth = v),
                    Setting.toggle("Броня", "Показывать надетую броню.",
                            () -> Nametags.showArmor, v -> Nametags.showArmor = v),
                    Setting.toggle("Предметы в руках", "Показывать предметы в основной и второй руке.",
                            () -> Nametags.showHands, v -> Nametags.showHands = v),
                    Setting.toggle("Скрыть ванильные ники", "Прячет стандартные ники игры, пока включены наши.",
                            () -> Nametags.hideVanilla, v -> Nametags.hideVanilla = v),
                    Setting.multi("Кого показывать", "Над кем рисуется ник.", TARGET_OPTIONS,
                            () -> Nametags.targets, v -> Nametags.targets = v)),

            new Mod("Predictions", 4,
                    () -> Predictions.enabled, v -> Predictions.enabled = v, () -> ShaneClient.keyPredictions,
                    Setting.toggle("Стрелы", "Путь стрелы из натянутого лука и у летящих стрел.",
                            () -> Predictions.arrows, v -> Predictions.arrows = v),
                    Setting.toggle("Эндер-жемчуг", "Куда упадёт жемчуг в руке и жемчуг, который уже летит.",
                            () -> Predictions.pearls, v -> Predictions.pearls = v),
                    Setting.toggle("Летящие снаряды", "Предсказывать путь снарядов, которые уже в воздухе.",
                            () -> Predictions.flying, v -> Predictions.flying = v),
                    Setting.toggle("Точка падения", "Отмечать место приземления кружком.",
                            () -> Predictions.landing, v -> Predictions.landing = v),
                    Setting.toggle("Дистанция", "Подписывать расстояние до точки падения.",
                            () -> Predictions.showDistance, v -> Predictions.showDistance = v),
                    Setting.slider("Длина пути", "Сколько тиков полёта рассчитывать.",
                            20, 200, 10, 0, " т.",
                            () -> Predictions.length, v -> Predictions.length = (int) v),
                    Setting.color("Цвет траектории", "Цвет пути, пока снаряд ни в кого не попадает.",
                            ShaneClient.PALETTE,
                            () -> Predictions.colPath, v -> Predictions.colPath = v),
                    Setting.color("Цвет попадания", "Цвет пути, когда снаряд попадает в существо.",
                            ShaneClient.PALETTE,
                            () -> Predictions.colHit, v -> Predictions.colHit = v)),

            new Mod("See Invisibles", 5,
                    () -> SeeInvisibles.enabled, v -> SeeInvisibles.enabled = v, () -> ShaneClient.keyInvis,
                    Setting.slider("Видимость", "Насколько заметны невидимки. Меньше — прозрачнее.",
                            10, 100, 5, 0, "%",
                            () -> SeeInvisibles.opacity, v -> SeeInvisibles.opacity = (int) v)),

            new Mod("Fullbright", 5,
                    () -> Fullbright.enabled, v -> Fullbright.enabled = v, () -> ShaneClient.keyFullbright,
                    Setting.mode("Режим", "Эффект выдаёт ночное зрение. Гамма повышает яркость игры.",
                            new String[]{"Эффект", "Гамма"},
                            () -> Fullbright.mode, v -> Fullbright.mode = v),
                    Setting.slider("Значение гаммы", "Насколько сильно повышается гамма в режиме «Гамма».",
                                    2, 16, 1, 0, "",
                                    () -> Fullbright.gamma, v -> Fullbright.gamma = (int) v)
                            .when(() -> Fullbright.mode == 1)),

            new Mod("Hud", 6,
                    () -> HudModule.enabled, v -> HudModule.enabled = v, () -> ShaneClient.keyHud,
                    Setting.toggle("Инфо-панель", "Название клиента, FPS, пинг, скорость и время.",
                            () -> HudModule.showInfo, v -> HudModule.showInfo = v),
                    Setting.multi("Что показывать в инфо", "Из чего состоит инфо-панель.", INFO_OPTIONS,
                                    () -> HudModule.infoMask, v -> HudModule.infoMask = v)
                            .when(() -> HudModule.showInfo),
                    Setting.toggle("Координаты", "Твои координаты X, Y, Z.",
                            () -> HudModule.showCoords, v -> HudModule.showCoords = v),
                    Setting.toggle("Список функций", "Включённые функции, у которых есть клавиша.",
                            () -> HudModule.showKeys, v -> HudModule.showKeys = v),
                    Setting.toggle("Броня", "Надетая броня и её прочность.",
                            () -> HudModule.showArmor, v -> HudModule.showArmor = v),
                    Setting.toggle("Зелья", "Действующие эффекты и время до конца.",
                            () -> HudModule.showPotions, v -> HudModule.showPotions = v),
                    Setting.slider("Масштаб", "Размер всех панелей. Двигай панели мышью при открытом чате.",
                            0.7, 1.6, 0.1, 1, "x",
                            () -> HudModule.scale, v -> HudModule.scale = (float) v)),

            new Mod("Interface", 6, null, null, null,
                    Setting.bind("Клавиша меню", "Клавиша, которая открывает это меню.", () -> ShaneClient.keyGui),
                    Setting.color("Акцентный цвет", "Цвет меню и панелей Hud.", ACCENTS,
                            () -> ShaneClient.accent, v -> ShaneClient.accent = v),
                    Setting.toggle("Стабилизировать камеру",
                            "Отключает покачивание и эффект FOV, пока включены Box, Nametags и Predictions. Иначе они «плывут».",
                            () -> CameraFix.enabled, v -> CameraFix.enabled = v))
    );

    // Включённые функции, у которых есть клавиша (для панели Hud)
    public static List<String[]> enabledList() {
        List<String[]> out = new ArrayList<>();
        for (Mod m : MODS) {
            if (m.enabled == null || m.key == null || !m.enabled.getAsBoolean()) continue;
            String k = keyLabel(m.key.get());
            if (k.equals("Нет")) continue;   // без бинда в список не попадает
            out.add(new String[]{m.name, k});
        }
        return out;
    }

    private static int selectedCat = 0;
    private static float dayTarget = 0f;     // 0 = ночь, 1 = день
    private static int uiOpacity = 100;      // прозрачность меню, %
    private static int uiScalePct = 100;     // размер меню, %

    // настройки самого меню (шестерёнка справа сверху)
    private static final Setting UI_OPACITY = Setting.slider("Прозрачность", "", 40, 100, 5, 0, "%",
            () -> uiOpacity, v -> uiOpacity = (int) v);
    private static final Setting UI_SCALE = Setting.slider("Размер", "", 60, 140, 5, 0, "%",
            () -> uiScalePct, v -> uiScalePct = (int) v);

    // ======================= размеры =======================

    private static final float W = 1000f, H = 640f;   // размер окна (в "пикселях интерфейса")
    private static final float HEADER = 56f;
    private static final float PILL_W = 92f;          // ширина кнопки с клавишей (у всех одинаковая)

    // область прокручиваемых карточек (в координатах окна)
    private static final float VIEW_LEFT = 246f;
    private static final float VIEW_RIGHT = W - 10f;
    private static final float VIEW_TOP = 116f;
    private static final float VIEW_BOTTOM = H - 16f;

    // шестерёнка и окошко её настроек
    private static final float GEAR_X = W - 28 - 84 - 52;
    private static final float POP_W = 290f, POP_H = 176f;
    private static final float POP_X = GEAR_X + 40 - POP_W;
    private static final float POP_Y = 66f;

    // ======================= тема =======================

    // Все цвета интерфейса слегка окрашены акцентным цветом из модуля Interface
    private static final class Theme {
        int win, card, border, text, sub, field, hover, selected, off;

        static Theme make(float th, float opacity, int accentRgb) {
            int ac = 0xFF000000 | accentRgb;
            float k = 1f - 0.45f * th;   // в светлой теме оттенок слабее
            Theme t = new Theme();
            t.win      = ShaneGfx.withAlpha(ShaneGfx.mix(ShaneGfx.mix(0xFF0B0B0E, 0xFFF1F1F5, th), ac, 0.07f * k), opacity);
            t.card     = ShaneGfx.withAlpha(ShaneGfx.mix(ShaneGfx.mix(0xFF131318, 0xFFFFFFFF, th), ac, 0.09f * k), opacity);
            t.border   = ShaneGfx.mix(ShaneGfx.mix(0xFF2B2B31, 0xFFE0E0E7, th), ac, 0.32f * k);
            t.text     = ShaneGfx.mix(0xFFF1F1F4, 0xFF17171C, th);
            t.sub      = ShaneGfx.mix(0xFF8F8F99, 0xFF6C6C77, th);
            t.field    = ShaneGfx.mix(ShaneGfx.mix(0xFF1D1D22, 0xFFEEEEF3, th), ac, 0.12f * k);
            t.hover    = ShaneGfx.mix(ShaneGfx.mix(0xFF27272D, 0xFFE4E4EB, th), ac, 0.18f * k);
            t.selected = ShaneGfx.mix(ShaneGfx.mix(0xFF26262C, 0xFFE8E8EF, th), ac, 0.20f * k);
            t.off      = ShaneGfx.mix(ShaneGfx.mix(0xFF35353C, 0xFFD3D3DB, th), ac, 0.10f * k);
            return t;
        }
    }

    // ======================= состояние =======================

    private final Map<String, Float> anims = new HashMap<>();
    private final Map<String, Double> fmtVal = new HashMap<>();
    private final Map<String, String> fmtText = new HashMap<>();
    private final Map<String, List<String>> wrapCache = new HashMap<>();
    private final StringBuilder search = new StringBuilder();
    private final boolean[] keyPrev = new boolean[GLFW.GLFW_KEY_LAST + 1];

    private long win;
    private long lastNanos = System.nanoTime();
    private float dt = 0.016f;
    private float openAnim = 0f;
    private boolean closing = false;
    private boolean initialized = false;

    private boolean prevLeft, prevRight, click, rclick, leftDown, consumed;
    private double lx = -9999, ly = -9999;   // мышь в координатах окна
    private boolean inside = false;
    private float clipTop = -100000f, clipBottom = 100000f;

    private float glowX = W / 2f, glowY = H / 2f, glowAlpha = 0f;

    private KeyBinding listening = null;     // клавиша, для которой ждём нажатия

    // перетаскивание слайдера
    private DoubleConsumer dragSetter = null;
    private String dragKey = null;
    private double dragX, dragW;

    // прокрутка
    private float scrollTarget = 0f;
    private float scroll = 0f;
    private float contentHeight = 0f;
    private boolean scrollDragging = false;

    // окошко настроек меню
    private boolean settingsOpen = false;
    private boolean drawingPop = false;

    public ShaneScreen() {
        super(Text.literal("Shane"));
        ShaneFont.refresh();
    }

    // ======================= утилиты =======================

    private float anim(String key, float target, float speed) {
        Float cur = anims.get(key);
        if (cur == null) {
            anims.put(key, target);
            return target;
        }
        float v = cur + (target - cur) * (float) (1 - Math.exp(-dt * speed));
        if (Math.abs(v - target) < 0.0005f) v = target;
        anims.put(key, v);
        return v;
    }

    private boolean insidePop() {
        return lx >= POP_X && lx < POP_X + POP_W && ly >= POP_Y && ly < POP_Y + POP_H;
    }

    private boolean in(float x, float y, float w, float h) {
        if (!inside || closing) return false;
        if (lx < x || lx >= x + w || ly < y || ly >= y + h) return false;
        if (ly < clipTop || ly >= clipBottom) return false;
        // пока открыто окошко настроек, элементы под ним не нажимаются
        if (settingsOpen && !drawingPop && insidePop()) return false;
        return true;
    }

    // ----- текст: size = высота шрифта, cy = вертикальный центр -----

    private float tw(String s, float size, boolean bold) {
        Text tx = bold ? ShaneFont.bold(s) : ShaneFont.ui(s);
        return this.textRenderer.getWidth(tx) * size / 9f;
    }

    private float tw(String s, float size) {
        return tw(s, size, false);
    }

    private void text(DrawContext ctx, String s, float x, float cy, float size, int color, boolean bold) {
        Text tx = bold ? ShaneFont.bold(s) : ShaneFont.ui(s);
        float k = size / 9f;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, cy - 4.2f * k);
        ctx.getMatrices().scale(k, k);
        ctx.drawText(this.textRenderer, tx, 0, 0, color, bold && !ShaneFont.available());
        ctx.getMatrices().popMatrix();
    }

    private void textC(DrawContext ctx, String s, float cx, float cy, float size, int color, boolean bold) {
        text(ctx, s, cx - tw(s, size, bold) / 2f, cy, size, color, bold);
    }

    private void textR(DrawContext ctx, String s, float rx, float cy, float size, int color, boolean bold) {
        text(ctx, s, rx - tw(s, size, bold), cy, size, color, bold);
    }

    // Обрезает текст с "…", если он не помещается в maxW
    private String fit(String s, float size, float maxW, boolean bold) {
        if (tw(s, size, bold) <= maxW) return s;
        for (int n = s.length() - 1; n > 0; n--) {
            String c = s.substring(0, n) + "…";
            if (tw(c, size, bold) <= maxW) return c;
        }
        return "…";
    }

    // Перенос длинного описания по ширине
    private List<String> wrap(String s, float maxW, float size) {
        String key = size + "|" + (int) maxW + "|" + s;
        List<String> cached = wrapCache.get(key);
        if (cached != null) return cached;

        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            String trial = cur.length() == 0 ? word : cur + " " + word;
            if (cur.length() > 0 && tw(trial, size) > maxW) {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(trial);
            }
        }
        if (cur.length() > 0) lines.add(cur.toString());
        wrapCache.put(key, lines);
        return lines;
    }

    // Форматирование числа с кэшем (чтобы не форматировать строку каждый кадр)
    private String fmt(String key, double value, int decimals) {
        Double last = fmtVal.get(key);
        if (last != null && last == value) return fmtText.get(key);
        String s = String.format(Locale.ROOT, "%." + decimals + "f", value);
        fmtVal.put(key, value);
        fmtText.put(key, s);
        return s;
    }

    private static float lum(int rgb) {
        return 0.299f * ((rgb >> 16) & 255) + 0.587f * ((rgb >> 8) & 255) + 0.114f * (rgb & 255);
    }

    private static String keyLabel(KeyBinding kb) {
        String tk = kb.getBoundKeyTranslationKey();
        if (tk == null || tk.endsWith("unknown")) return "Нет";
        if (tk.startsWith("key.keyboard.")) tk = tk.substring("key.keyboard.".length());
        else if (tk.startsWith("key.mouse.")) tk = "mouse." + tk.substring("key.mouse.".length());

        StringBuilder sb = new StringBuilder();
        for (String part : tk.split("[._]")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    private static int menuKeyCode() {
        try {
            String tk = ShaneClient.keyGui.getBoundKeyTranslationKey();
            return InputUtil.fromTranslationKey(tk).getCode();
        } catch (Throwable ex) {
            return GLFW.GLFW_KEY_RIGHT_SHIFT;
        }
    }

    private static char charFor(int k) {
        if (k >= GLFW.GLFW_KEY_A && k <= GLFW.GLFW_KEY_Z) return (char) ('a' + (k - GLFW.GLFW_KEY_A));
        if (k >= GLFW.GLFW_KEY_0 && k <= GLFW.GLFW_KEY_9) return (char) ('0' + (k - GLFW.GLFW_KEY_0));
        if (k == GLFW.GLFW_KEY_SPACE) return ' ';
        if (k == GLFW.GLFW_KEY_MINUS) return '-';
        return 0;
    }

    private boolean matches(Mod m) {
        String q = search.toString().trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            return m.name.toLowerCase(Locale.ROOT).contains(q)
                    || CATS[m.cat].toLowerCase(Locale.ROOT).contains(q);
        }
        return selectedCat == 0 || m.cat == selectedCat;
    }

    // ======================= высоты настроек =======================

    private List<String> descLines(Setting s, float w) {
        float dw = (s.kind == Kind.TOGGLE || s.kind == Kind.BIND) ? w - 64f : w;
        return wrap(s.desc, dw, 11f);
    }

    // высота блока "название + описание"
    private float headH(Setting s, float w) {
        if (s.desc.isEmpty()) return 24f;
        return 28f + descLines(s, w).size() * 13f;
    }

    private static int perRow(float innerW) {
        return Math.max(1, (int) ((innerW + 8) / 30));
    }

    private static int swatchRows(Setting s, float innerW) {
        int pr = perRow(innerW);
        return (s.palette.length + pr - 1) / pr;
    }

    private float chipW(String label, float w) {
        return Math.min(w, tw(label, 12, true) + 36f);
    }

    private int chipRows(Setting s, float w) {
        int rows = 1;
        float x = 0;
        for (String o : s.options) {
            float cw = chipW(o, w);
            if (x > 0 && x + cw > w) {
                rows++;
                x = 0;
            }
            x += cw + 8;
        }
        return rows;
    }

    private float settingHeight(Setting s, float w) {
        float head = headH(s, w);
        return switch (s.kind) {
            case SLIDER -> head + 32f;
            case TOGGLE, BIND -> Math.max(head, 32f) + 8f;
            case MODE -> head + 36f + 12f;
            case MULTI -> head + chipRows(s, w) * 38f - 8f + 12f;
            case COLOR -> head + swatchRows(s, w) * 30f + 6f;
        };
    }

    private float bodyHeight(Mod m, float cardW) {
        float inner = cardW - 40;
        float h = 0f;
        for (Setting s : m.settings) {
            if (s.visible.getAsBoolean()) h += settingHeight(s, inner);
        }
        return h;
    }

    private float cardHeight(Mod m, float w) {
        boolean hasBody = !m.settings.isEmpty();
        float coll = anims.getOrDefault("coll" + m.name, (m.collapsed || !hasBody) ? 0f : 1f);
        return HEADER + (hasBody ? (bodyHeight(m, w) + 16) * coll : 0f);
    }

    // ======================= ввод =======================

    private void beginClose() {
        closing = true;
        listening = null;
        dragSetter = null;
        dragKey = null;
        scrollDragging = false;
    }

    private void pollKeys() {
        for (int k = GLFW.GLFW_KEY_SPACE; k <= GLFW.GLFW_KEY_LAST; k++) {
            boolean p = GLFW.glfwGetKey(win, k) == GLFW.GLFW_PRESS;
            boolean fresh = p && !keyPrev[k];
            keyPrev[k] = p;
            if (!fresh || closing) continue;
            onKeyPress(k);
        }
    }

    private void onKeyPress(int k) {
        // ожидание новой клавиши для бинда
        if (listening != null) {
            KeyBinding kb = listening;
            listening = null;
            if (k == GLFW.GLFW_KEY_ESCAPE) return;
            if (k == GLFW.GLFW_KEY_DELETE || k == GLFW.GLFW_KEY_BACKSPACE) {
                kb.setBoundKey(InputUtil.UNKNOWN_KEY);
            } else {
                kb.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(k));
            }
            KeyBinding.updateKeysByCode();
            this.client.options.write();
            return;
        }

        if (k == menuKeyCode()) {
            beginClose();
            return;
        }
        if (k == GLFW.GLFW_KEY_ESCAPE) {
            if (settingsOpen) settingsOpen = false;
            else if (search.length() > 0) search.setLength(0);
            else beginClose();
            scrollTarget = 0f;
            return;
        }
        if (k == GLFW.GLFW_KEY_BACKSPACE) {
            if (search.length() > 0) search.setLength(search.length() - 1);
            scrollTarget = 0f;
            return;
        }

        char c = charFor(k);
        if (c != 0 && search.length() < 28) {
            search.append(c);
            scrollTarget = 0f;
        }
    }

    // Колесо мыши (если в твоей версии сигнатура другая, колесо просто не сработает,
    // но прокрутка ползунком справа останется)
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollTarget -= (float) (verticalAmount * 70.0);
        return true;
    }

    // ======================= отрисовка =======================

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);

        MinecraftClient mc = this.client;
        win = mc.getWindow().getHandle();

        long now = System.nanoTime();
        dt = Math.min(0.05f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;

        // Анимация выезда и закрытия
        float target = closing ? 0f : 1f;
        float speed = closing ? 12f : 9f;
        openAnim += (target - openAnim) * (float) (1 - Math.exp(-dt * speed));
        if (!closing && openAnim > 0.9995f) openAnim = 1f;
        if (closing && openAnim < 0.02f) {
            mc.setScreen(null);
            return;
        }

        // Масштаб интерфейса подбирается под размер экрана и настройку "Размер"
        float rw = mc.getWindow().getFramebufferWidth();
        float rh = mc.getWindow().getFramebufferHeight();
        double gs = mc.getWindow().getScaleFactor();
        float S = Math.max(0.4f, Math.min(2.5f,
                Math.min(rw * 0.50f / W, rh * 0.60f / H) * uiScalePct / 100f));
        float uw = rw / S;
        float uh = rh / S;
        float wx = (uw - W) / 2f;
        float wyT = (uh - H) / 2f;
        float wy = wyT + (1f - openAnim) * (uh - wyT + 40f);

        // Мышь в реальных пикселях -> координаты окна
        double rx = rw / (double) mc.getWindow().getWidth();
        double ry = rh / (double) mc.getWindow().getHeight();
        lx = mc.mouse.getX() * rx / S - wx;
        ly = mc.mouse.getY() * ry / S - wy;
        inside = lx >= 0 && lx < W && ly >= 0 && ly < H;

        boolean left = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (!initialized) {
            prevLeft = left;
            prevRight = right;
            for (int i = GLFW.GLFW_KEY_SPACE; i <= GLFW.GLFW_KEY_LAST; i++) {
                keyPrev[i] = GLFW.glfwGetKey(win, i) == GLFW.GLFW_PRESS;
            }
            initialized = true;
        }
        click = left && !prevLeft;
        rclick = right && !prevRight;
        leftDown = left;
        prevLeft = left;
        prevRight = right;
        consumed = false;
        clipTop = -100000f;
        clipBottom = 100000f;

        pollKeys();

        // Перетаскивание слайдера
        if (dragSetter != null) {
            if (leftDown) {
                double p = Math.max(0.0, Math.min(1.0, (lx - dragX) / dragW));
                dragSetter.accept(p);
            } else {
                dragSetter = null;
                dragKey = null;
            }
        }

        // Прокрутка
        float viewH = VIEW_BOTTOM - VIEW_TOP;
        float maxScroll = Math.max(0f, contentHeight - viewH);
        if (scrollDragging) {
            if (leftDown && maxScroll > 0f) {
                float thumbH = Math.max(36f, viewH * viewH / contentHeight);
                float p = (float) ((ly - VIEW_TOP - thumbH / 2f) / (viewH - thumbH));
                scrollTarget = Math.max(0f, Math.min(1f, p)) * maxScroll;
            } else {
                scrollDragging = false;
            }
        }
        scrollTarget = Math.max(0f, Math.min(maxScroll, scrollTarget));
        scroll = anim("scroll", scrollTarget, 16f);

        // Блик следует за курсором
        glowAlpha = anim("glow", inside ? 1f : 0f, 8f);
        if (inside) {
            double kk = 1 - Math.exp(-dt * 16);
            glowX += (float) ((lx - glowX) * kk);
            glowY += (float) ((ly - glowY) * kk);
        }

        float th = anim("theme", dayTarget, 7f);
        Theme t = Theme.make(th, uiOpacity / 100f, ShaneClient.accent);
        Theme opaque = Theme.make(th, 1f, ShaneClient.accent);
        int accent = 0xFF000000 | ShaneClient.accent;
        float uiK = (float) (S / gs);

        // 1) окно, верхняя панель, боковая панель, заголовок списка
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(uiK, uiK);
        ctx.getMatrices().translate(wx, wy);
        ShaneGfx.roundBorder(ctx, 0, 0, W, H, 30, t.win, t.border);
        ShaneGfx.roundOutline(ctx, 1, 1, W - 2, H - 2, 29, ShaneGfx.withAlpha(accent, 0.30f));
        drawTopBar(ctx, t, th, accent);
        drawSidebar(ctx, t, accent);
        drawContentHeader(ctx, t);
        ctx.getMatrices().popMatrix();

        // 2) карточки с обрезкой по области просмотра
        int gx1 = (int) Math.floor((wx + VIEW_LEFT) * S / gs);
        int gy1 = (int) Math.floor((wy + VIEW_TOP) * S / gs);
        int gx2 = (int) Math.ceil((wx + VIEW_RIGHT) * S / gs);
        int gy2 = (int) Math.ceil((wy + VIEW_BOTTOM) * S / gs);
        ctx.enableScissor(gx1, gy1, gx2, gy2);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(uiK, uiK);
        ctx.getMatrices().translate(wx, wy);
        clipTop = VIEW_TOP;
        clipBottom = VIEW_BOTTOM;
        drawCards(ctx, t, accent);
        clipTop = -100000f;
        clipBottom = 100000f;
        ctx.getMatrices().popMatrix();
        ctx.disableScissor();

        // 3) ползунок прокрутки, окошко настроек меню и блик
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(uiK, uiK);
        ctx.getMatrices().translate(wx, wy);
        drawScrollbar(ctx, t, maxScroll);
        if (settingsOpen) {
            drawingPop = true;
            drawPopover(ctx, opaque, accent);
            drawingPop = false;
        }
        glowPass(ctx, th, 26);
        ctx.getMatrices().popMatrix();

        // Клик мимо элементов отменяет ожидание клавиши и закрывает окошко настроек
        if ((click || rclick) && !consumed) {
            listening = null;
            if (settingsOpen && !insidePop()) settingsOpen = false;
        }
    }

    // Блик за курсором (только в ночной теме), окрашен акцентным цветом
    private void glowPass(DrawContext ctx, float th, int peak) {
        int a = Math.round(peak * glowAlpha * (1f - th));
        if (a < 1) return;
        ShaneGfx.glow(ctx, glowX, glowY, 130f, ShaneClient.accent, a, 0, 0, W, H);
    }

    // ---------- верхняя панель ----------

    private void drawTopBar(DrawContext ctx, Theme t, float th, int accent) {
        // логотип
        ShaneGfx.roundRect(ctx, 24, 23, 30, 30, 10, accent);
        textC(ctx, "S", 39, 38, 16, 0xFFFFFFFF, true);
        text(ctx, "Shane", 64, 38, 20, t.text, true);

        // поиск по центру
        float sw = 340, sh = 40, sx = (W - sw) / 2f, sy = 18;
        boolean hov = in(sx, sy, sw, sh);
        float ha = anim("searchHov", hov ? 1f : 0f, 12f);
        float fa = anim("searchFocus", search.length() > 0 ? 1f : 0f, 12f);

        int bg = ShaneGfx.mix(t.field, t.hover, ha * 0.6f);
        ShaneGfx.roundBorder(ctx, sx, sy, sw, sh, 20, bg, ShaneGfx.mix(t.border, accent, fa));

        // лупа
        float mx = sx + 27, my = sy + sh / 2f - 1;
        ShaneGfx.circle(ctx, mx, my, 13, t.sub);
        ShaneGfx.circle(ctx, mx, my, 9, bg);
        ShaneGfx.circle(ctx, mx + 7.5f, my + 7.5f, 3, t.sub);
        ShaneGfx.circle(ctx, mx + 10, my + 10, 3, t.sub);

        float textX = sx + 48;
        if (search.length() == 0) {
            text(ctx, "Search modules", textX, sy + sh / 2f, 14, t.sub, false);
        } else {
            String s = search.toString();
            while (tw(s, 14) > sw - 70 && s.length() > 1) s = s.substring(1);
            text(ctx, s, textX, sy + sh / 2f, 14, t.text, false);
            if ((System.currentTimeMillis() / 530) % 2 == 0) {
                ShaneGfx.rect(ctx, textX + tw(s, 14) + 2, sy + 11, textX + tw(s, 14) + 3.5f, sy + sh - 11, t.text);
            }
        }

        // шестерёнка: настройки самого меню
        float gx = GEAR_X, gy = 18;
        boolean gh = in(gx, gy, 40, 40);
        float gha = anim("gearHov", gh || settingsOpen ? 1f : 0f, 12f);
        int gbg = ShaneGfx.mix(t.field, t.hover, gha);
        ShaneGfx.roundBorder(ctx, gx, gy, 40, 40, 20, gbg, settingsOpen ? accent : t.border);
        ShaneIcons.gear(ctx, gx + 20, gy + 20, ShaneGfx.mix(t.sub, t.text, gha), gbg);
        if (click && gh) {
            settingsOpen = !settingsOpen;
            consumed = true;
        }

        // переключатель темы (справа сверху)
        float tgw = 84, tx = W - 28 - tgw, ty = 18, thh = 40;
        ShaneGfx.roundBorder(ctx, tx, ty, tgw, thh, 20, t.field, t.border);

        float hx = (tx + tgw - 41) + ((tx + 3) - (tx + tgw - 41)) * th;
        ShaneGfx.roundRect(ctx, hx, ty + 3, 38, 34, 17, t.selected);

        // солнце (слева)
        float sunX = tx + 22, sunY = ty + 20;
        int sunC = ShaneGfx.mix(t.sub, t.text, th);
        ShaneGfx.circle(ctx, sunX, sunY, 9, sunC);
        for (int r = 0; r < 8; r++) {
            double a = r * Math.PI / 4;
            ShaneGfx.circle(ctx, (float) (sunX + Math.cos(a) * 8.5), (float) (sunY + Math.sin(a) * 8.5), 2.6f, sunC);
        }

        // луна (справа)
        float moonX = tx + 62, moonY = ty + 20;
        int moonC = ShaneGfx.mix(t.text, t.sub, th);
        int under = ShaneGfx.mix(t.selected, t.field, th);
        ShaneGfx.circle(ctx, moonX, moonY, 16, moonC);
        ShaneGfx.circle(ctx, moonX + 4.5f, moonY - 3.5f, 14, under);

        if (click && in(tx, ty, tgw / 2f, thh)) { dayTarget = 1f; consumed = true; }
        if (click && in(tx + tgw / 2f, ty, tgw / 2f, thh)) { dayTarget = 0f; consumed = true; }
    }

    // ---------- окошко настроек меню (шестерёнка) ----------

    private void drawPopover(DrawContext ctx, Theme t, int accent) {
        ShaneGfx.roundBorder(ctx, POP_X, POP_Y, POP_W, POP_H, 22, t.card, t.border);
        text(ctx, "Интерфейс", POP_X + 22, POP_Y + 24, 15, t.text, true);
        drawSetting(ctx, t, accent, "ui/opacity", UI_OPACITY, POP_X + 22, POP_Y + 50, POP_W - 44);
        drawSetting(ctx, t, accent, "ui/scale", UI_SCALE, POP_X + 22, POP_Y + 108, POP_W - 44);
    }

    // ---------- боковая панель ----------

    private void drawSidebar(DrawContext ctx, Theme t, int accent) {
        float sx = 16, sy = 72, sw = 220, sh = H - 88;

        ShaneGfx.roundBorder(ctx, sx, sy, sw, sh, 26, t.card, t.border);
        text(ctx, "Client Categories", sx + 22, sy + 26, 12, t.sub, false);

        float y0 = sy + 46, ih = 42;

        // подсветка выбранной категории плавно скользит
        float hl = anim("catHl", selectedCat * ih, 13f);
        ShaneGfx.roundRect(ctx, sx + 10, y0 + hl, sw - 20, 38, 19, t.selected);

        for (int c = 0; c < CATS.length; c++) {
            float iy = y0 + c * ih;
            boolean sel = c == selectedCat;
            boolean hov = in(sx + 10, iy, sw - 20, 38);

            float ha = anim("catHov" + c, hov && !sel ? 1f : 0f, 14f);
            if (ha > 0.01f) {
                ShaneGfx.roundRect(ctx, sx + 10, iy, sw - 20, 38, 19, ShaneGfx.withAlpha(t.hover, ha));
            }

            float selA = anim("catSel" + c, sel ? 1f : 0f, 12f);
            int iconColor = ShaneGfx.mix(t.sub, t.text, Math.max(selA, ha * 0.6f));
            ShaneIcons.category(ctx, c, sx + 24, iy + 11, iconColor);
            text(ctx, CATS[c], sx + 50 + selA * 3, iy + 19, 14, ShaneGfx.mix(t.sub, t.text, selA), false);

            if (c == 0) {
                String cnt = String.valueOf(MODS.size());
                float bw = tw(cnt, 12, true) + 14;
                ShaneGfx.roundRect(ctx, sx + sw - 20 - bw, iy + 10, bw, 18, 9, t.text);
                textC(ctx, cnt, sx + sw - 20 - bw / 2f, iy + 19, 12, t.win | 0xFF000000, true);
            }

            if (click && hov) {
                selectedCat = c;
                anims.put("enter", 0f);
                scrollTarget = 0f;
                consumed = true;
            }
        }

        // карточка игрока
        float cy = sy + sh - 70;
        ShaneGfx.roundRect(ctx, sx + 10, cy, sw - 20, 58, 22, t.field);

        String name = this.client.player != null ? this.client.player.getName().getString() : "Player";
        if (name.length() > 14) name = name.substring(0, 14);
        String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);

        ShaneGfx.circle(ctx, sx + 40, cy + 29, 36, accent);
        textC(ctx, initial, sx + 40, cy + 29, 15, 0xFFFFFFFF, true);
        text(ctx, name, sx + 68, cy + 21, 13, t.text, true);
        text(ctx, "Shane Client", sx + 68, cy + 38, 11, t.sub, false);
    }

    // ---------- заголовок списка ----------

    private void drawContentHeader(DrawContext ctx, Theme t) {
        float ax = 252, ay = 72, aw = W - 252 - 24;

        boolean searching = search.toString().trim().length() > 0;
        text(ctx, searching ? "Search" : CATS[selectedCat], ax + 6, ay + 18, 20, t.text, true);

        int n = 0;
        for (Mod m : MODS) if (matches(m)) n++;
        String count = n + (n == 1 ? " module" : " modules");
        textR(ctx, count, ax + aw - 4, ay + 18, 13, t.sub, false);
    }

    // ---------- карточки ----------

    private void drawCards(DrawContext ctx, Theme t, int accent) {
        float ax = 252, aw = W - 252 - 24;

        List<Mod> mods = new ArrayList<>();
        for (Mod m : MODS) if (matches(m)) mods.add(m);

        int gap = 14;
        int cols = Math.max(1, (int) ((aw + gap) / (320 + gap)));
        float cardW = (aw - gap * (cols - 1)) / cols;
        float[] colY = new float[cols];
        float enter = anim("enter", 1f, 9f);

        for (Mod m : mods) {
            int col = 0;
            for (int c = 1; c < cols; c++) if (colY[c] < colY[col]) col = c;

            float cx = ax + col * (cardW + gap);
            float cy = VIEW_TOP + colY[col] - scroll + (1f - enter) * 18f;
            float h = cardHeight(m, cardW);

            // рисуем только то, что попадает в область просмотра
            if (cy + h > VIEW_TOP - 30 && cy < VIEW_BOTTOM + 30) {
                drawCard(ctx, t, accent, m, cx, cy, cardW);
            }
            colY[col] += h + gap;
        }

        float maxY = 0f;
        for (float v : colY) maxY = Math.max(maxY, v);
        contentHeight = Math.max(0f, maxY - gap);

        if (mods.isEmpty()) {
            String msg = "No modules found";
            textC(ctx, msg, ax + aw / 2f, VIEW_TOP + 60, 14, t.sub, false);
        }
    }

    private void drawScrollbar(DrawContext ctx, Theme t, float maxScroll) {
        if (maxScroll <= 1f) return;

        float viewH = VIEW_BOTTOM - VIEW_TOP;
        float thumbH = Math.max(36f, viewH * viewH / contentHeight);
        float thumbY = VIEW_TOP + (scroll / maxScroll) * (viewH - thumbH);

        boolean hov = in(W - 22, VIEW_TOP, 18, viewH) || scrollDragging;
        float a = anim("sbHov", hov ? 1f : 0f, 12f);
        ShaneGfx.roundRect(ctx, W - 16, thumbY, 6, thumbH, 3,
                ShaneGfx.withAlpha(ShaneGfx.mix(t.sub, t.text, a), 0.35f + 0.4f * a));

        if (click && in(W - 22, VIEW_TOP, 18, viewH)) {
            scrollDragging = true;
            consumed = true;
        }
    }

    // Рисует карточку модуля
    private void drawCard(DrawContext ctx, Theme t, int accent, Mod m, float x, float y, float w) {
        boolean hasBody = !m.settings.isEmpty();
        float coll = anim("coll" + m.name, m.collapsed || !hasBody ? 0f : 1f, 12f);
        float h = HEADER + (hasBody ? (bodyHeight(m, w) + 16) * coll : 0f);

        // рамка рисуется только при наведении (так быстрее)
        boolean hov = in(x, y, w, h);
        float ha = anim("cardHov" + m.name, hov ? 1f : 0f, 10f);
        if (ha > 0.02f) {
            ShaneGfx.roundBorder(ctx, x, y, w, h, 24, t.card, ShaneGfx.mix(t.border, accent, ha * 0.55f));
        } else {
            ShaneGfx.roundRect(ctx, x, y, w, h, 24, t.card);
        }

        float cy = y + HEADER / 2f;
        boolean on = m.enabled != null && m.enabled.getAsBoolean();
        float onA = anim("ico" + m.name, on ? 1f : 0f, 12f);

        // значок категории, в которой лежит функция
        ShaneIcons.category(ctx, m.cat, x + 20, cy - 8, ShaneGfx.mix(t.sub, accent, onA));

        float nameX = x + 46;
        float nameMaxW = x + w - 20 - nameX;

        if (m.enabled != null) {
            float right = x + w - 20;
            toggleSwitch(ctx, t, accent, "m" + m.name, right - 40, cy - 11, on, m::toggle);
            right -= 40 + 14;

            if (m.key != null) {
                pill(ctx, t, accent, right, cy - 13, m.key.get());
                right -= PILL_W + 12;
            }
            nameMaxW = right - nameX;
        }

        String shown = fit(m.name, 15f, nameMaxW, true);
        text(ctx, shown, nameX, cy, 15, t.text, true);

        // ЛКМ по названию тоже включает/выключает модуль
        if (m.enabled != null && click && in(nameX - 6, y + 10, tw(shown, 15f, true) + 12, HEADER - 20)) {
            m.toggle();
            consumed = true;
        }

        // ПКМ по заголовку сворачивает карточку
        if (hasBody && rclick && in(x, y, w, HEADER)) {
            m.collapsed = !m.collapsed;
            consumed = true;
        }

        // содержимое показываем, когда карточка полностью раскрыта
        if (hasBody && coll >= 0.999f) {
            ShaneGfx.rect(ctx, x + 20, y + HEADER - 1, x + w - 20, y + HEADER, t.border);

            float bx = x + 20, bw = w - 40, by = y + HEADER + 8;
            for (Setting s : m.settings) {
                if (!s.visible.getAsBoolean()) continue;
                drawSetting(ctx, t, accent, m.name + "/" + s.name, s, bx, by, bw);
                by += settingHeight(s, bw);
            }
        }
    }

    private void drawSetting(DrawContext ctx, Theme t, int accent, String key, Setting s,
                             float x, float y, float w) {
        float head = headH(s, w);

        // место справа в строке названия (значение, счётчик, кнопка)
        float reserve = switch (s.kind) {
            case SLIDER, MULTI, COLOR -> 100f;
            case TOGGLE -> 64f;
            case BIND -> PILL_W + 12f;
            case MODE -> 0f;
        };

        text(ctx, fit(s.name, 13f, w - reserve, false), x, y + 11, 13, t.text, false);
        if (!s.desc.isEmpty()) {
            List<String> lines = descLines(s, w);
            for (int i = 0; i < lines.size(); i++) {
                text(ctx, lines.get(i), x, y + 28 + i * 13, 11, t.sub, false);
            }
        }

        switch (s.kind) {
            case SLIDER -> slider(ctx, t, accent, key, x, y, w, head, s);
            case TOGGLE -> toggleSwitch(ctx, t, accent, key, x + w - 40, y + Math.max(0f, (head - 22f) / 2f),
                    s.getB.getAsBoolean(), () -> s.setB.accept(!s.getB.getAsBoolean()));
            case MODE -> segmented(ctx, t, accent, key, x, y + head, w, s);
            case MULTI -> multi(ctx, t, accent, key, x, y, w, head, s);
            case COLOR -> swatches(ctx, t, key, x, y, w, head, s);
            case BIND -> pill(ctx, t, accent, x + w, y + Math.max(0f, (head - 26f) / 2f), s.kb.get());
        }
    }

    // ---------- элементы ----------

    private void toggleSwitch(DrawContext ctx, Theme t, int accent, String key, float x, float y,
                              boolean on, Runnable action) {
        float v = anim("tg" + key, on ? 1f : 0f, 14f);
        ShaneGfx.roundRect(ctx, x, y, 40, 22, 11, ShaneGfx.mix(t.off, accent, v));
        ShaneGfx.circle(ctx, x + 11 + v * 18, y + 11, 16, 0xFFFFFFFF);

        if (click && in(x - 4, y - 4, 48, 30)) {
            action.run();
            consumed = true;
        }
    }

    // Кнопка с клавишей: у всех одинаковая ширина (PILL_W), rightX = правый край
    private void pill(DrawContext ctx, Theme t, int accent, float rightX, float y, KeyBinding kb) {
        boolean waiting = listening == kb;
        String label = waiting ? "Нажмите…" : fit(keyLabel(kb), 11.5f, PILL_W - 16f, false);
        float h = 26f;
        float x = rightX - PILL_W;

        boolean hov = in(x, y, PILL_W, h);
        float ha = anim("pill" + System.identityHashCode(kb), hov ? 1f : 0f, 14f);

        ShaneGfx.roundBorder(ctx, x, y, PILL_W, h, 13, ShaneGfx.mix(t.field, t.hover, ha),
                waiting ? accent : t.border);
        textC(ctx, label, x + PILL_W / 2f, y + h / 2f, 11.5f, waiting ? accent : t.sub, false);

        if (click && hov) {
            listening = waiting ? null : kb;
            if (listening != null) {
                for (int k = GLFW.GLFW_KEY_SPACE; k <= GLFW.GLFW_KEY_LAST; k++) {
                    keyPrev[k] = GLFW.glfwGetKey(win, k) == GLFW.GLFW_PRESS;
                }
            }
            consumed = true;
        }
    }

    private void slider(DrawContext ctx, Theme t, int accent, String key, float x, float y, float w,
                        float head, Setting s) {
        double value = s.getD.getAsDouble();

        // значение справа в строке названия
        String vt = fmt(key, value, s.decimals) + s.unit;
        float cw = tw(vt, 12, true) + 22;
        ShaneGfx.roundRect(ctx, x + w - cw, y, cw, 22, 11, t.field);
        textC(ctx, vt, x + w - cw / 2f, y + 11, 12, t.sub, true);

        float ty = y + head + 6;
        float frac = (float) ((value - s.min) / (s.max - s.min));
        float fr = anim("sl" + key, frac, 28f);
        float fx = x + fr * w;

        ShaneGfx.roundRect(ctx, x, ty - 3, w, 6, 3, t.field);
        ShaneGfx.roundRect(ctx, x, ty - 3, Math.max(6f, fr * w), 6, 3, accent);

        boolean hov = in(x - 8, ty - 13, w + 16, 26);
        boolean dragging = dragSetter != null && key.equals(dragKey);
        float ks = anim("sk" + key, hov || dragging ? 1f : 0f, 16f);
        float d = 16 + 3 * ks;
        if (ks > 0.3f) ShaneGfx.circle(ctx, fx, ty + 1.5f, d, 0x3C000000);
        ShaneGfx.circle(ctx, fx, ty, d, 0xFFFFFFFF);

        if (click && hov) {
            dragX = x;
            dragW = w;
            dragKey = key;
            dragSetter = p -> {
                double v = s.min + p * (s.max - s.min);
                v = Math.round(v / s.step) * s.step;
                v = Math.max(s.min, Math.min(s.max, v));
                s.setD.accept(v);
            };
            consumed = true;
        }
    }

    private void segmented(DrawContext ctx, Theme t, int accent, String key, float x, float cy, float w, Setting s) {
        int selected = s.getI.getAsInt();
        String[] opts = s.options;
        float h = 36;

        ShaneGfx.roundRect(ctx, x, cy, w, h, 18, t.field);

        float segW = (w - 6) / opts.length;
        float hx = anim("seg" + key, selected, 14f);
        ShaneGfx.roundRect(ctx, x + 3 + hx * segW, cy + 3, segW, h - 6, 15,
                ShaneGfx.mix(t.selected, accent, 0.30f));

        for (int k = 0; k < opts.length; k++) {
            float sel = 1f - Math.min(1f, Math.abs(hx - k));
            String label = fit(opts[k], 13f, segW - 14f, true);
            textC(ctx, label, x + 3 + k * segW + segW / 2f, cy + h / 2f, 13,
                    ShaneGfx.mix(t.sub, t.text, sel), true);

            if (click && in(x + 3 + k * segW, cy, segW, h)) {
                s.setI.accept(k);
                consumed = true;
            }
        }
    }

    // Несколько вариантов-"чипов", каждый включается отдельно
    private void multi(DrawContext ctx, Theme t, int accent, String key, float x, float y, float w,
                       float head, Setting s) {
        int mask = s.getI.getAsInt();
        int n = s.options.length;
        int count = Integer.bitCount(mask & ((1 << n) - 1));

        String ct = count + "/" + n;
        float cw = tw(ct, 12, true) + 22;
        ShaneGfx.roundRect(ctx, x + w - cw, y, cw, 22, 11, t.field);
        textC(ctx, ct, x + w - cw / 2f, y + 11, 12, t.sub, true);

        float cx = 0, cy = y + head;
        for (int i = 0; i < n; i++) {
            float chipW = chipW(s.options[i], w);
            if (cx > 0 && cx + chipW > w) {
                cx = 0;
                cy += 38;
            }

            boolean on = (mask & (1 << i)) != 0;
            boolean hov = in(x + cx, cy, chipW, 30);
            float a = anim("chip" + key + i, on ? 1f : 0f, 14f);

            int idle = hov ? t.hover : t.field;
            int active = ShaneGfx.mix(t.selected, accent, 0.35f);
            ShaneGfx.roundRect(ctx, x + cx, cy, chipW, 30, 15, ShaneGfx.mix(idle, active, a));
            textC(ctx, fit(s.options[i], 12f, chipW - 14f, true), x + cx + chipW / 2f, cy + 15, 12,
                    ShaneGfx.mix(t.sub, t.text, a), true);

            if (click && hov) {
                s.setI.accept(mask ^ (1 << i));
                consumed = true;
            }
            cx += chipW + 8;
        }
    }

    private void swatches(DrawContext ctx, Theme t, String key, float x, float y, float w,
                          float head, Setting s) {
        int current = s.getI.getAsInt() & 0xFFFFFF;

        // hex-значение справа в строке названия
        String hex = String.format("#%06X", current);
        float cw = tw(hex, 12, true) + 22;
        ShaneGfx.roundRect(ctx, x + w - cw, y, cw, 22, 11, t.field);
        textC(ctx, hex, x + w - cw / 2f, y + 11, 12, t.sub, true);

        int pr = perRow(w);

        for (int c = 0; c < s.palette.length; c++) {
            int col = c % pr;
            int row = c / pr;
            float cx = x + col * 30 + 11;
            float cy = y + head + row * 30 + 11;
            int rgb = s.palette[c] & 0xFFFFFF;

            boolean hov = in(cx - 13, cy - 13, 26, 26);
            boolean sel = rgb == current;
            float hv = anim("sw" + key + c, hov ? 1f : 0f, 16f);
            float selA = anim("swsel" + key + c, sel ? 1f : 0f, 14f);

            float d = 22 + 3 * hv;
            if (selA > 0.05f) {
                // кольцо вокруг выбранного цвета
                ShaneGfx.circle(ctx, cx, cy, 30, ShaneGfx.withAlpha(t.text, selA));
                ShaneGfx.circle(ctx, cx, cy, 27, ShaneGfx.withAlpha(t.card | 0xFF000000, selA));
            } else if (Math.abs(lum(rgb) - lum(t.card)) < 45) {
                // обводка только у цветов, сливающихся с фоном карточки
                ShaneGfx.circle(ctx, cx, cy, d + 1.5f, t.border);
            }
            ShaneGfx.circle(ctx, cx, cy, d, 0xFF000000 | rgb);

            if (click && hov) {
                s.setI.accept(rgb);
                consumed = true;
            }
        }
    }

    // Esc обрабатываем сами (сначала закрытие окошка и очистка поиска, потом плавное закрытие)
    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}