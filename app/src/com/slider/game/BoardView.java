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

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    public BoardView(Context c) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setListener(Listener l) { listener = l; }

    public void setPieces(int[][] p) {
        pieces = p;
        dragIndex = -1;
        animIndex = -1;
        hintIndex = -1;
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
        cell = Math.min(w / (W + 0.7f), h / (H + 1.0f));
        frame = cell * 0.30f;
        pad = cell * 0.04f;
        ox = (w - cell * W) / 2f;
        oy = (h - cell * H) / 2f - cell * 0.15f;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas cv) {
        // device body
        rect.set(ox - frame, oy - frame, ox + W * cell + frame, oy + H * cell + frame);
        paint.setShader(null);
        paint.setColor(0xFF15171C);
        cv.drawRoundRect(rect, frame * 1.2f, frame * 1.2f, paint);
        stroke.setStrokeWidth(cell * 0.03f);
        stroke.setColor(0xFF2B2F38);
        cv.drawRoundRect(rect, frame * 1.2f, frame * 1.2f, stroke);

        // tray
        rect.set(ox, oy, ox + W * cell, oy + H * cell);
        paint.setColor(0xFF0B0C10);
        cv.drawRoundRect(rect, cell * 0.12f, cell * 0.12f, paint);

        // exit gap at the bottom
        rect.set(ox + cell * 1.05f, oy + H * cell + frame * 0.15f, ox + cell * 2.95f, oy + H * cell + frame * 0.55f);
        paint.setColor(0xFF2ECC71);
        cv.drawRoundRect(rect, frame * 0.2f, frame * 0.2f, paint);

        // goal target
        float gx = ox + cell * Solver.GOAL_X, gy = oy + cell * Solver.GOAL_Y;
        stroke.setColor(0x6646D36F);
        stroke.setStrokeWidth(cell * 0.04f);
        float gcx = gx + cell, gcy = gy + cell;
        path.reset();
        path.moveTo(gcx, gcy - cell * 0.45f);
        path.lineTo(gcx + cell * 0.5f, gcy + cell * 0.42f);
        path.lineTo(gcx - cell * 0.5f, gcy + cell * 0.42f);
        path.close();
        cv.drawPath(path, stroke);
        rect.set(gx + pad * 2, gy + pad * 2, gx + 2 * cell - pad * 2, gy + 2 * cell - pad * 2);
        stroke.setStrokeWidth(cell * 0.025f);
        cv.drawRoundRect(rect, cell * 0.15f, cell * 0.15f, stroke);

        // grid dots
        paint.setColor(0xFF1E2129);
        for (int x = 1; x < W; x++)
            for (int y = 1; y < H; y++)
                cv.drawCircle(ox + x * cell, oy + y * cell, cell * 0.03f, paint);

        // clip to tray + exit so the winning piece slides out of view
        cv.save();
        cv.clipRect(ox - frame, oy - frame, ox + W * cell + frame, oy + H * cell + frame * 0.35f);
        for (int i = 0; i < pieces.length; i++) if (i != dragIndex && i != animIndex) drawPiece(cv, i, 0, 0);
        if (animIndex >= 0) drawPiece(cv, animIndex, animOffsetX, animOffsetY);
        if (dragIndex >= 0) {
            drawPiece(cv, dragIndex, dragAxis == 0 ? dragOffset : 0, dragAxis == 1 ? dragOffset : 0);
        }
        cv.restore();

        if (hintIndex >= 0 && hintIndex < pieces.length) drawHint(cv);
    }

    private void drawPiece(Canvas cv, int i, float offX, float offY) {
        int[] p = pieces[i];
        float l = ox + p[0] * cell + pad + offX;
        float t = oy + p[1] * cell + pad + offY;
        float r = ox + (p[0] + p[2]) * cell - pad + offX;
        float b = oy + (p[1] + p[3]) * cell - pad + offY;
        int base, light, dark;
        boolean big = p[2] == 2 && p[3] == 2;
        if (big) { base = 0xFFE8413A; light = 0xFFFF6F66; dark = 0xFFB02A25; }
        else if (p[2] == 1 && p[3] == 1) { base = 0xFFF5C518; light = 0xFFFFDD55; dark = 0xFFC79A00; }
        else { base = 0xFF2F6FE0; light = 0xFF5A93FF; dark = 0xFF1E4FA8; }

        float rad = cell * 0.14f;
        // shadow / side
        rect.set(l, t + cell * 0.05f, r, b + cell * 0.02f);
        paint.setShader(null);
        paint.setColor(dark);
        cv.drawRoundRect(rect, rad, rad, paint);
        // top face with gradient
        rect.set(l, t, r, b - cell * 0.04f);
        paint.setShader(new LinearGradient(l, t, r, b, light, base, Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, rad, rad, paint);
        paint.setShader(null);

        // inner bevel
        float in = cell * 0.13f;
        rect.set(l + in, t + in, r - in, b - cell * 0.04f - in);
        stroke.setStrokeWidth(cell * 0.035f);
        stroke.setColor(0x33000000 | (dark & 0x00FFFFFF));
        stroke.setAlpha(140);
        float cx = (l + r) / 2f, cy = (t + b - cell * 0.04f) / 2f;

        if (big) {
            // triangle emblem
            stroke.setColor(0xCCFFD0CC);
            stroke.setStrokeWidth(cell * 0.07f);
            float s = cell * 0.55f;
            path.reset();
            path.moveTo(cx, cy - s);
            path.lineTo(cx + s, cy + s * 0.75f);
            path.lineTo(cx - s, cy + s * 0.75f);
            path.close();
            cv.drawPath(path, stroke);
            stroke.setColor(0x55000000);
            stroke.setStrokeWidth(cell * 0.03f);
            cv.drawRoundRect(rect, rad * 0.7f, rad * 0.7f, stroke);
        } else if (p[2] == 1 && p[3] == 1) {
            // cross + ring, like a button cap
            stroke.setColor(0x66A07A00);
            stroke.setStrokeWidth(cell * 0.03f);
            cv.drawLine(l + in * 0.6f, t + in * 0.6f, r - in * 0.6f, b - cell * 0.04f - in * 0.6f, stroke);
            cv.drawLine(r - in * 0.6f, t + in * 0.6f, l + in * 0.6f, b - cell * 0.04f - in * 0.6f, stroke);
            paint.setColor(light);
            cv.drawCircle(cx, cy, cell * 0.16f, paint);
            stroke.setColor(0x99A07A00);
            cv.drawCircle(cx, cy, cell * 0.16f, stroke);
            cv.drawCircle(cx, cy, cell * 0.06f, stroke);
        } else {
            // long groove
            stroke.setColor(0x881A3F88);
            stroke.setStrokeWidth(cell * 0.04f);
            float g = cell * 0.12f;
            if (p[3] == 2) rect.set(cx - g, t + in * 1.3f, cx + g, b - cell * 0.04f - in * 1.3f);
            else rect.set(l + in * 1.3f, cy - g, r - in * 1.3f, cy + g);
            cv.drawRoundRect(rect, g, g, stroke);
            stroke.setColor(0x44FFFFFF);
            stroke.setStrokeWidth(cell * 0.025f);
            rect.set(l + in * 0.5f, t + in * 0.5f, r - in * 0.5f, b - cell * 0.04f - in * 0.5f);
            cv.drawRoundRect(rect, rad * 0.6f, rad * 0.6f, stroke);
        }
    }

    private void drawHint(Canvas cv) {
        int[] p = pieces[hintIndex];
        float l = ox + p[0] * cell, t = oy + p[1] * cell;
        float r = l + p[2] * cell, b = t + p[3] * cell;
        int a = (int) (255 * Math.min(1f, hintAlpha * 1.5f));
        stroke.setColor(0xFFFFFFFF);
        stroke.setAlpha(a);
        stroke.setStrokeWidth(cell * 0.06f);
        rect.set(l + pad, t + pad, r - pad, b - pad);
        cv.drawRoundRect(rect, cell * 0.14f, cell * 0.14f, stroke);
        // arrow
        float cx = (l + r) / 2f, cy = (t + b) / 2f;
        float ex = cx + hintDx * cell * 0.9f, ey = cy + hintDy * cell * 0.9f;
        stroke.setStrokeWidth(cell * 0.1f);
        cv.drawLine(cx, cy, ex, ey, stroke);
        float hs = cell * 0.25f;
        path.reset();
        path.moveTo(ex + hintDx * hs, ey + hintDy * hs);
        path.lineTo(ex - hintDy * hs, ey + hintDx * hs);
        path.lineTo(ex + hintDy * hs, ey - hintDx * hs);
        path.close();
        paint.setShader(null);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(a);
        cv.drawPath(path, paint);
        paint.setAlpha(255);
        stroke.setAlpha(255);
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
