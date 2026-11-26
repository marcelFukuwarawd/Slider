package com.slider.game;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.ArrayList;
import java.util.List;

/** Draws the 4x5 board and handles dragging pieces. */
public class BoardView extends View {

    public interface Listener {
        void onMoved(int index, int axis, int cells);
        void onSolved();
    }

    private static final int W = Solver.W, H = Solver.H;

    private int[][] pieces = new int[0][];
    private Listener listener;
    private boolean locked;

    // layout
    private float cell, ox, oy, pad, frame;

    // drag state
    private int dragIndex = -1;
    private int dragAxis = -1; // 0 = x, 1 = y
    private float downX, downY, dragOffset, minOff, maxOff;

    // snap / win animation
    private int animIndex = -1;
    private float animOffsetX, animOffsetY;

    // hint
    private int hintIndex = -1, hintDx, hintDy;
    private float hintAlpha;

    // move glow: steady while dragging, then a pulse that fades out after the piece lands
    private int glowIndex = -1;
    private float glowLevel;
    private ValueAnimator glowAnim;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    public BoardView(Context c) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        setContentDescription("Tabuleiro");
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setListener(Listener l) { listener = l; }

    public void setPieces(int[][] p) {
        pieces = p;
        dragIndex = -1;
        animIndex = -1;
        hintIndex = -1;
        glowIndex = -1;
        if (glowAnim != null) glowAnim.cancel();
        locked = Solver.solved(p);
        invalidate();
    }

    public int[][] getPieces() { return pieces; }

    public void setLocked(boolean l) { locked = l; }

