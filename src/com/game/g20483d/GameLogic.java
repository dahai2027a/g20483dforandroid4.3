package com.game.g20483d;

import java.util.Random;

/**
 * 4x4x4 三维 2048 核心逻辑。
 * board[x][y][z]，取值 0 表示空，否则为 2 的幂。
 * 方向编号: 0=-X 1=+X 2=-Y 3=+Y 4=-Z 5=+Z
 */
public class GameLogic {

    public static final int N = 4;
    public final int[][][] board = new int[N][N][N];
    public int score = 0;
    public boolean won = false;
    public boolean over = false;

    private final Random rnd = new Random();

    public GameLogic() {
        reset();
    }

    public synchronized void reset() {
        for (int x = 0; x < N; x++) {
            for (int y = 0; y < N; y++) {
                for (int z = 0; z < N; z++) {
                    board[x][y][z] = 0;
                }
            }
        }
        score = 0;
        won = false;
        over = false;
        addRandomTile();
        addRandomTile();
    }

    private int countEmpty() {
        int c = 0;
        for (int x = 0; x < N; x++)
            for (int y = 0; y < N; y++)
                for (int z = 0; z < N; z++)
                    if (board[x][y][z] == 0) c++;
        return c;
    }

    private void addRandomTile() {
        int empty = countEmpty();
        if (empty == 0) return;
        int idx = rnd.nextInt(empty);
        int val = rnd.nextInt(10) == 0 ? 4 : 2;
        int k = 0;
        outer:
        for (int x = 0; x < N; x++)
            for (int y = 0; y < N; y++)
                for (int z = 0; z < N; z++) {
                    if (board[x][y][z] == 0) {
                        if (k == idx) {
                            board[x][y][z] = val;
                            break outer;
                        }
                        k++;
                    }
                }
    }

    /** 执行一次移动，返回棋盘是否发生变化。 */
    public synchronized boolean move(int dir) {
        if (over) return false;
        int ux = 0, uy = 0, uz = 0;
        int axis;
        switch (dir) {
            case 0: ux = -1; axis = 0; break;
            case 1: ux = +1; axis = 0; break;
            case 2: uy = -1; axis = 1; break;
            case 3: uy = +1; axis = 1; break;
            case 4: uz = -1; axis = 2; break;
            case 5: uz = +1; axis = 2; break;
            default: return false;
        }
        int u = (axis == 0) ? ux : (axis == 1) ? uy : uz;
        int[] order = new int[N];
        if (u == 1) {
            for (int i = 0; i < N; i++) order[i] = N - 1 - i; // 朝增大方向，从大到小取
        } else {
            for (int i = 0; i < N; i++) order[i] = i;
        }

        boolean changed = false;
        for (int a = 0; a < N; a++) {
            for (int b = 0; b < N; b++) {
                int[] line = new int[N];
                for (int i = 0; i < N; i++) {
                    int c = order[i];
                    if (axis == 0) line[i] = board[c][a][b];
                    else if (axis == 1) line[i] = board[a][c][b];
                    else line[i] = board[a][b][c];
                }
                int[] merged = slideMerge(line);
                for (int i = 0; i < N; i++) {
                    int c = order[i];
                    int old;
                    if (axis == 0) { old = board[c][a][b]; board[c][a][b] = merged[i]; }
                    else if (axis == 1) { old = board[a][c][b]; board[a][c][b] = merged[i]; }
                    else { old = board[a][b][c]; board[a][b][c] = merged[i]; }
                    if (old != merged[i]) changed = true;
                }
            }
        }
        if (changed) {
            addRandomTile();
            if (!canMove()) over = true;
        }
        return changed;
    }

    private int[] slideMerge(int[] line) {
        int[] compact = new int[N];
        int n = 0;
        for (int i = 0; i < N; i++) {
            if (line[i] != 0) compact[n++] = line[i];
        }
        int[] out = new int[N];
        int o = 0;
        int i = 0;
        while (i < n) {
            if (i + 1 < n && compact[i] == compact[i + 1]) {
                int v = compact[i] * 2;
                out[o++] = v;
                score += v;
                if (v == 2048) won = true;
                i += 2;
            } else {
                out[o++] = compact[i];
                i++;
            }
        }
        return out;
    }

    public synchronized boolean canMove() {
        for (int x = 0; x < N; x++)
            for (int y = 0; y < N; y++)
                for (int z = 0; z < N; z++) {
                    int v = board[x][y][z];
                    if (v == 0) return true;
                    if (x + 1 < N && board[x + 1][y][z] == v) return true;
                    if (y + 1 < N && board[x][y + 1][z] == v) return true;
                    if (z + 1 < N && board[x][y][z + 1] == v) return true;
                }
        return false;
    }

    public synchronized int maxTile() {
        int m = 0;
        for (int x = 0; x < N; x++)
            for (int y = 0; y < N; y++)
                for (int z = 0; z < N; z++)
                    if (board[x][y][z] > m) m = board[x][y][z];
        return m;
    }
}
