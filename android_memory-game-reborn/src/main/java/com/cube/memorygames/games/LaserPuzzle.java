package com.cube.memorygames.games;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Each template includes one optimal layout. The player starts with an empty board. */
final class LaserPuzzle {
    private static final String[][] LEVELS = {
        {"--o--", "-...-", ">./.-", "-...-", "-----"},
        {"-----", "-.#.-", ">.\\.-", "-...-", "--o--"},
        {"---o-", ">../-", "-.#.-", "-/..<", "-o---"},
        {"------", "-.#.#-", "-...#-", "-../.o", "o.\\..-", "--^^--"},
        {"--voo-", "-.\\/.-", "-..#.-", ">.../<", "-#...-", "----o-"},
        {"--ov--", "-#...-", ">./..-", "-...#-", "-#.\\\\-", "----o-"},
        {"-ov-v-", "-\\../-", "-..##-", "o./..-", "-../.<", "---o--"},
        {"-v--o-", ">.\\..-", "o./#.-", "o/#.\\<", "-....-", "------"}
    };
    static final int LEVEL_COUNT = LEVELS.length;
    static final String SOURCES = ">v<^";
    final int size;
    final char[] cells;
    final boolean[] lit;
    final List<List<Integer>> rays = new ArrayList<>();
    int targets;
    int hits;
    int mirrorLimit;
    int mirrors;
    int optimal;
    int moves;

    LaserPuzzle(int level) {
        String[] rows = LEVELS[level];
        size = rows.length;
        cells = new char[size * size];
        lit = new boolean[cells.length];
        for (int i = 0; i < cells.length; i++) {
            char cell = rows[i / size].charAt(i % size);
            if (cell == '/' || cell == '\\') {
                mirrorLimit++;
                optimal += cell == '/' ? 1 : 2;
                cell = '.';
            }
            if (cell == 'o') targets++;
            cells[i] = cell;
        }
        trace();
    }

    boolean solved() {
        return hits == targets;
    }

    boolean tap(int position) {
        if (solved()) return false;
        switch (cells[position]) {
            case '.':
                if (mirrors == mirrorLimit) return false;
                cells[position] = '/';
                mirrors++;
                break;
            case '/':
                cells[position] = '\\';
                break;
            case '\\':
                cells[position] = '.';
                mirrors--;
                break;
            default:
                return false;
        }
        moves++;
        trace();
        return true;
    }

    void trace() {
        rays.clear();
        hits = 0;
        Arrays.fill(lit, false);
        for (int i = 0; i < cells.length; i++) {
            if (SOURCES.indexOf(cells[i]) >= 0) rays.add(traceRay(i));
        }
    }

    private List<Integer> traceRay(int position) {
        List<Integer> ray = new ArrayList<>();
        ray.add(position);
        char source = cells[position];
        int dx = source == '>' ? 1 : source == '<' ? -1 : 0;
        int dy = source == 'v' ? 1 : source == '^' ? -1 : 0;
        // A ray may cross itself or another ray. Each cell has four possible entry directions.
        while (ray.size() <= 4 * cells.length) {
            position += dx + dy * size;
            ray.add(position);
            char cell = cells[position];
            if (cell == '.') continue;
            if (cell == '/' || cell == '\\') {
                int sign = cell == '/' ? -1 : 1;
                int oldDx = dx;
                dx = sign * dy;
                dy = sign * oldDx;
                continue;
            }
            if (cell == 'o' && !lit[position]) {
                lit[position] = true;
                hits++;
            }
            break;
        }
        return ray;
    }
}
