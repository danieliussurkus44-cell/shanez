package com.example.shane;

import net.minecraft.client.gui.DrawContext;

// Рисование скруглённых фигур, линий и многоугольников обычными fill-ами (координаты в "пикселях интерфейса").
// Важно для скорости: чем меньше fill-ов за кадр, тем быстрее меню, поэтому одинаковые строки склеиваются.
public final class ShaneGfx {

    // Сглаживание краёв включается только у крупных форм
    private static final int AA_MIN_RADIUS = 24;

    private ShaneGfx() {}

    public static int withAlpha(int argb, float a) {
        int al = (int) ((argb >>> 24) * Math.max(0f, Math.min(1f, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a0 = a >>> 24, r0 = (a >> 16) & 255, g0 = (a >> 8) & 255, b0 = a & 255;
        int a1 = b >>> 24, r1 = (b >> 16) & 255, g1 = (b >> 8) & 255, b1 = b & 255;
        int oa = (int) (a0 + (a1 - a0) * t);
        int or = (int) (r0 + (r1 - r0) * t);
        int og = (int) (g0 + (g1 - g0) * t);
        int ob = (int) (b0 + (b1 - b0) * t);
        return (oa << 24) | (or << 16) | (og << 8) | ob;
    }

    public static void rect(DrawContext c, float x1, float y1, float x2, float y2, int color) {
        if ((color >>> 24) == 0) return;
        int ix1 = Math.round(x1), iy1 = Math.round(y1);
        int ix2 = Math.round(x2), iy2 = Math.round(y2);
        if (ix2 <= ix1 || iy2 <= iy1) return;
        c.fill(ix1, iy1, ix2, iy2, color);
    }

    // Расстояние от левого края до границы окружности в строке i угла
    private static double edgeOf(int r, int i) {
        double dy = r - i - 0.5;
        return r - Math.sqrt(Math.max(0.0, (double) r * r - dy * dy));
    }

    private static int aaLevel(double frac) {
        return frac < 0.2 ? 0 : (frac < 0.6 ? 1 : 2);
    }

    // Скруглённый прямоугольник
    public static void roundRect(DrawContext c, float x, float y, float w, float h, float radius, int color) {
        if ((color >>> 24) == 0) return;

        int x1 = Math.round(x), y1 = Math.round(y);
        int x2 = Math.round(x + w), y2 = Math.round(y + h);
        int bw = x2 - x1, bh = y2 - y1;
        if (bw <= 0 || bh <= 0) return;

        int r = Math.round(Math.min(radius, Math.min(bw, bh) / 2f));
        if (r <= 0) {
            c.fill(x1, y1, x2, y2, color);
            return;
        }

        boolean aa = r >= AA_MIN_RADIUS;

        if (bh - 2 * r > 0) c.fill(x1, y1 + r, x2, y2 - r, color);

        int i = 0;
        while (i < r) {
            double edge = edgeOf(r, i);
            int start = (int) Math.ceil(edge);
            int level = aa ? aaLevel(start - edge) : 0;

            // склеиваем подряд идущие строки с одинаковым отступом
            int j = i + 1;
            while (j < r) {
                double e2 = edgeOf(r, j);
                int s2 = (int) Math.ceil(e2);
                int l2 = aa ? aaLevel(s2 - e2) : 0;
                if (s2 != start || l2 != level) break;
                j++;
            }

            if (x2 - start > x1 + start) {
                c.fill(x1 + start, y1 + i, x2 - start, y1 + j, color);
                c.fill(x1 + start, y2 - j, x2 - start, y2 - i, color);
            }
            if (level > 0 && start > 0) {
                int pc = withAlpha(color, level == 2 ? 0.75f : 0.4f);
                c.fill(x1 + start - 1, y1 + i, x1 + start, y1 + j, pc);
                c.fill(x2 - start, y1 + i, x2 - start + 1, y1 + j, pc);
                c.fill(x1 + start - 1, y2 - j, x1 + start, y2 - i, pc);
                c.fill(x2 - start, y2 - j, x2 - start + 1, y2 - i, pc);
            }
            i = j;
        }
    }

    public static void circle(DrawContext c, float cx, float cy, float d, int color) {
        roundRect(c, cx - d / 2f, cy - d / 2f, d, d, d / 2f, color);
    }

    // Только контур (рамка толщиной 1) скруглённого прямоугольника
    public static void roundOutline(DrawContext c, float x, float y, float w, float h, float radius, int color) {
        if ((color >>> 24) == 0) return;

        int x1 = Math.round(x), y1 = Math.round(y);
        int x2 = Math.round(x + w), y2 = Math.round(y + h);
        int bw = x2 - x1, bh = y2 - y1;
        if (bw < 3 || bh < 3) return;

        int r = Math.round(Math.min(radius, Math.min(bw, bh) / 2f));
        if (r <= 1) {
            c.fill(x1, y1, x2, y1 + 1, color);
            c.fill(x1, y2 - 1, x2, y2, color);
            c.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
            c.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
            return;
        }

        c.fill(x1 + r, y1, x2 - r, y1 + 1, color);
        c.fill(x1 + r, y2 - 1, x2 - r, y2, color);
        if (bh - 2 * r > 0) {
            c.fill(x1, y1 + r, x1 + 1, y2 - r, color);
            c.fill(x2 - 1, y1 + r, x2, y2 - r, color);
        }

        int prev = r;
        for (int i = 0; i < r; i++) {
            int start = (int) Math.ceil(edgeOf(r, i));
            int end = Math.min(r, Math.max(start + 1, prev));
            if (end > start) {
                c.fill(x1 + start, y1 + i, x1 + end, y1 + i + 1, color);
                c.fill(x2 - end, y1 + i, x2 - start, y1 + i + 1, color);
                c.fill(x1 + start, y2 - 1 - i, x1 + end, y2 - i, color);
                c.fill(x2 - end, y2 - 1 - i, x2 - start, y2 - i, color);
            }
            prev = start;
        }
    }

    // Скруглённый прямоугольник с рамкой толщиной 1.
    // Если заливка непрозрачная, рамка рисуется подложкой (быстрее), иначе отдельным контуром.
    public static void roundBorder(DrawContext c, float x, float y, float w, float h, float r,
                                   int fill, int border) {
        if ((fill >>> 24) >= 250) {
            roundRect(c, x, y, w, h, r, border);
            roundRect(c, x + 1, y + 1, w - 2, h - 2, Math.max(0f, r - 1), fill);
        } else {
            roundRect(c, x, y, w, h, r, fill);
            roundOutline(c, x, y, w, h, r, border);
        }
    }

    // Линия толщиной thick (по одному маленькому квадрату на шаг). Только для коротких линий
    public static void line(DrawContext c, float x1, float y1, float x2, float y2, float thick, int color) {
        float dx = x2 - x1, dy = y2 - y1;
        int n = (int) Math.max(Math.abs(dx), Math.abs(dy));
        if (n < 1) n = 1;
        float half = thick / 2f;
        for (int i = 0; i <= n; i++) {
            float px = x1 + dx * i / n;
            float py = y1 + dy * i / n;
            rect(c, px - half, py - half, px + half, py + half, color);
        }
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    // Быстрая линия: одинаковые пиксели склеиваются в длинные полосы,
    // поэтому fill-ов столько, сколько по короткой стороне линии
    public static void lineFast(DrawContext c, float x1, float y1, float x2, float y2, int thick, int color) {
        if ((color >>> 24) == 0) return;
        if (!(Float.isFinite(x1) && Float.isFinite(y1) && Float.isFinite(x2) && Float.isFinite(y2))) return;
        if (Math.abs(x1) > 6000 || Math.abs(y1) > 6000 || Math.abs(x2) > 6000 || Math.abs(y2) > 6000) return;
        if (thick < 1) thick = 1;

        float dx = x2 - x1, dy = y2 - y1;
        if (Math.abs(dx) >= Math.abs(dy)) {
            int ya = Math.round(Math.min(y1, y2));
            int yb = Math.round(Math.max(y1, y2));
            if (ya == yb || dy == 0f) {
                c.fill(Math.round(Math.min(x1, x2)), ya, Math.round(Math.max(x1, x2)) + 1, ya + thick, color);
                return;
            }
            for (int y = ya; y <= yb; y++) {
                float t0 = clamp01(((y - 0.5f) - y1) / dy);
                float t1 = clamp01(((y + 0.5f) - y1) / dy);
                float xa = x1 + dx * t0;
                float xb = x1 + dx * t1;
                c.fill(Math.round(Math.min(xa, xb)), y, Math.round(Math.max(xa, xb)) + 1, y + thick, color);
            }
        } else {
            int xa0 = Math.round(Math.min(x1, x2));
            int xb0 = Math.round(Math.max(x1, x2));
            if (xa0 == xb0 || dx == 0f) {
                c.fill(xa0, Math.round(Math.min(y1, y2)), xa0 + thick, Math.round(Math.max(y1, y2)) + 1, color);
                return;
            }
            for (int x = xa0; x <= xb0; x++) {
                float t0 = clamp01(((x - 0.5f) - x1) / dx);
                float t1 = clamp01(((x + 0.5f) - x1) / dx);
                float ya = y1 + dy * t0;
                float yb = y1 + dy * t1;
                c.fill(x, Math.round(Math.min(ya, yb)), x + thick, Math.round(Math.max(ya, yb)) + 1, color);
            }
        }
    }

    // Линия, обрезанная по прямоугольнику (minX..maxX, minY..maxY): за пределами экрана ничего не рисуется,
    // поэтому длинные линии не создают тысячи лишних fill-ов
    public static void lineClipped(DrawContext c, float x1, float y1, float x2, float y2, int thick, int color,
                                   float minX, float minY, float maxX, float maxY) {
        if (!(Float.isFinite(x1) && Float.isFinite(y1) && Float.isFinite(x2) && Float.isFinite(y2))) return;

        float dx = x2 - x1, dy = y2 - y1;
        float t0 = 0f, t1 = 1f;

        for (int i = 0; i < 4; i++) {
            float p;
            float q;
            switch (i) {
                case 0 -> { p = -dx; q = x1 - minX; }
                case 1 -> { p = dx; q = maxX - x1; }
                case 2 -> { p = -dy; q = y1 - minY; }
                default -> { p = dy; q = maxY - y1; }
            }
            if (p == 0f) {
                if (q < 0f) return;
            } else {
                float r = q / p;
                if (p < 0f) {
                    if (r > t1) return;
                    if (r > t0) t0 = r;
                } else {
                    if (r < t0) return;
                    if (r < t1) t1 = r;
                }
            }
        }
        if (t1 < t0) return;

        lineFast(c, x1 + t0 * dx, y1 + t0 * dy, x1 + t1 * dx, y1 + t1 * dy, thick, color);
    }

    // Заливка выпуклого многоугольника горизонтальными полосами высотой step.
    // Рисуется только внутри прямоугольника minX..maxX, minY..maxY
    public static void fillConvex(DrawContext c, float[] px, float[] py, int n, int color, int step,
                                  float clipMinX, float clipMinY, float clipMaxX, float clipMaxY) {
        if ((color >>> 24) == 0 || n < 3) return;

        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            if (!Float.isFinite(px[i]) || !Float.isFinite(py[i])) return;
            minY = Math.min(minY, py[i]);
            maxY = Math.max(maxY, py[i]);
        }

        int y0 = (int) Math.max(Math.floor(minY), Math.ceil(clipMinY));
        int y1 = (int) Math.min(Math.ceil(maxY), Math.floor(clipMaxY));
        if (step < 1) step = 1;

        for (int y = y0; y < y1; y += step) {
            float yc = y + step / 2f;
            float xmin = Float.MAX_VALUE, xmax = -Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ay = py[i], by = py[j];
                if ((ay <= yc && by > yc) || (by <= yc && ay > yc)) {
                    float t = (yc - ay) / (by - ay);
                    float x = px[i] + t * (px[j] - px[i]);
                    xmin = Math.min(xmin, x);
                    xmax = Math.max(xmax, x);
                }
            }
            if (xmax > xmin) {
                int fx1 = Math.round(Math.max(xmin, clipMinX));
                int fx2 = Math.round(Math.min(xmax, clipMaxX));
                if (fx2 > fx1) c.fill(fx1, y, fx2, Math.min(y + step, y1), color);
            }
        }
    }

    // Мягкий круглый блик: несколько вложенных дисков с малой прозрачностью.
    // bx1..by2 - границы, за которые блик не выходит
    public static void glow(DrawContext c, float cx, float cy, float radius, int rgb, int peakAlpha,
                            float bx1, float by1, float bx2, float by2) {
        int layers = 4;
        int a = Math.max(1, Math.round(peakAlpha / (float) layers));
        int color = (a << 24) | (rgb & 0xFFFFFF);
        int step = 7;

        for (int k = 0; k < layers; k++) {
            float rr = radius * (1f - k / (float) layers);
            for (int dy = (int) -rr; dy <= rr; dy += step) {
                float half = (float) Math.sqrt(Math.max(0f, rr * rr - (float) dy * dy));
                float x1 = Math.max(bx1, cx - half);
                float x2 = Math.min(bx2, cx + half);
                float y1 = Math.max(by1, cy + dy);
                float y2 = Math.min(by2, cy + dy + step);
                if (x2 > x1 && y2 > y1) rect(c, x1, y1, x2, y2, color);
            }
        }
    }
}