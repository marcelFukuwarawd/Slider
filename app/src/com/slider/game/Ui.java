package com.slider.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;

/** Glossy "arcade" look: background, buttons, cards, title pill, stars and icons. */
final class Ui {
    private Ui() {}

    // palette
    static final int NAVY_TOP = 0xFF0C2352, NAVY_MID = 0xFF081736, NAVY_BOT = 0xFF040B1F;
    static final int GOLD = 0xFFFFC21A, GOLD_LIGHT = 0xFFFFE27A, GOLD_DARK = 0xFFD98A00;
    static final int CYAN = 0xFF4FC3FF, BLUE_EDGE = 0xFF2E6FD8;
    static final int GREEN = 0xFF3DDC3D, GREEN_DARK = 0xFF16A834;
    static final int TEXT_DIM = 0xFFB9C7E6;

    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    static final Typeface BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL);
    static final Typeface BLACK_ITALIC = Typeface.create("sans-serif-black", Typeface.ITALIC);

    static float dp(Context c, float v) { return v * c.getResources().getDisplayMetrics().density; }

    static int alpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }

    /** Soft glow around a rounded rect, drawn as layered strokes (works with hardware acceleration). */
    static void glowRect(Canvas c, RectF r, float radius, int color, float size, int maxAlpha) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        int steps = 8;
        RectF g = new RectF();
        for (int i = steps; i >= 1; i--) {
            float f = i / (float) steps;
            float w = size * f;
            p.setStrokeWidth(w);
            p.setColor(alpha(color, (int) (maxAlpha * (1 - f) * (1 - f) + maxAlpha * 0.04f)));
            g.set(r);
            c.drawRoundRect(g, radius, radius, p);
        }
    }

    static void glowPath(Canvas c, Path path, int color, float size, int maxAlpha, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        p.setShader(null);
        int steps = 7;
        for (int i = steps; i >= 1; i--) {
            float f = i / (float) steps;
            p.setStrokeWidth(size * f);
            p.setColor(alpha(color, (int) (maxAlpha * (1 - f) * (1 - f) + maxAlpha * 0.05f)));
            c.drawPath(path, p);
        }
    }

    // ------------------------------------------------------------------ background

    static final class Background extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, 0, 0, h, new int[]{NAVY_TOP, NAVY_MID, NAVY_BOT},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            // central haze
            p.setShader(new RadialGradient(w * 0.5f, h * 0.42f, w * 0.9f, 0x552B5CC8, 0x002B5CC8, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(null);

            // faint perspective grid near the bottom
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, w * 0.0015f));
            p.setColor(0x182F6BFF);
            float hy = h * 0.86f;
            for (int i = -6; i <= 6; i++) c.drawLine(w / 2f + i * w * 0.06f, hy, w / 2f + i * w * 0.3f, h, p);
            for (int i = 0; i < 4; i++) {
                float y = hy + (h - hy) * (i * i + 1) / 17f;
                c.drawLine(0, y, w, y, p);
            }

            // light swooshes
            path.reset();
            path.moveTo(-w * 0.05f, h * 0.075f);
            path.cubicTo(w * 0.18f, h * 0.02f, w * 0.35f, h * 0.05f, w * 0.62f, -h * 0.01f);
            glowPath(c, path, CYAN, w * 0.03f, 120, p);
            p.setStrokeWidth(w * 0.0035f);
            p.setColor(0xAA8AD8FF);
            c.drawPath(path, p);

            path.reset();
            path.moveTo(-w * 0.05f, h * 0.885f);
            path.cubicTo(w * 0.2f, h * 0.9f, w * 0.45f, h * 0.97f, w * 1.05f, h * 0.905f);
            glowPath(c, path, 0xFFFF9A1F, w * 0.035f, 130, p);
            p.setStrokeWidth(w * 0.004f);
            p.setColor(0xDDFFD27A);
            c.drawPath(path, p);

            path.reset();
            path.moveTo(-w * 0.05f, h * 0.93f);
            path.cubicTo(w * 0.3f, h * 0.99f, w * 0.7f, h * 0.9f, w * 1.05f, h * 0.95f);
            glowPath(c, path, CYAN, w * 0.03f, 90, p);
            p.setStrokeWidth(w * 0.003f);
            p.setColor(0x9988CCFF);
            c.drawPath(path, p);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    // ------------------------------------------------------------------ glass panel

    /** Dark glass panel with a colored border and outer glow. */
    static void glassPanel(Canvas c, RectF r, float rad, int border, float glow, Paint p) {
        if (glow > 0) glowRect(c, r, rad, border, glow, 110);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0xF0163066, 0xF00A1838, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, p);
        // top sheen
        p.setShader(new LinearGradient(0, r.top, 0, r.top + r.height() * 0.5f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        float sw = Math.max(2f, r.height() * 0.025f);
        p.setStrokeWidth(sw);
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom, lighten(border, 0.45f), border, Shader.TileMode.CLAMP));
        RectF in = new RectF(r.left + sw / 2, r.top + sw / 2, r.right - sw / 2, r.bottom - sw / 2);
        c.drawRoundRect(in, rad, rad, p);
        p.setShader(null);
    }

    /** Shrinks the paint's text size until {@code text} fits in {@code maxW}. */
    static void fit(Paint p, String text, float maxW) {
        float w = p.measureText(text);
        if (w > maxW && w > 0) p.setTextSize(p.getTextSize() * maxW / w);
    }

    /** Arrow head at angle {@code deg} on a circle, pointing along the tangent (dir +1 clockwise, -1 counter-clockwise). */
    static void arrowHead(Canvas c, float cx, float cy, float rad, float deg, int dir, float size, Paint p) {
        double a = Math.toRadians(deg);
        float px = cx + (float) Math.cos(a) * rad, py = cy + (float) Math.sin(a) * rad;
        float tx = (float) -Math.sin(a) * dir, ty = (float) Math.cos(a) * dir; // tangent
        float nx = (float) Math.cos(a), ny = (float) Math.sin(a);              // normal
        Path h = new Path();
        h.moveTo(px + tx * size, py + ty * size);
        h.lineTo(px + nx * size * 0.75f - tx * size * 0.2f, py + ny * size * 0.75f - ty * size * 0.2f);
        h.lineTo(px - nx * size * 0.75f - tx * size * 0.2f, py - ny * size * 0.75f - ty * size * 0.2f);
        h.close();
        p.setStyle(Paint.Style.FILL);
        c.drawPath(h, p);
    }

    static int lighten(int c, float f) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r += (int) ((255 - r) * f); g += (int) ((255 - g) * f); b += (int) ((255 - b) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int darken(int c, float f) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r = (int) (r * (1 - f)); g = (int) (g * (1 - f)); b = (int) (b * (1 - f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Drawable version of {@link #glassPanel} for use as a view background. */
    static final class Panel extends Drawable {
        private final int border;
        private final float radius, glow;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Panel(int border, float radius, float glow) { this.border = border; this.radius = radius; this.glow = glow; }
        @Override public void draw(Canvas c) {
            RectF r = new RectF(getBounds());
            r.inset(glow, glow);
            glassPanel(c, r, radius, border, glow, p);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ------------------------------------------------------------------ level tile

    static final class LevelTile extends View {
        private final int number, stars, state; // state: 0 locked, 1 open, 2 next, 3 solved
        private final int difficulty; // 0 easy, 1 medium, 2 hard
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private boolean pressed;

        LevelTile(Context c, int number, int stars, int state, int difficulty, OnClickListener l) {
            super(c);
            this.number = number; this.stars = stars; this.state = state; this.difficulty = difficulty;
            if (state != 0) { setOnClickListener(l); setClickable(true); }
            setContentDescription("Fase " + number);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { pressed = true; invalidate(); }
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { pressed = false; invalidate(); }
            return super.onTouchEvent(e);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), m = w * 0.07f;
            r.set(m, m, w - m, h - m);
            if (pressed) r.inset(w * 0.02f, w * 0.02f);
            int border = state == 0 ? 0xFF2A3A5E : state == 3 ? GREEN_DARK : state == 2 ? GOLD : BLUE_EDGE;
            glassPanel(c, r, w * 0.2f, border, state == 0 ? 0 : m, p);
            // difficulty strip
            int dc = difficulty == 0 ? 0xFF3D8BFF : difficulty == 1 ? 0xFFFFB300 : 0xFFFF4D40;
            if (state != 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(alpha(dc, 200));
                c.drawRoundRect(new RectF(r.left + w * 0.25f, r.top + h * 0.06f, r.right - w * 0.25f, r.top + h * 0.1f), h * 0.02f, h * 0.02f, p);
            }
            if (state == 0) {
                drawIcon(c, Icon.LOCK, w / 2f, h * 0.5f, w * 0.34f, 0xFF4E5F86, p);
                return;
            }
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(BLACK);
            p.setTextSize(h * 0.34f);
            String s = String.valueOf(number);
            float tw = p.measureText(s);
            Paint.FontMetrics fm = p.getFontMetrics();
            float by = h * 0.45f - (fm.ascent + fm.descent) / 2f;
            p.setColor(0x88000000);
            c.drawText(s, w / 2f - tw / 2f, by + h * 0.02f, p);
            p.setShader(new LinearGradient(0, by + fm.ascent, 0, by, 0xFFFFFFFF,
                    state == 2 ? GOLD : 0xFFBFD3FF, Shader.TileMode.CLAMP));
            c.drawText(s, w / 2f - tw / 2f, by, p);
            p.setShader(null);
            float sr = w * 0.085f;
            for (int i = 0; i < 3; i++) star(c, w / 2f + (i - 1) * sr * 2.3f, h * 0.74f, sr, i < stars, p);
        }
    }

    // ------------------------------------------------------------------ icons

    enum Icon { NONE, BACK, UNDO, RESTART, BULB, PLAY, GRID, HELP, LOCK, NEXT, MUSIC, MUSIC_OFF, SOUND, SOUND_OFF }

    /** Draws an icon centered at (cx, cy) with size s. */
    static void drawIcon(Canvas c, Icon icon, float cx, float cy, float s, int color, Paint p) {
        p.setShader(null);
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path path = new Path();
        RectF r = new RectF();
        float sw = s * 0.15f;
        switch (icon) {
            case BACK: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw * 1.1f);
                c.drawLine(cx - s * 0.38f, cy, cx + s * 0.4f, cy, p);
                path.moveTo(cx - s * 0.02f, cy - s * 0.36f);
                path.lineTo(cx - s * 0.4f, cy);
                path.lineTo(cx - s * 0.02f, cy + s * 0.36f);
                c.drawPath(path, p);
                break;
            }
            case NEXT: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw * 1.1f);
                c.drawLine(cx + s * 0.38f, cy, cx - s * 0.4f, cy, p);
                path.moveTo(cx + s * 0.02f, cy - s * 0.36f);
                path.lineTo(cx + s * 0.4f, cy);
                path.lineTo(cx + s * 0.02f, cy + s * 0.36f);
                c.drawPath(path, p);
                break;
            }
            case UNDO: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw);
                float rad = s * 0.34f;
                r.set(cx - rad, cy - rad, cx + rad, cy + rad);
                c.drawArc(r, 225, 270, false, p); // clockwise from upper-left round to the left
                arrowHead(c, cx, cy, rad, 225, -1, s * 0.26f, p);
                break;
            }
            case RESTART: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw);
                float rad = s * 0.34f;
                r.set(cx - rad, cy - rad, cx + rad, cy + rad);
                c.drawArc(r, 200, 130, false, p);
                c.drawArc(r, 20, 130, false, p);
                arrowHead(c, cx, cy, rad, 330, 1, s * 0.24f, p);
                arrowHead(c, cx, cy, rad, 150, 1, s * 0.24f, p);
                break;
            }
            case BULB: {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new RadialGradient(cx - s * 0.1f, cy - s * 0.25f, s * 0.5f, 0xFFFFF6C8, 0xFFFFB300, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy - s * 0.12f, s * 0.32f, p);
                path.moveTo(cx - s * 0.2f, cy + s * 0.05f);
                path.lineTo(cx + s * 0.2f, cy + s * 0.05f);
                path.lineTo(cx + s * 0.15f, cy + s * 0.25f);
                path.lineTo(cx - s * 0.15f, cy + s * 0.25f);
                path.close();
                c.drawPath(path, p);
                p.setShader(null);
                p.setColor(0xFF5A3A00);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.06f);
                c.drawCircle(cx, cy - s * 0.12f, s * 0.32f, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF6B4E1E);
                r.set(cx - s * 0.16f, cy + s * 0.26f, cx + s * 0.16f, cy + s * 0.47f);
                c.drawRoundRect(r, s * 0.06f, s * 0.06f, p);
                p.setColor(0xFFB79552);
                c.drawRect(cx - s * 0.16f, cy + s * 0.32f, cx + s * 0.16f, cy + s * 0.35f, p);
                c.drawRect(cx - s * 0.16f, cy + s * 0.39f, cx + s * 0.16f, cy + s * 0.42f, p);
                p.setColor(0xCCFFFFFF);
                c.drawCircle(cx - s * 0.12f, cy - s * 0.24f, s * 0.07f, p);
                break;
            }
            case PLAY: {
                p.setStyle(Paint.Style.FILL);
                path.moveTo(cx - s * 0.28f, cy - s * 0.38f);
                path.lineTo(cx + s * 0.4f, cy);
                path.lineTo(cx - s * 0.28f, cy + s * 0.38f);
                path.close();
                c.drawPath(path, p);
                break;
            }
            case GRID: {
                p.setStyle(Paint.Style.FILL);
                float q = s * 0.34f, g = s * 0.08f;
                for (int i = 0; i < 2; i++)
                    for (int j = 0; j < 2; j++) {
                        r.set(cx - q - g / 2 + i * (q + g), cy - q - g / 2 + j * (q + g), cx - g / 2 + i * (q + g), cy - g / 2 + j * (q + g));
                        c.drawRoundRect(r, s * 0.07f, s * 0.07f, p);
                    }
                break;
            }
            case HELP: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw);
                r.set(cx - s * 0.24f, cy - s * 0.42f, cx + s * 0.24f, cy + s * 0.06f);
                c.drawArc(r, 180, 260, false, p);
                c.drawLine(cx + s * 0.02f, cy + s * 0.06f, cx, cy + s * 0.16f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy + s * 0.37f, sw * 0.7f, p);
                break;
            }
            case LOCK: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw * 0.9f);
                r.set(cx - s * 0.22f, cy - s * 0.45f, cx + s * 0.22f, cy + s * 0.05f);
                c.drawArc(r, 180, 180, false, p);
                c.drawLine(cx - s * 0.22f, cy - s * 0.2f, cx - s * 0.22f, cy, p);
                c.drawLine(cx + s * 0.22f, cy - s * 0.2f, cx + s * 0.22f, cy, p);
                p.setStyle(Paint.Style.FILL);
                r.set(cx - s * 0.34f, cy - s * 0.04f, cx + s * 0.34f, cy + s * 0.42f);
                c.drawRoundRect(r, s * 0.08f, s * 0.08f, p);
                break;
            }
            case MUSIC:
            case MUSIC_OFF: {
                p.setStyle(Paint.Style.FILL);
                c.save();
                c.rotate(-20, cx - s * 0.2f, cy + s * 0.3f);
                c.drawOval(new RectF(cx - s * 0.42f, cy + s * 0.14f, cx - s * 0.06f, cy + s * 0.42f), p);
                c.restore();
                c.save();
                c.rotate(-20, cx + s * 0.24f, cy + s * 0.2f);
                c.drawOval(new RectF(cx + s * 0.02f, cy + s * 0.04f, cx + s * 0.38f, cy + s * 0.32f), p);
                c.restore();
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw * 0.8f);
                c.drawLine(cx - s * 0.08f, cy + s * 0.26f, cx - s * 0.08f, cy - s * 0.36f, p);
                c.drawLine(cx + s * 0.36f, cy + s * 0.16f, cx + s * 0.36f, cy - s * 0.46f, p);
                p.setStrokeWidth(sw * 1.2f);
                c.drawLine(cx - s * 0.08f, cy - s * 0.34f, cx + s * 0.36f, cy - s * 0.44f, p);
                if (icon == Icon.MUSIC_OFF) offSlash(c, cx, cy, s, sw, p);
                break;
            }
            case SOUND:
            case SOUND_OFF: {
                p.setStyle(Paint.Style.FILL);
                path.moveTo(cx - s * 0.45f, cy - s * 0.14f);
                path.lineTo(cx - s * 0.26f, cy - s * 0.14f);
                path.lineTo(cx - s * 0.02f, cy - s * 0.38f);
                path.lineTo(cx - s * 0.02f, cy + s * 0.38f);
                path.lineTo(cx - s * 0.26f, cy + s * 0.14f);
                path.lineTo(cx - s * 0.45f, cy + s * 0.14f);
                path.close();
                c.drawPath(path, p);
                if (icon == Icon.SOUND) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(sw * 0.8f);
                    r.set(cx - s * 0.2f, cy - s * 0.24f, cx + s * 0.24f, cy + s * 0.24f);
                    c.drawArc(r, -50, 100, false, p);
                    r.set(cx - s * 0.3f, cy - s * 0.42f, cx + s * 0.44f, cy + s * 0.42f);
                    c.drawArc(r, -50, 100, false, p);
                } else {
                    offSlash(c, cx, cy, s, sw, p);
                }
                break;
            }
            default:
                break;
        }
        p.setShader(null);
    }

    private static void offSlash(Canvas c, float cx, float cy, float s, float sw, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw * 1.1f);
        p.setColor(0xFFFF5A4E);
        c.drawLine(cx - s * 0.45f, cy - s * 0.45f, cx + s * 0.45f, cy + s * 0.45f, p);
    }

    // ------------------------------------------------------------------ star

    static void star(Canvas c, float cx, float cy, float r, boolean filled, Paint p) {
        Path path = new Path();
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5;
            float rr = i % 2 == 0 ? r : r * 0.45f;
            float x = cx + (float) Math.cos(a) * rr, y = cy + (float) Math.sin(a) * rr;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
        p.setStrokeJoin(Paint.Join.ROUND);
        if (filled) {
            glowPath(c, path, 0xFFFFB300, r * 0.5f, 120, p);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, cy - r, 0, cy + r, GOLD_LIGHT, GOLD_DARK, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.1f);
            p.setColor(0xFFB06A00);
            c.drawPath(path, p);
        } else {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x55101C3A);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.17f);
            p.setShader(new LinearGradient(0, cy - r, 0, cy + r, GOLD_LIGHT, GOLD_DARK, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
        }
    }

    static final class StarsView extends View {
        private int count;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        StarsView(Context c, int n) { super(c); count = n; }
        void setCount(int n) { count = n; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth();
            float r = Math.min(h * 0.36f, w / 6.6f);
            float gap = (w - 6 * r) / 4f;
            for (int i = 0; i < 3; i++) star(c, gap + r + i * (2 * r + gap), h / 2f, r, i < count, p);
        }
    }

    // ------------------------------------------------------------------ glossy button

    enum Style {
        BLUE(0xFF3D8BFF, 0xFF1550D8, 0xFF62C8FF, 0xFFFFFFFF),
        DARK(0xFF2A3A5E, 0xFF141E36, 0xFF6F86B8, 0xFFFFFFFF),
        GOLD(0xFFFFD23F, 0xFFF59300, 0xFFFFE89A, 0xFF241500),
        RED(0xFFFF5A4E, 0xFFD01E1E, 0xFFFFA49A, 0xFFFFFFFF),
        GREEN(0xFF5BE65B, 0xFF14A12E, 0xFFAEFFAE, 0xFF06300E);

        final int top, bottom, border, text;
        Style(int t, int b, int br, int tx) { top = t; bottom = b; border = br; text = tx; }
    }

    static final class GlossButton extends View {
        private final String label;
        private final Icon icon;
        private final Style style;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private boolean pressed;
        private float textSp = 19;

        GlossButton(Context c, String label, Icon icon, Style style, OnClickListener l) {
            super(c);
            this.label = label;
            this.icon = icon;
            this.style = style;
            setOnClickListener(l);
            setClickable(true);
            setContentDescription(label != null && !label.isEmpty() ? label : icon.name());
        }

        GlossButton textSize(float sp) { textSp = sp; return this; }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { pressed = true; invalidate(); }
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { pressed = false; invalidate(); }
            return super.onTouchEvent(e);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float m = h * 0.12f;
            float push = pressed ? h * 0.03f : 0;
            r.set(m, m + push, w - m, h - m + push);
            float rad = r.height() * 0.3f;
            int glowColor = style == Style.DARK ? 0xFF3C5A9A : style.top;
            glowRect(c, r, rad, glowColor, m * 1.6f, style == Style.DARK ? 70 : 150);

            // bottom lip
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(darken(style.bottom, 0.35f));
            RectF lip = new RectF(r.left, r.top + h * 0.05f, r.right, r.bottom + h * 0.035f);
            c.drawRoundRect(lip, rad, rad, p);
            // face
            int top = pressed ? darken(style.top, 0.12f) : style.top;
            int bot = pressed ? darken(style.bottom, 0.12f) : style.bottom;
            p.setShader(new LinearGradient(0, r.top, 0, r.bottom, top, bot, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, rad, rad, p);
            // gloss
            RectF gl = new RectF(r.left + rad * 0.3f, r.top + r.height() * 0.06f, r.right - rad * 0.3f, r.top + r.height() * 0.5f);
            p.setShader(new LinearGradient(0, gl.top, 0, gl.bottom, 0x66FFFFFF, 0x08FFFFFF, Shader.TileMode.CLAMP));
            c.drawRoundRect(gl, rad * 0.8f, rad * 0.8f, p);
            p.setShader(null);
            // border
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, h * 0.03f));
            p.setColor(style.border);
            c.drawRoundRect(r, rad, rad, p);

            // content
            boolean hasText = label != null && !label.isEmpty();
            float is = r.height() * (hasText ? 0.42f : 0.5f);
            p.setTypeface(BLACK);
            p.setTextSize(dp(getContext(), textSp));
            float room = r.width() - rad * 0.9f - (icon != Icon.NONE ? is * 1.3f : 0);
            if (hasText) fit(p, label, room);
            float tw = hasText ? p.measureText(label) : 0;
            float gap = hasText && icon != Icon.NONE ? is * 0.35f : 0;
            float total = (icon != Icon.NONE ? is : 0) + gap + tw;
            float x = r.centerX() - total / 2f;
            float cy = r.centerY();
            if (icon != Icon.NONE) {
                int ic = style == Style.GOLD ? 0xFF2A1A00 : (style == Style.BLUE ? 0xFFDDF3FF : 0xFFFFFFFF);
                drawIcon(c, icon, x + is / 2f, cy, is, ic, p);
                x += is + gap;
            }
            if (hasText) {
                p.setStyle(Paint.Style.FILL);
                p.setShader(null);
                Paint.FontMetrics fm = p.getFontMetrics();
                float by = cy - (fm.ascent + fm.descent) / 2f;
                if (style != Style.GOLD && style != Style.GREEN) {
                    p.setColor(0x66000000);
                    c.drawText(label, x, by + h * 0.02f, p);
                }
                p.setColor(style.text);
                c.drawText(label, x, by, p);
            }
        }
    }

    // ------------------------------------------------------------------ stat card

    enum StatIcon { STEPS, TROPHY, CROWN }

    static final class StatCard extends View {
        private final String label;
        private String value;
        private final StatIcon icon;
        private final int border, valueTop, valueBottom;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        StatCard(Context c, String label, String value, StatIcon icon, int border, int valueTop, int valueBottom) {
            super(c);
            this.label = label; this.value = value; this.icon = icon;
            this.border = border; this.valueTop = valueTop; this.valueBottom = valueBottom;
        }

        void setValue(String v) { value = v; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), m = h * 0.06f;
            r.set(m, m, w - m, h - m);
            float rad = h * 0.2f;
            glassPanel(c, r, rad, border, m * 1.4f, p);
            if (border == GREEN) {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0x0022AA44, 0x3322CC44, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rad, rad, p);
                p.setShader(null);
            }
            // label + icon
            p.setTypeface(BOLD);
            p.setTextSize(h * 0.19f);
            float is = h * 0.27f;
            fit(p, label, r.width() - is - h * 0.25f);
            float lw = p.measureText(label);
            float total = is + h * 0.08f + lw;
            float x = w / 2f - total / 2f + h * 0.03f;
            float ly = h * 0.33f;
            drawStatIcon(c, icon, x + is / 2f, ly, is);
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(0xFFDCE6FF);
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(label, x + is + h * 0.08f, ly - (fm.ascent + fm.descent) / 2f, p);
            // value
            p.setTypeface(BLACK);
            p.setTextSize(h * 0.36f);
            fit(p, value, r.width() * 0.85f);
            float vw = p.measureText(value);
            fm = p.getFontMetrics();
            float vy = h * 0.7f - (fm.ascent + fm.descent) / 2f;
            p.setColor(0x88000000);
            c.drawText(value, w / 2f - vw / 2f, vy + h * 0.02f, p);
            p.setShader(new LinearGradient(0, vy + fm.ascent, 0, vy, valueTop, valueBottom, Shader.TileMode.CLAMP));
            c.drawText(value, w / 2f - vw / 2f, vy, p);
            p.setShader(null);
        }

        private void drawStatIcon(Canvas c, StatIcon i, float cx, float cy, float s) {
            Path path = new Path();
            p.setStyle(Paint.Style.FILL);
            switch (i) {
                case STEPS: {
                    p.setColor(0xFFF2F5FF);
                    for (int k = 0; k < 2; k++) {
                        float ox = cx + (k == 0 ? -s * 0.2f : s * 0.2f), oy = cy + (k == 0 ? s * 0.08f : -s * 0.08f);
                        c.save();
                        c.rotate(k == 0 ? -12 : 12, ox, oy);
                        c.drawOval(new RectF(ox - s * 0.15f, oy - s * 0.4f, ox + s * 0.15f, oy + s * 0.12f), p);
                        c.drawOval(new RectF(ox - s * 0.11f, oy + s * 0.18f, ox + s * 0.11f, oy + s * 0.42f), p);
                        c.restore();
                    }
                    break;
                }
                case TROPHY: {
                    p.setShader(new LinearGradient(0, cy - s / 2, 0, cy + s / 2, GOLD_LIGHT, GOLD_DARK, Shader.TileMode.CLAMP));
                    path.moveTo(cx - s * 0.32f, cy - s * 0.45f);
                    path.lineTo(cx + s * 0.32f, cy - s * 0.45f);
                    path.cubicTo(cx + s * 0.32f, cy + s * 0.05f, cx + s * 0.15f, cy + s * 0.12f, cx + s * 0.06f, cy + s * 0.14f);
                    path.lineTo(cx + s * 0.06f, cy + s * 0.3f);
                    path.lineTo(cx + s * 0.25f, cy + s * 0.32f);
                    path.lineTo(cx + s * 0.25f, cy + s * 0.46f);
                    path.lineTo(cx - s * 0.25f, cy + s * 0.46f);
                    path.lineTo(cx - s * 0.25f, cy + s * 0.32f);
                    path.lineTo(cx - s * 0.06f, cy + s * 0.3f);
                    path.lineTo(cx - s * 0.06f, cy + s * 0.14f);
                    path.cubicTo(cx - s * 0.15f, cy + s * 0.12f, cx - s * 0.32f, cy + s * 0.05f, cx - s * 0.32f, cy - s * 0.45f);
                    path.close();
                    c.drawPath(path, p);
                    p.setShader(null);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(s * 0.09f);
                    p.setColor(GOLD);
                    c.drawArc(new RectF(cx - s * 0.52f, cy - s * 0.4f, cx - s * 0.16f, cy - s * 0.02f), 90, 180, false, p);
                    c.drawArc(new RectF(cx + s * 0.16f, cy - s * 0.4f, cx + s * 0.52f, cy - s * 0.02f), 270, 180, false, p);
                    break;
                }
                case CROWN: {
                    p.setShader(new LinearGradient(0, cy - s / 2, 0, cy + s / 2, GOLD_LIGHT, GOLD_DARK, Shader.TileMode.CLAMP));
                    path.moveTo(cx - s * 0.5f, cy - s * 0.2f);
                    path.lineTo(cx - s * 0.25f, cy + s * 0.05f);
                    path.lineTo(cx, cy - s * 0.38f);
                    path.lineTo(cx + s * 0.25f, cy + s * 0.05f);
                    path.lineTo(cx + s * 0.5f, cy - s * 0.2f);
                    path.lineTo(cx + s * 0.4f, cy + s * 0.3f);
                    path.lineTo(cx - s * 0.4f, cy + s * 0.3f);
                    path.close();
                    c.drawPath(path, p);
                    c.drawRect(cx - s * 0.4f, cy + s * 0.34f, cx + s * 0.4f, cy + s * 0.44f, p);
                    p.setShader(null);
                    p.setColor(0xFFE53935);
                    c.drawCircle(cx, cy + s * 0.12f, s * 0.08f, p);
                    p.setColor(GOLD_LIGHT);
                    c.drawCircle(cx - s * 0.5f, cy - s * 0.24f, s * 0.07f, p);
                    c.drawCircle(cx, cy - s * 0.42f, s * 0.07f, p);
                    c.drawCircle(cx + s * 0.5f, cy - s * 0.24f, s * 0.07f, p);
                    break;
                }
            }
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
        }
    }

    // ------------------------------------------------------------------ title pill with laurels

    static final class TitlePill extends View {
        private String prefix, number;
        private final boolean laurels;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        TitlePill(Context c, String prefix, String number, boolean laurels) {
            super(c);
            this.prefix = prefix; this.number = number; this.laurels = laurels;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float lw = laurels ? h * 0.5f : 0;
            r.set(lw, h * 0.16f, w - lw, h * 0.84f);
            float rad = r.height() / 2f;
            // gold under-glow
            glowRect(c, new RectF(r.left + rad, r.bottom - 2, r.right - rad, r.bottom), 1, 0xFFFFA000, h * 0.18f, 150);
            glassPanel(c, r, rad, 0xFF4A7BD0, h * 0.1f, p);
            // gold underline
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(r.left + rad, 0, r.right - rad, 0, new int[]{0x00FFB300, 0xFFFFD54F, 0x00FFB300}, null, Shader.TileMode.CLAMP));
            c.drawRect(r.left + rad, r.bottom - h * 0.035f, r.right - rad, r.bottom, p);
            p.setShader(null);

            if (laurels) {
                laurel(c, r.left, h * 0.5f, lw, h, false);
                laurel(c, r.right, h * 0.5f, lw, h, true);
            }

            // text
            p.setTextSize(r.height() * 0.62f);
            p.setTypeface(BLACK_ITALIC);
            String a = prefix + (number.isEmpty() ? "" : " ");
            fit(p, a + number, r.width() - rad * 1.2f);
            float aw = p.measureText(a);
            float bw = p.measureText(number);
            float x = r.centerX() - (aw + bw) / 2f;
            Paint.FontMetrics fm = p.getFontMetrics();
            float by = r.centerY() - (fm.ascent + fm.descent) / 2f;
            p.setColor(0x99000000);
            c.drawText(a + number, x, by + h * 0.03f, p);
            p.setShader(new LinearGradient(0, by + fm.ascent, 0, by, 0xFFFFFFFF, 0xFFC7D4F0, Shader.TileMode.CLAMP));
            c.drawText(a, x, by, p);
            p.setShader(new LinearGradient(0, by + fm.ascent * 0.8f, 0, by, GOLD_LIGHT, 0xFFFFA000, Shader.TileMode.CLAMP));
            c.drawText(number, x + aw, by, p);
            p.setShader(null);
        }

        /** Laurel branch occupying [x - lw, x] (mirrored for the right side). */
        private void laurel(Canvas c, float x, float cy, float lw, float h, boolean right) {
            c.save();
            if (right) c.scale(-1, 1, x, cy);
            float a = lw * 0.85f, b = h * 0.4f;
            float ecx = x - lw * 0.05f + 0f;
            RectF arc = new RectF(ecx - a, cy - b, ecx + a, cy + b);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(h * 0.035f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setShader(null);
            p.setColor(GOLD_DARK);
            c.drawArc(arc, 115, 130, false, p);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, cy - b, 0, cy + b, GOLD_LIGHT, GOLD_DARK, Shader.TileMode.CLAMP));
            float leaf = h * 0.13f;
            for (int i = 0; i < 6; i++) {
                double ang = Math.toRadians(120 + i * 25);
                float px = arc.centerX() + (float) Math.cos(ang) * a;
                float py = arc.centerY() + (float) Math.sin(ang) * b;
                float deg = (float) Math.toDegrees(ang) + 180; // leaf tips point up along the branch
                for (int side = -1; side <= 1; side += 2) {
                    c.save();
                    c.rotate(deg + side * 42, px, py);
                    c.drawOval(new RectF(px - leaf * 0.32f, py - leaf, px + leaf * 0.32f, py), p);
                    c.restore();
                }
            }
            p.setShader(null);
            c.restore();
        }
    }
}