    public void showHint(int index, int dx, int dy) {
        hintIndex = index; hintDx = dx; hintDy = dy;
        ValueAnimator a = ValueAnimator.ofFloat(1f, 0f);
        a.setDuration(2200);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                hintAlpha = (Float) v.getAnimatedValue();
                if (hintAlpha <= 0f) hintIndex = -1;
                invalidate();
            }
        });
        a.start();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getSize(hSpec);
        // board aspect: 4 wide, 5 tall, plus frame and exit lip
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cell = Math.min(w / 4.75f, h / 6.3f);
        frame = cell * 0.3f;
        bottomLip = cell * 0.78f;
        pad = cell * 0.035f;
        ox = (w - cell * W) / 2f;
        float total = frame + H * cell + bottomLip;
        oy = (h - total) / 2f + frame;
    }

    // ---------------------------------------------------------------- drawing

    private float bottomLip;

    @Override
    protected void onDraw(Canvas cv) {
        float bw = W * cell, bh = H * cell;
        // outer frame with gold rim
        rect.set(ox - frame, oy - frame, ox + bw + frame, oy + bh + bottomLip);
        float fr = cell * 0.36f;
        Ui.glowRect(cv, rect, fr, 0xFFFFA726, cell * 0.22f, 120);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0xFF1A2E5C, 0xFF0D1A3A, Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, fr, fr, paint);
        paint.setShader(null);
        stroke.setStrokeWidth(cell * 0.035f);
        stroke.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                new int[]{0xFFFFD27A, 0xFF8A6A3A, 0xFFFFB547}, null, Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, fr, fr, stroke);
        stroke.setShader(null);
        // inner bevel line
        rect.inset(cell * 0.06f, cell * 0.06f);
        stroke.setStrokeWidth(cell * 0.015f);
        stroke.setColor(0x553D6BC4);
        cv.drawRoundRect(rect, fr * 0.8f, fr * 0.8f, stroke);

        // tray
        rect.set(ox - cell * 0.03f, oy - cell * 0.03f, ox + bw + cell * 0.03f, oy + bh + cell * 0.03f);
        paint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0xFF07112A, 0xFF0A1734, Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, paint);
        paint.setShader(null);
        stroke.setStrokeWidth(cell * 0.02f);
        stroke.setColor(0xFF1C3566);
        cv.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, stroke);

        // grid dots
        paint.setColor(0xFF1B3263);
        for (int x = 0; x <= W; x++)
            for (int y = 0; y <= H; y++) {
                if ((x == 0 || x == W) && (y == 0 || y == H)) continue;
                cv.drawCircle(ox + x * cell, oy + y * cell, cell * 0.035f, paint);
            }

        // goal outline
        float gx = ox + cell * Solver.GOAL_X, gy = oy + cell * Solver.GOAL_Y;
        rect.set(gx + pad * 1.5f, gy + pad * 1.5f, gx + 2 * cell - pad * 1.5f, gy + 2 * cell - pad * 1.5f);
        Ui.glowRect(cv, rect, cell * 0.16f, Ui.GREEN, cell * 0.16f, 150);
        paint.setColor(0x2210C040);
        cv.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, paint);
        stroke.setColor(Ui.GREEN);
        stroke.setStrokeWidth(cell * 0.04f);
        cv.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, stroke);
        float gcx = gx + cell, gcy = gy + cell * 1.05f, ts = cell * 0.55f;
        path.reset();
        path.moveTo(gcx, gcy - ts);
        path.lineTo(gcx + ts * 0.95f, gcy + ts * 0.62f);
        path.lineTo(gcx - ts * 0.95f, gcy + ts * 0.62f);
        path.close();
        Ui.glowPath(cv, path, Ui.GREEN, cell * 0.12f, 110, stroke);
        stroke.setStrokeWidth(cell * 0.04f);
        stroke.setColor(Ui.GREEN);
        cv.drawPath(path, stroke);

        // exit slot + green bar
        float ey = oy + bh + bottomLip * 0.42f;
        rect.set(ox + cell * 0.55f, ey - cell * 0.13f, ox + bw - cell * 0.55f, ey + cell * 0.13f);
        paint.setColor(0xFF050B1C);
        cv.drawRoundRect(rect, cell * 0.13f, cell * 0.13f, paint);
        stroke.setStrokeWidth(cell * 0.015f);
        stroke.setColor(0xFF2A4580);
        cv.drawRoundRect(rect, cell * 0.13f, cell * 0.13f, stroke);
        rect.inset(cell * 0.04f, cell * 0.04f);
        Ui.glowRect(cv, rect, cell * 0.09f, Ui.GREEN, cell * 0.14f, 140);
        paint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0xFF8CFF6A, 0xFF1FBF2A, Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, cell * 0.09f, cell * 0.09f, paint);
        paint.setShader(null);

        // pieces (clipped so the winner slides out through the exit)
        cv.save();
        cv.clipRect(ox - frame, oy - frame, ox + bw + frame, oy + bh + cell * 0.04f);
        for (int i = 0; i < pieces.length; i++)
            if (i != dragIndex && i != animIndex && i != glowIndex) drawPiece(cv, i, 0, 0);
        if (glowIndex >= 0 && glowIndex != animIndex && glowIndex != dragIndex) {
            drawGlow(cv, glowIndex, 0, 0, glowLevel);
            drawPiece(cv, glowIndex, 0, 0);
            drawRim(cv, glowIndex, 0, 0, glowLevel);
        }
        if (animIndex >= 0) {
            float lv = animIndex == glowIndex ? glowLevel : 0.8f;
            drawGlow(cv, animIndex, animOffsetX, animOffsetY, lv);
            drawPiece(cv, animIndex, animOffsetX, animOffsetY);
            drawRim(cv, animIndex, animOffsetX, animOffsetY, lv);
        }
        if (dragIndex >= 0) {
            float dx = dragAxis == 0 ? dragOffset : 0, dy = dragAxis == 1 ? dragOffset : 0;
            float lv = dragAxis >= 0 ? 0.8f : 0f;
            if (lv > 0) drawGlow(cv, dragIndex, dx, dy, lv);
            drawPiece(cv, dragIndex, dx, dy);
            if (lv > 0) drawRim(cv, dragIndex, dx, dy, lv);
        }
        cv.restore();

        if (hintIndex >= 0 && hintIndex < pieces.length) drawHint(cv);
    }

    private int glowColor(int[] p) {
        if (p[2] == 2 && p[3] == 2) return 0xFFFF5A4E;
        if (p[2] == 1 && p[3] == 1) return 0xFFFFD54F;
        return 0xFF4FC3FF;
    }

    /** Colored halo around a piece; level 0..1. */
    private void drawGlow(Canvas cv, int i, float offX, float offY, float level) {
        if (level <= 0.01f) return;
        int[] p = pieces[i];
        rect.set(ox + p[0] * cell + pad + offX, oy + p[1] * cell + pad + offY,
                ox + (p[0] + p[2]) * cell - pad + offX, oy + (p[1] + p[3]) * cell - pad + offY);
        Ui.glowRect(cv, rect, cell * 0.16f, glowColor(p), cell * (0.34f + 0.3f * level), (int) (255 * level));
    }

    /** Bright rim light drawn over the piece face. */
    private void drawRim(Canvas cv, int i, float offX, float offY, float level) {
        if (level <= 0.01f) return;
        int[] p = pieces[i];
        rect.set(ox + p[0] * cell + pad + offX, oy + p[1] * cell + pad + offY,
                ox + (p[0] + p[2]) * cell - pad + offX, oy + (p[1] + p[3]) * cell - pad + offY);
        stroke.setShader(null);
        stroke.setStrokeWidth(cell * 0.045f);
        stroke.setColor(Ui.alpha(Ui.lighten(glowColor(p), 0.6f), (int) (220 * level)));
        cv.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, stroke);
        // soft white wash on the face
        paint.setShader(null);
        paint.setColor(Ui.alpha(0xFFFFFFFF, (int) (45 * level)));
        cv.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, paint);
    }

    private void pulseGlow(int idx) {
        if (glowAnim != null) glowAnim.cancel();
        glowIndex = idx;
        glowLevel = 1f;
        glowAnim = ValueAnimator.ofFloat(1f, 0f);
        glowAnim.setDuration(650);
        glowAnim.setInterpolator(new DecelerateInterpolator());
        glowAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                glowLevel = (Float) v.getAnimatedValue();
                if (v.getAnimatedFraction() >= 1f) glowIndex = -1;
                invalidate();
            }
        });
        glowAnim.start();
    }

    private void drawPiece(Canvas cv, int i, float offX, float offY) {
        int[] p = pieces[i];
        float l = ox + p[0] * cell + pad + offX;
        float t = oy + p[1] * cell + pad + offY;
        float r = ox + (p[0] + p[2]) * cell - pad + offX;
        float b = oy + (p[1] + p[3]) * cell - pad + offY;
        boolean big = p[2] == 2 && p[3] == 2;
        boolean small = p[2] == 1 && p[3] == 1;
        int light, base, dark, edge, rim;
        if (big) { light = 0xFFFF6A5C; base = 0xFFE5211B; dark = 0xFF8E0E0B; edge = 0xFFB3140F; rim = 0xFFFF9C90; }
        else if (small) { light = 0xFFFFE45C; base = 0xFFFFC107; dark = 0xFF9A6500; edge = 0xFFD99100; rim = 0xFFFFF1A6; }
        else { light = 0xFF4FA3FF; base = 0xFF1E63F0; dark = 0xFF0B2C86; edge = 0xFF1546B8; rim = 0xFF8FCBFF; }
        float rad = cell * 0.16f;
        float depth = cell * 0.06f;

        // drop shadow
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        for (int k = 3; k >= 1; k--) {
            rect.set(l - k * cell * 0.012f, t + depth, r + k * cell * 0.012f, b + depth * 0.6f + k * cell * 0.015f);
            paint.setColor(0x33000000);
            cv.drawRoundRect(rect, rad, rad, paint);
        }
        // side / thickness
        rect.set(l, t + depth, r, b);
        paint.setColor(dark);
        cv.drawRoundRect(rect, rad, rad, paint);
        // face
        float fb = b - depth;
        rect.set(l, t, r, fb);
        paint.setShader(new LinearGradient(l, t, l + (r - l) * 0.3f, fb, light, base, Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, rad, rad, paint);
        paint.setShader(null);
        // rim light
        stroke.setShader(new LinearGradient(0, t, 0, fb, rim, Ui.alpha(edge, 200), Shader.TileMode.CLAMP));
        stroke.setStrokeWidth(cell * 0.025f);
        rect.set(l + cell * 0.012f, t + cell * 0.012f, r - cell * 0.012f, fb - cell * 0.012f);
        cv.drawRoundRect(rect, rad * 0.9f, rad * 0.9f, stroke);
        stroke.setShader(null);

        float cx = (l + r) / 2f, cy = (t + fb) / 2f;
        float in = cell * 0.12f;
        if (big) {
            // raised inner panel
            rect.set(l + in, t + in, r - in, fb - in);
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, 0xFFFF4A3E, 0xFFD41A15, Shader.TileMode.CLAMP));
            cv.drawRoundRect(rect, rad * 0.8f, rad * 0.8f, paint);
            paint.setShader(null);
            stroke.setStrokeWidth(cell * 0.03f);
            stroke.setColor(0x99FF9A8F);
            cv.drawRoundRect(rect, rad * 0.8f, rad * 0.8f, stroke);
            stroke.setColor(0x66780A08);
            stroke.setStrokeWidth(cell * 0.015f);
            rect.inset(-cell * 0.025f, -cell * 0.025f);
            cv.drawRoundRect(rect, rad * 0.9f, rad * 0.9f, stroke);
            // embossed triangle
            float s = cell * 0.56f, ty = cy + cell * 0.05f;
            path.reset();
            path.moveTo(cx, ty - s);
            path.lineTo(cx + s * 0.98f, ty + s * 0.66f);
            path.lineTo(cx - s * 0.98f, ty + s * 0.66f);
            path.close();
            stroke.setStrokeWidth(cell * 0.12f);
            stroke.setColor(0xFFB3140F);
            cv.save();
            cv.translate(0, cell * 0.025f);
            cv.drawPath(path, stroke);
            cv.restore();
            stroke.setStrokeWidth(cell * 0.1f);
            stroke.setColor(0xFFFF7A6E);
            cv.drawPath(path, stroke);
            stroke.setStrokeWidth(cell * 0.035f);
            stroke.setColor(0xFFE0251F);
            cv.drawPath(path, stroke);
        } else if (small) {
            rect.set(l + in * 0.55f, t + in * 0.55f, r - in * 0.55f, fb - in * 0.55f);
            stroke.setStrokeWidth(cell * 0.022f);
            stroke.setColor(0x99B37300);
            cv.drawRoundRect(rect, rad * 0.6f, rad * 0.6f, stroke);
            cv.drawLine(rect.left + cell * 0.03f, rect.top + cell * 0.03f, rect.right - cell * 0.03f, rect.bottom - cell * 0.03f, stroke);
            cv.drawLine(rect.right - cell * 0.03f, rect.top + cell * 0.03f, rect.left + cell * 0.03f, rect.bottom - cell * 0.03f, stroke);
            float rr = cell * 0.17f;
            paint.setShader(new LinearGradient(0, cy - rr, 0, cy + rr, 0xFFFFE979, 0xFFF0A800, Shader.TileMode.CLAMP));
            cv.drawCircle(cx, cy, rr, paint);
            paint.setShader(null);
            stroke.setStrokeWidth(cell * 0.035f);
            stroke.setColor(0xFFC98600);
            cv.drawCircle(cx, cy, rr, stroke);
            stroke.setStrokeWidth(cell * 0.03f);
            cv.drawCircle(cx, cy, rr * 0.45f, stroke);
            paint.setColor(0x88FFFFFF);
            cv.drawCircle(cx - rr * 0.35f, cy - rr * 0.4f, rr * 0.18f, paint);
        } else {
            // long groove
            float g = cell * 0.15f;
            if (p[3] == 2) rect.set(cx - g, t + in * 1.4f, cx + g, fb - in * 1.4f);
            else rect.set(l + in * 1.4f, cy - g, r - in * 1.4f, cy + g);
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, 0xFF1550D0, 0xFF2D7BFF, Shader.TileMode.CLAMP));
            cv.drawRoundRect(rect, g, g, paint);
            paint.setShader(null);
            stroke.setStrokeWidth(cell * 0.045f);
            stroke.setColor(0xFF0E3A9E);
            cv.drawRoundRect(rect, g, g, stroke);
            stroke.setStrokeWidth(cell * 0.02f);
            stroke.setColor(0x8899D0FF);
            rect.inset(-cell * 0.035f, -cell * 0.035f);
            cv.drawRoundRect(rect, g * 1.2f, g * 1.2f, stroke);
        }

        // gloss highlight on the top of the face
        rect.set(l + rad * 0.5f, t + cell * 0.03f, r - rad * 0.5f, t + Math.min(cell * 0.32f, (fb - t) * 0.3f));
        paint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, rad * 0.7f, rad * 0.7f, paint);
        paint.setShader(null);
        paint.setColor(0x99FFFFFF);
        rect.set(l + cell * 0.07f, t + cell * 0.05f, l + cell * 0.26f, t + cell * 0.1f);
        cv.drawRoundRect(rect, cell * 0.03f, cell * 0.03f, paint);
    }

    private void drawHint(Canvas cv) {
        int[] p = pieces[hintIndex];
        float l = ox + p[0] * cell, t = oy + p[1] * cell;
        float r = l + p[2] * cell, b = t + p[3] * cell;
        int a = (int) (255 * Math.min(1f, hintAlpha * 1.5f));
        rect.set(l + pad, t + pad, r - pad, b - pad);
        Ui.glowRect(cv, rect, cell * 0.16f, 0xFFFFE082, cell * 0.25f, (int) (180 * Math.min(1f, hintAlpha * 1.5f)));
        stroke.setShader(null);
        stroke.setColor(Ui.alpha(0xFFFFF3C4, a));
        stroke.setStrokeWidth(cell * 0.05f);
        cv.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, stroke);
        // arrow
        float cx = (l + r) / 2f, cy = (t + b) / 2f;
        float ex = cx + hintDx * cell * 0.85f, ey = cy + hintDy * cell * 0.85f;
        stroke.setStrokeWidth(cell * 0.14f);
        stroke.setColor(Ui.alpha(0xFF3A2500, a / 2));
        cv.drawLine(cx, cy, ex, ey, stroke);
        stroke.setStrokeWidth(cell * 0.1f);
        stroke.setColor(Ui.alpha(Ui.GOLD_LIGHT, a));
        cv.drawLine(cx, cy, ex, ey, stroke);
        float hs = cell * 0.28f;
        path.reset();
        path.moveTo(ex + hintDx * hs, ey + hintDy * hs);
        path.lineTo(ex - hintDy * hs, ey + hintDx * hs);
        path.lineTo(ex + hintDy * hs, ey - hintDx * hs);
        path.close();
        paint.setShader(null);
        paint.setColor(Ui.alpha(Ui.GOLD_LIGHT, a));
        cv.drawPath(path, paint);
    }

    // ---------------------------------------------------------------- input

    private int pieceAt(float x, float y) {
        int cx = (int) Math.floor((x - ox) / cell), cy = (int) Math.floor((y - oy) / cell);
        for (int i = 0; i < pieces.length; i++) {
            int[] p = pieces[i];
            if (cx >= p[0] && cx < p[0] + p[2] && cy >= p[1] && cy < p[1] + p[3]) return i;
        }
        return -1;
    }

    /** How many free cells the piece can slide in a direction. */
    private int freeCells(int i, int dx, int dy) {
        int n = 0;
        int[] p = pieces[i];
        int x0 = p[0], y0 = p[1];
        while (Solver.canMove(pieces, i, dx, dy)) {
            p[0] += dx; p[1] += dy; n++;
        }
        p[0] = x0; p[1] = y0;
        return n;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (locked || animIndex >= 0) return true;
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragIndex = pieceAt(x, y);
                dragAxis = -1;
                dragOffset = 0;
                downX = x; downY = y;
                if (dragIndex >= 0) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragIndex < 0) return true;
                float ddx = x - downX, ddy = y - downY;
                if (dragAxis < 0) {
                    if (Math.max(Math.abs(ddx), Math.abs(ddy)) < cell * 0.12f) return true;
                    int ax = Math.abs(ddx) > Math.abs(ddy) ? 0 : 1;
                    int fNeg = ax == 0 ? freeCells(dragIndex, -1, 0) : freeCells(dragIndex, 0, -1);
                    int fPos = ax == 0 ? freeCells(dragIndex, 1, 0) : freeCells(dragIndex, 0, 1);
                    if (fNeg + fPos == 0) {
                        // try the other axis before giving up
                        int ax2 = 1 - ax;
                        int gNeg = ax2 == 0 ? freeCells(dragIndex, -1, 0) : freeCells(dragIndex, 0, -1);
                        int gPos = ax2 == 0 ? freeCells(dragIndex, 1, 0) : freeCells(dragIndex, 0, 1);
                        if (gNeg + gPos == 0) return true;
                        ax = ax2; fNeg = gNeg; fPos = gPos;
                    }
                    dragAxis = ax;
                    minOff = -fNeg * cell;
                    maxOff = fPos * cell;
                }
                float raw = dragAxis == 0 ? ddx : ddy;
                dragOffset = Math.max(minOff, Math.min(maxOff, raw));
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragIndex >= 0 && dragAxis >= 0) {
                    int cells = Math.round(dragOffset / cell);
                    finishDrag(dragIndex, dragAxis, cells);
                } else {
                    dragIndex = -1;
                    invalidate();
                }
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void finishDrag(final int idx, final int axis, final int cells) {
        final int[] p = pieces[idx];
        final float from = dragOffset;
        if (axis == 0) p[0] += cells; else p[1] += cells;
        final float startRel = from - cells * cell; // offset relative to the new position
        dragIndex = -1;
        animIndex = idx;
        ValueAnimator a = ValueAnimator.ofFloat(startRel, 0f);
        a.setDuration(110);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                float f = (Float) v.getAnimatedValue();
                animOffsetX = axis == 0 ? f : 0;
                animOffsetY = axis == 1 ? f : 0;
                invalidate();
                if (v.getAnimatedFraction() >= 1f) {
                    animIndex = -1;
                    if (cells != 0) afterMove(idx, axis, cells);
                }
            }
        });
        a.start();
    }

    private void afterMove(int idx, int axis, int cells) {
        hintIndex = -1;
        pulseGlow(idx);
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (listener != null) listener.onMoved(idx, axis, cells);
        if (Solver.solved(pieces)) {
            locked = true;
            playWin();
        }
    }

    private void playWin() {
        int big = -1;
        for (int i = 0; i < pieces.length; i++) if (pieces[i][2] == 2 && pieces[i][3] == 2) big = i;
        final int bi = big;
        animIndex = bi;
        ValueAnimator a = ValueAnimator.ofFloat(0f, cell * 2.6f);
        a.setDuration(650);
        a.setStartDelay(120);
        a.setInterpolator(new android.view.animation.AccelerateInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            boolean fired;
            @Override public void onAnimationUpdate(ValueAnimator v) {
                animOffsetX = 0;
                animOffsetY = (Float) v.getAnimatedValue();
                invalidate();
                if (!fired && v.getAnimatedFraction() >= 1f) {
                    fired = true;
                    if (listener != null) listener.onSolved();
                }
            }
        });
        a.start();
    }

    static int[][] fromBoard(String board) {
        List<int[]> l = Solver.parse(board);
        return l.toArray(new int[0][]);
    }

    static int[][] copy(int[][] p) {
        int[][] c = new int[p.length][];
        for (int i = 0; i < p.length; i++) c[i] = p[i].clone();
        return c;
    }

    static List<int[][]> newHistory() { return new ArrayList<>(); }
}
