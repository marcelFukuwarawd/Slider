package com.slider.game;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private int screen; // 0 menu, 1 levels, 2 game
    private int level;
    private int moves;
    private final List<int[]> history = new ArrayList<>();
    private BoardView board;
    private Ui.StatCard movesCard, bestCard;
    private FrameLayout rootFrame;
    private View overlay;
    private boolean hintBusy;
    private Audio audio;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(Ui.NAVY_TOP);
        getWindow().setNavigationBarColor(Ui.NAVY_BOT);
        prefs = getSharedPreferences("slider", MODE_PRIVATE);
        audio = new Audio(this, prefs);
        showMenu();
    }

    @Override
    protected void onResume() {
        super.onResume();
        audio.onResume();
    }

    @Override
    protected void onPause() {
        audio.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        audio.release();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (overlay != null) closeOverlay();
        else if (screen == 2) showLevels();
        else if (screen == 1) showMenu();
        else super.onBackPressed();
    }

    // ------------------------------------------------------------------ helpers

    private int dp(float v) { return (int) Ui.dp(this, v); }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Ui.BLACK : Ui.BOLD);
        t.setShadowLayer(dp(2), 0, dp(1), 0xAA000000);
        return t;
    }

    /** Every screen: gradient background + vertical content column (+ room for overlays). */
    private LinearLayout newScreen() {
        overlay = null;
        rootFrame = new FrameLayout(this);
        rootFrame.setBackground(new Ui.Background());
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(col, new FrameLayout.LayoutParams(MATCH, MATCH));
        setContentView(rootFrame);
        return col;
    }

    private int best(int i) { return prefs.getInt("best_" + i, 0); }

    private int solvedCount() {
        int n = 0;
        for (int i = 0; i < Levels.count(); i++) if (best(i) > 0) n++;
        return n;
    }

    private int firstUnsolved() {
        int i = 0;
        while (i < Levels.count() && best(i) > 0) i++;
        return i;
    }

    /** The first unsolved level and the two after it are playable. */
    private boolean unlocked(int i) { return i <= firstUnsolved() + 2 || best(i) > 0; }

    private int stars(int i) {
        int b = best(i);
        if (b == 0) return 0;
        int min = Levels.minMoves(i);
        if (b <= min) return 3;
        if (b <= min * 3 / 2 + 2) return 2;
        return 1;
    }

    // ------------------------------------------------------------------ menu

    private void showMenu() {
        screen = 0;
        LinearLayout col = newScreen();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(20), dp(28), dp(20), dp(24));

        col.addView(new Ui.TitlePill(this, "SLIDER", "", true), new LinearLayout.LayoutParams(MATCH, dp(84)));
        TextView sub = text("Quebra-cabeça de blocos deslizantes", 15, Ui.TEXT_DIM, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, dp(4));
        col.addView(sub);

        BoardView preview = new BoardView(this);
        preview.setPieces(BoardView.fromBoard("baacbaacdeefdghfi..j"));
        preview.setLocked(true);
        col.addView(preview, new LinearLayout.LayoutParams(MATCH, 0, 1));

        TextView prog = text(solvedCount() + " / " + Levels.count() + " fases concluídas", 15, Ui.GOLD, true);
        prog.setGravity(Gravity.CENTER);
        prog.setPadding(0, dp(6), 0, dp(10));
        col.addView(prog);

        col.addView(new Ui.GlossButton(this, "Jogar", Ui.Icon.PLAY, Ui.Style.GOLD, new View.OnClickListener() {
            @Override public void onClick(View v) { startLevel(Math.min(firstUnsolved(), Levels.count() - 1)); }
        }).textSize(22), new LinearLayout.LayoutParams(dp(280), dp(78)));
        LinearLayout row = new LinearLayout(this);
        row.addView(new Ui.GlossButton(this, "Fases", Ui.Icon.GRID, Ui.Style.BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { showLevels(); }
        }), new LinearLayout.LayoutParams(0, dp(70), 1));
        row.addView(new Ui.GlossButton(this, "Como jogar", Ui.Icon.HELP, Ui.Style.DARK, new View.OnClickListener() {
            @Override public void onClick(View v) { showHelp(); }
        }), new LinearLayout.LayoutParams(0, dp(70), 1));
        col.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout toggles = new LinearLayout(this);
        toggles.setGravity(Gravity.CENTER);
        toggles.addView(new Ui.GlossButton(this, "Música", audio.musicOn() ? Ui.Icon.MUSIC : Ui.Icon.MUSIC_OFF, Ui.Style.DARK,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { audio.setMusic(!audio.musicOn()); showMenu(); }
                }).textSize(15), new LinearLayout.LayoutParams(dp(150), dp(60)));
        toggles.addView(new Ui.GlossButton(this, "Sons", audio.sfxOn() ? Ui.Icon.SOUND : Ui.Icon.SOUND_OFF, Ui.Style.DARK,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        audio.setSfx(!audio.sfxOn());
                        audio.move(1);
                        showMenu();
                    }
                }).textSize(15), new LinearLayout.LayoutParams(dp(150), dp(60)));
        col.addView(toggles, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    // ------------------------------------------------------------------ overlay panels

    private LinearLayout openOverlay(boolean dismissable) {
        closeOverlay();
        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0xB0020614);
        dim.setClickable(true);
        if (dismissable) {
            dim.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { closeOverlay(); }
            });
        }
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setBackground(new Ui.Panel(0xFF4A7BD0, dp(26), dp(8)));
        panel.setPadding(dp(26), dp(22), dp(26), dp(22));
        panel.setClickable(true);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER);
        flp.setMargins(dp(18), 0, dp(18), 0);
        dim.addView(panel, flp);
        rootFrame.addView(dim, new FrameLayout.LayoutParams(MATCH, MATCH));
        overlay = dim;
        dim.setAlpha(0f);
        dim.animate().alpha(1f).setDuration(180).start();
        panel.setScaleX(0.85f);
        panel.setScaleY(0.85f);
        panel.animate().scaleX(1f).scaleY(1f).setDuration(220).start();
        return panel;
    }

    private void closeOverlay() {
        if (overlay != null) {
            rootFrame.removeView(overlay);
            overlay = null;
        }
    }

    private void showHelp() {
        LinearLayout p = openOverlay(true);
        p.addView(new Ui.TitlePill(this, "Como jogar", "", false), new LinearLayout.LayoutParams(MATCH, dp(66)));
        TextView t = text("• Arraste os blocos para deslizá-los pelos espaços vazios.\n\n"
                + "• Leve o bloco vermelho grande até a área verde, na parte de baixo do tabuleiro.\n\n"
                + "• Cada casa percorrida conta como 1 movimento. Termine com o mínimo de movimentos para ganhar 3 estrelas.\n\n"
                + "• Travou? “Dica” mostra o próximo passo da solução ótima e “Desfazer” volta uma jogada.",
                16, 0xFFE3EBFF, false);
        t.setLineSpacing(0, 1.1f);
        t.setPadding(dp(4), dp(14), dp(4), dp(14));
        p.addView(t);
        p.addView(new Ui.GlossButton(this, "Entendi", Ui.Icon.NONE, Ui.Style.GOLD, new View.OnClickListener() {
            @Override public void onClick(View v) { closeOverlay(); }
        }), new LinearLayout.LayoutParams(dp(220), dp(70)));
    }

    // ------------------------------------------------------------------ level select

    private void showLevels() {
        screen = 1;
        LinearLayout col = newScreen();
        col.setPadding(dp(12), dp(14), dp(12), 0);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new Ui.GlossButton(this, "", Ui.Icon.BACK, Ui.Style.DARK, new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(); }
        }), new LinearLayout.LayoutParams(dp(78), dp(70)));
        top.addView(new Ui.TitlePill(this, "Fases", solvedCount() + "/" + Levels.count(), true),
                new LinearLayout.LayoutParams(0, dp(76), 1));
        top.addView(new View(this), new LinearLayout.LayoutParams(dp(30), 1));
        col.addView(top);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        GridLayout grid = new GridLayout(this);
        final int cols = 4;
        grid.setColumnCount(cols);
        grid.setPadding(0, dp(8), 0, dp(40));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int size = (screenW - dp(24)) / cols;
        int next = firstUnsolved();
        for (int i = 0; i < Levels.count(); i++) {
            final int idx = i;
            int state = !unlocked(i) ? 0 : best(i) > 0 ? 3 : i == next ? 2 : 1;
            int min = Levels.minMoves(i);
            int diff = min < 30 ? 0 : min < 70 ? 1 : 2;
            Ui.LevelTile tile = new Ui.LevelTile(this, i + 1, stars(i), state, diff, new View.OnClickListener() {
                @Override public void onClick(View v) { startLevel(idx); }
            });
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = size;
            glp.height = size;
            grid.addView(tile, glp);
        }
        sv.addView(grid);
        col.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1));
        if (next > 8) {
            final int row = (next / cols) - 1;
            final ScrollView fsv = sv;
            final int y = row * size;
            sv.post(new Runnable() { @Override public void run() { fsv.scrollTo(0, y); } });
        }
    }

    // ------------------------------------------------------------------ game

    private void startLevel(int i) {
        screen = 2;
        level = i;
        moves = 0;
        history.clear();
        hintBusy = false;

        LinearLayout col = newScreen();
        col.setPadding(dp(10), dp(12), dp(10), dp(14));

        // top bar
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new Ui.GlossButton(this, "", Ui.Icon.BACK, Ui.Style.DARK, new View.OnClickListener() {
            @Override public void onClick(View v) { showLevels(); }
        }), new LinearLayout.LayoutParams(dp(78), dp(70)));
        top.addView(new Ui.TitlePill(this, "Fase", String.valueOf(i + 1), true), new LinearLayout.LayoutParams(0, dp(76), 1));
        top.addView(new Ui.StarsView(this, stars(i)), new LinearLayout.LayoutParams(dp(104), dp(50)));
        col.addView(top);

        // stats
        LinearLayout stats = new LinearLayout(this);
        stats.setPadding(0, dp(6), 0, dp(2));
        movesCard = new Ui.StatCard(this, "Movimentos", "0", Ui.StatIcon.STEPS, Ui.BLUE_EDGE, 0xFFFFFFFF, 0xFFD5E0FF);
        Ui.StatCard minCard = new Ui.StatCard(this, "Mínimo", String.valueOf(Levels.minMoves(i)), Ui.StatIcon.TROPHY,
                Ui.GREEN, 0xFFB6FF8A, 0xFF2BD12B);
        bestCard = new Ui.StatCard(this, "Recorde", best(i) > 0 ? String.valueOf(best(i)) : "—", Ui.StatIcon.CROWN,
                Ui.BLUE_EDGE, Ui.GOLD_LIGHT, 0xFFFFA000);
        stats.addView(movesCard, new LinearLayout.LayoutParams(0, dp(90), 1));
        stats.addView(minCard, new LinearLayout.LayoutParams(0, dp(90), 1));
        stats.addView(bestCard, new LinearLayout.LayoutParams(0, dp(90), 1));
        col.addView(stats);

        board = new BoardView(this);
        board.setPieces(BoardView.fromBoard(Levels.board(i)));
        board.setListener(new BoardView.Listener() {
            @Override public void onMoved(int index, int axis, int cells) {
                history.add(new int[]{index, axis, cells});
                moves += Math.abs(cells);
                movesCard.setValue(String.valueOf(moves));
                audio.move(Math.abs(cells));
            }
            @Override public void onSolved() { onWin(); }
        });
        col.addView(board, new LinearLayout.LayoutParams(MATCH, 0, 1));

        // bottom controls
        LinearLayout bottom = new LinearLayout(this);
        bottom.addView(new Ui.GlossButton(this, "Desfazer", Ui.Icon.UNDO, Ui.Style.BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { undo(); }
        }).textSize(17), new LinearLayout.LayoutParams(0, dp(76), 1));
        bottom.addView(new Ui.GlossButton(this, "Reiniciar", Ui.Icon.RESTART, Ui.Style.DARK, new View.OnClickListener() {
            @Override public void onClick(View v) { startLevel(level); }
        }).textSize(17), new LinearLayout.LayoutParams(0, dp(76), 1));
        bottom.addView(new Ui.GlossButton(this, "Dica", Ui.Icon.BULB, Ui.Style.GOLD, new View.OnClickListener() {
            @Override public void onClick(View v) { hint(); }
        }).textSize(17), new LinearLayout.LayoutParams(0, dp(76), 1));
        col.addView(bottom);
    }

    private void undo() {
        if (history.isEmpty() || Solver.solved(board.getPieces())) return;
        int[] m = history.remove(history.size() - 1);
        int[][] p = BoardView.copy(board.getPieces());
        p[m[0]][m[1]] -= m[2];
        moves = Math.max(0, moves - Math.abs(m[2]));
        movesCard.setValue(String.valueOf(moves));
        board.setPieces(p);
    }

    private void hint() {
        if (hintBusy || Solver.solved(board.getPieces())) return;
        hintBusy = true;
        final int[][] snap = BoardView.copy(board.getPieces());
        final int lvl = level;
        final BoardView b = board;
        new Thread(new Runnable() {
            @Override public void run() {
                final Solver.Result r = Solver.solve(snap);
                ui.post(new Runnable() {
                    @Override public void run() {
                        hintBusy = false;
                        if (screen != 2 || level != lvl || board != b) return;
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

    private void onWin() {
        audio.win();
        int prev = best(level);
        boolean record = prev == 0 || moves < prev;
        if (record) prefs.edit().putInt("best_" + level, moves).apply();
        bestCard.setValue(String.valueOf(best(level)));
        int min = Levels.minMoves(level);
        int earned = moves <= min ? 3 : moves <= min * 3 / 2 + 2 ? 2 : 1;

        LinearLayout p = openOverlay(false);
        p.addView(new Ui.TitlePill(this, "Parabéns!", "", true), new LinearLayout.LayoutParams(MATCH, dp(76)));
        p.addView(new Ui.StarsView(this, earned), new LinearLayout.LayoutParams(dp(220), dp(84)));
        String msg = "Resolvido em " + moves + " movimentos\nMínimo possível: " + min
                + (moves <= min ? "\n\nSolução perfeita!" : record && prev > 0 ? "\n\nNovo recorde!" : "");
        TextView t = text(msg, 18, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(4), 0, dp(16));
        p.addView(t);
        if (level + 1 < Levels.count()) {
            p.addView(new Ui.GlossButton(this, "Próxima fase", Ui.Icon.NEXT, Ui.Style.GOLD, new View.OnClickListener() {
                @Override public void onClick(View v) { startLevel(level + 1); }
            }).textSize(20), new LinearLayout.LayoutParams(MATCH, dp(76)));
        }
        LinearLayout row = new LinearLayout(this);
        row.addView(new Ui.GlossButton(this, "Repetir", Ui.Icon.RESTART, Ui.Style.BLUE, new View.OnClickListener() {
            @Override public void onClick(View v) { startLevel(level); }
        }).textSize(17), new LinearLayout.LayoutParams(0, dp(70), 1));
        row.addView(new Ui.GlossButton(this, "Fases", Ui.Icon.GRID, Ui.Style.DARK, new View.OnClickListener() {
            @Override public void onClick(View v) { showLevels(); }
        }).textSize(17), new LinearLayout.LayoutParams(0, dp(70), 1));
        p.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
    }
}
