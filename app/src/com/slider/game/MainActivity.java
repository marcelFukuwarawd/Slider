package com.slider.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int BG = 0xFF101217;
    private static final int PANEL = 0xFF1C1F26;
    private static final int ACCENT = 0xFFE8413A;
    private static final int BLUE = 0xFF2F6FE0;
    private static final int YELLOW = 0xFFF5C518;
    private static final int GREEN = 0xFF2ECC71;

    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private int screen; // 0 menu, 1 levels, 2 game
    private int level;
    private int moves;
    private final List<int[]> history = new ArrayList<>();
    private BoardView board;
    private TextView movesText, bestText, titleText;
    private boolean hintBusy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        prefs = getSharedPreferences("slider", MODE_PRIVATE);
        showMenu();
    }

    @Override
    public void onBackPressed() {
        if (screen == 2) showLevels();
        else if (screen == 1) showMenu();
        else super.onBackPressed();
    }

    // ------------------------------------------------------------------ helpers

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable roundBg(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Button button(String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(color == YELLOW ? 0xFF1A1A1A : Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(roundBg(color, 14));
        b.setPadding(dp(12), dp(10), dp(12), dp(10));
        b.setOnClickListener(l);
        b.setStateListAnimator(null);
        return b;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int best(int i) { return prefs.getInt("best_" + i, 0); }

    private int solvedCount() {
        int n = 0;
        for (int i = 0; i < Levels.count(); i++) if (best(i) > 0) n++;
        return n;
    }

    /** Levels unlock one at a time: the first unsolved level plus a few more ahead. */
    private boolean unlocked(int i) {
        int firstUnsolved = 0;
        while (firstUnsolved < Levels.count() && best(firstUnsolved) > 0) firstUnsolved++;
        return i <= firstUnsolved + 2 || best(i) > 0;
    }

    private int stars(int i) {
        int b = best(i);
        if (b == 0) return 0;
        int min = Levels.minMoves(i);
        if (b <= min) return 3;
        if (b <= min * 3 / 2 + 2) return 2;
        return 1;
    }

    private static String starString(int n) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 3; i++) s.append(i < n ? "★" : "☆");
        return s.toString();
    }

    // ------------------------------------------------------------------ menu

    private void showMenu() {
        screen = 0;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(BG);
        root.setPadding(dp(32), dp(32), dp(32), dp(32));

        LinearLayout logo = new LinearLayout(this);
        logo.setGravity(Gravity.CENTER);
        int[] cols = {BLUE, ACCENT, BLUE, YELLOW};
        for (int c : cols) {
            View v = new View(this);
            v.setBackground(roundBg(c, 6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c == ACCENT ? 56 : 26), dp(c == YELLOW ? 26 : 56));
            lp.setMargins(dp(3), 0, dp(3), 0);
            lp.gravity = Gravity.BOTTOM;
            logo.addView(v, lp);
        }
        root.addView(logo);

        TextView title = text("SLIDER", 46, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.15f);
        title.setPadding(0, dp(18), 0, 0);
        root.addView(title);
        TextView sub = text("Quebra-cabeça de blocos deslizantes", 15, 0xFF9AA0AE, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        TextView prog = text(solvedCount() + " / " + Levels.count() + " fases concluídas", 14, YELLOW, true);
        prog.setGravity(Gravity.CENTER);
        prog.setPadding(0, dp(16), 0, dp(28));
        root.addView(prog);

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.setMargins(0, dp(8), 0, dp(8));
        root.addView(button("Jogar", ACCENT, new View.OnClickListener() {
            @Override public void onClick(View v) {
                int i = 0;
                while (i < Levels.count() - 1 && best(i) > 0) i++;
                startLevel(i);
            }
        }), blp);
        root.addView(button("Fases", BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { showLevels(); }
        }), blp);
        root.addView(button("Como jogar", YELLOW, new View.OnClickListener() {
            @Override public void onClick(View v) { showHelp(); }
        }), blp);

        setContentView(root);
    }

    private void showHelp() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Como jogar")
                .setMessage("Arraste os blocos para deslizá-los pelos espaços vazios.\n\n"
                        + "Objetivo: levar o bloco vermelho grande até a saída verde, na parte de baixo do tabuleiro.\n\n"
                        + "Cada casa percorrida conta como um movimento. Termine com o número mínimo de movimentos para ganhar 3 estrelas.\n\n"
                        + "Travou? Use “Dica” para ver o próximo movimento da solução ótima, ou “Desfazer” para voltar.")
                .setPositiveButton("Entendi", null)
                .show();
    }

    // ------------------------------------------------------------------ level select

    private void showLevels() {
        screen = 1;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(12), dp(12), dp(8));
        Button back = button("←", PANEL, new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(); }
        });
        top.addView(back, new LinearLayout.LayoutParams(dp(52), dp(44)));
        TextView t = text("Fases", 24, Color.WHITE, true);
        t.setPadding(dp(16), 0, 0, 0);
        top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView cnt = text(solvedCount() + "/" + Levels.count(), 16, YELLOW, true);
        top.addView(cnt);
        root.addView(top);

        ScrollView sv = new ScrollView(this);
        GridLayout grid = new GridLayout(this);
        final int colsN = 5;
        grid.setColumnCount(colsN);
        grid.setPadding(dp(10), dp(4), dp(10), dp(24));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int size = (screenW - dp(20)) / colsN - dp(8);
        for (int i = 0; i < Levels.count(); i++) {
            final int idx = i;
            boolean open = unlocked(i);
            LinearLayout cellV = new LinearLayout(this);
            cellV.setOrientation(LinearLayout.VERTICAL);
            cellV.setGravity(Gravity.CENTER);
            int min = Levels.minMoves(i);
            int col = !open ? 0xFF22252D : best(i) > 0 ? 0xFF233A2C : (min < 30 ? 0xFF1F2D4A : min < 70 ? 0xFF3A2F12 : 0xFF3E1C1B);
            cellV.setBackground(roundBg(col, 12));
            TextView n = text(open ? String.valueOf(i + 1) : "🔒", 20, open ? Color.WHITE : 0xFF555A66, true);
            n.setGravity(Gravity.CENTER);
            cellV.addView(n);
            TextView s = text(open ? starString(stars(i)) : "", 12, YELLOW, false);
            s.setGravity(Gravity.CENTER);
            cellV.addView(s);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = size;
            lp.height = size;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            if (open) {
                cellV.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { startLevel(idx); }
                });
            }
            grid.addView(cellV, lp);
        }
        sv.addView(grid);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    // ------------------------------------------------------------------ game

    private void startLevel(int i) {
        screen = 2;
        level = i;
        moves = 0;
        history.clear();
        hintBusy = false;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        // top bar
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(12), dp(12), dp(4));
        top.addView(button("←", PANEL, new View.OnClickListener() {
            @Override public void onClick(View v) { showLevels(); }
        }), new LinearLayout.LayoutParams(dp(52), dp(44)));
        titleText = text("Fase " + (i + 1), 24, Color.WHITE, true);
        titleText.setPadding(dp(16), 0, 0, 0);
        top.addView(titleText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView st = text(starString(stars(i)), 20, YELLOW, false);
        top.addView(st);
        root.addView(top);

        // stats
        LinearLayout stats = new LinearLayout(this);
        stats.setPadding(dp(12), dp(8), dp(12), dp(0));
        movesText = statBox(stats, "Movimentos", "0", Color.WHITE);
        statBox(stats, "Mínimo", String.valueOf(Levels.minMoves(i)), GREEN);
        bestText = statBox(stats, "Recorde", best(i) > 0 ? String.valueOf(best(i)) : "–", YELLOW);
        root.addView(stats);

        board = new BoardView(this);
        board.setPieces(BoardView.fromBoard(Levels.board(i)));
        board.setListener(new BoardView.Listener() {
            @Override public void onMoved(int index, int axis, int cells) {
                history.add(new int[]{index, axis, cells});
                moves += Math.abs(cells);
                movesText.setText(String.valueOf(moves));
            }
            @Override public void onSolved() { onWin(); }
        });
        root.addView(board, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // bottom controls
        LinearLayout bottom = new LinearLayout(this);
        bottom.setPadding(dp(10), dp(6), dp(10), dp(18));
        addCtl(bottom, button("Desfazer", BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { undo(); }
        }));
        addCtl(bottom, button("Reiniciar", PANEL, new View.OnClickListener() {
            @Override public void onClick(View v) { startLevel(level); }
        }));
        addCtl(bottom, button("Dica", YELLOW, new View.OnClickListener() {
            @Override public void onClick(View v) { hint(); }
        }));
        root.addView(bottom);

        setContentView(root);
    }

    private void undo() {
        if (history.isEmpty() || Solver.solved(board.getPieces())) return;
        int[] m = history.remove(history.size() - 1);
        int[][] p = BoardView.copy(board.getPieces());
        p[m[0]][m[1]] -= m[2];
        moves = Math.max(0, moves - Math.abs(m[2]));
        movesText.setText(String.valueOf(moves));
        board.setPieces(p);
    }

    private void hint() {
        if (hintBusy || Solver.solved(board.getPieces())) return;
        hintBusy = true;
        final int[][] snap = BoardView.copy(board.getPieces());
        final int lvl = level;
        final Toast thinking = Toast.makeText(this, "Pensando…", Toast.LENGTH_SHORT);
        final Runnable showThinking = new Runnable() { @Override public void run() { thinking.show(); } };
        ui.postDelayed(showThinking, 300);
        new Thread(new Runnable() {
            @Override public void run() {
                final Solver.Result r = Solver.solve(snap);
                ui.post(new Runnable() {
                    @Override public void run() {
                        ui.removeCallbacks(showThinking);
                        thinking.cancel();
                        hintBusy = false;
                        if (screen != 2 || level != lvl || board == null) return;
                        if (r.firstMove == null) {
                            Toast.makeText(MainActivity.this, "Sem solução a partir daqui — use Desfazer ou Reiniciar.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        board.showHint(r.firstMove[0], r.firstMove[1], r.firstMove[2]);
                        Toast.makeText(MainActivity.this, "Faltam " + r.distance + " movimentos", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void addCtl(LinearLayout parent, Button b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1);
        lp.setMargins(dp(5), 0, dp(5), 0);
        parent.addView(b, lp);
    }

    private TextView statBox(LinearLayout parent, String label, String value, int color) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(roundBg(PANEL, 12));
        box.setPadding(0, dp(8), 0, dp(8));
        TextView l = text(label, 12, 0xFF9AA0AE, false);
        l.setGravity(Gravity.CENTER);
        TextView v = text(value, 22, color, true);
        v.setGravity(Gravity.CENTER);
        box.addView(l);
        box.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(dp(4), 0, dp(4), 0);
        parent.addView(box, lp);
        return v;
    }

    private void onWin() {
        int prev = best(level);
        boolean record = prev == 0 || moves < prev;
        if (record) prefs.edit().putInt("best_" + level, moves).apply();
        int s = stars(level);
        int min = Levels.minMoves(level);
        String msg = "Você resolveu em " + moves + " movimentos.\nMínimo possível: " + min + "."
                + (record && prev > 0 ? "\n\nNovo recorde!" : "")
                + (moves <= min ? "\n\nSolução perfeita!" : "");
        bestText.setText(String.valueOf(best(level)));
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(starString(s) + "   Parabéns!")
                .setMessage(msg)
                .setCancelable(false)
                .setNegativeButton("Repetir", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { startLevel(level); }
                })
                .setNeutralButton("Fases", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { showLevels(); }
                });
        if (level + 1 < Levels.count()) {
            b.setPositiveButton("Próxima", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) { startLevel(level + 1); }
            });
        }
        b.show();
    }
}
