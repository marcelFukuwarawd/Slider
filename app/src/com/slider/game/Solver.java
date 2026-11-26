package com.slider.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Breadth-first solver for a 4x5 sliding-block board. One move = one piece sliding one cell. */
public final class Solver {
    public static final int W = 4, H = 5;
    public static final int GOAL_X = 1, GOAL_Y = 3;

    /** Piece as int[]{x, y, w, h}. */
    public static List<int[]> parse(String s) {
        List<int[]> out = new ArrayList<>();
        boolean[] done = new boolean[128];
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '.' || done[c]) continue;
            done[c] = true;
            int minX = 9, minY = 9, maxX = -1, maxY = -1;
            for (int j = 0; j < s.length(); j++) {
                if (s.charAt(j) != c) continue;
                int x = j % W, y = j / W;
                minX = Math.min(minX, x); minY = Math.min(minY, y);
                maxX = Math.max(maxX, x); maxY = Math.max(maxY, y);
            }
            out.add(new int[]{minX, minY, maxX - minX + 1, maxY - minY + 1});
        }
        return out;
    }

    static char type(int w, int h) {
        if (w == 2 && h == 2) return 'A';
        if (w == 1 && h == 2) return 'V';
        if (w == 2 && h == 1) return 'H';
        return 'S';
    }

    /** Canonical key: identical shapes are interchangeable. */
    public static String key(int[][] p) {
        char[] g = new char[W * H];
        java.util.Arrays.fill(g, '.');
        for (int[] q : p) {
            char t = type(q[2], q[3]);
            for (int dy = 0; dy < q[3]; dy++)
                for (int dx = 0; dx < q[2]; dx++) g[(q[1] + dy) * W + q[0] + dx] = t;
        }
        return new String(g);
    }

    public static boolean solved(int[][] p) {
        for (int[] q : p) if (q[2] == 2 && q[3] == 2) return q[0] == GOAL_X && q[1] == GOAL_Y;
        return false;
    }

    static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public static boolean canMove(int[][] p, int i, int dx, int dy) {
        int[] q = p[i];
        int nx = q[0] + dx, ny = q[1] + dy;
        if (nx < 0 || ny < 0 || nx + q[2] > W || ny + q[3] > H) return false;
        for (int j = 0; j < p.length; j++) {
            if (j == i) continue;
            int[] o = p[j];
            if (nx < o[0] + o[2] && o[0] < nx + q[2] && ny < o[1] + o[3] && o[1] < ny + q[3]) return false;
        }
        return true;
    }

    static int[][] copy(int[][] p) {
        int[][] c = new int[p.length][];
        for (int i = 0; i < p.length; i++) c[i] = p[i].clone();
        return c;
    }

    public static final class Result {
        public int distance = -1;
        /** First move on an optimal path: {pieceIndex, dx, dy}, or null if already solved/unsolvable. */
        public int[] firstMove;
    }

    public static Result solve(int[][] start) {
        Result r = new Result();
        if (solved(start)) { r.distance = 0; return r; }
        HashMap<String, int[]> first = new HashMap<>(); // key -> first move
        HashMap<String, Integer> dist = new HashMap<>();
        ArrayDeque<int[][]> q = new ArrayDeque<>();
        String k0 = key(start);
        dist.put(k0, 0);
        first.put(k0, null);
        q.add(start);
        while (!q.isEmpty()) {
            int[][] s = q.poll();
            String ks = key(s);
            int d = dist.get(ks);
            int[] fm = first.get(ks);
            for (int i = 0; i < s.length; i++) {
                for (int[] dir : DIRS) {
                    if (!canMove(s, i, dir[0], dir[1])) continue;
                    int[][] n = copy(s);
                    n[i][0] += dir[0];
                    n[i][1] += dir[1];
                    String kn = key(n);
                    if (dist.containsKey(kn)) continue;
                    int[] nfm = fm == null ? new int[]{i, dir[0], dir[1]} : fm;
                    dist.put(kn, d + 1);
                    first.put(kn, nfm);
                    if (solved(n)) { r.distance = d + 1; r.firstMove = nfm; return r; }
                    q.add(n);
                }
            }
        }
        return r;
    }
}
