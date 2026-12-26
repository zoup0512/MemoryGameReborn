package com.cube.memorygames.logic;

/** Observation time is adaptive only on the solo memory grid. */
public final class MemoryPacing {
    private int lastSize;
    private int streak;
    private int mistakes;

    public void success() {
        streak++;
        mistakes = 0;
    }

    public void miss() {
        streak = 0;
        mistakes++;
    }

    public boolean extended() {
        return mistakes >= 2;
    }

    public int observe(int size) {
        int base;
        switch (size) {
            case 3: base = 2000; break;
            case 4: base = 1800; break;
            case 5: base = 1500; break;
            case 6: base = 1200; break;
            default: base = 1000;
        }
        boolean expanded = lastSize > 0 && size > lastSize;
        lastSize = size;
        if (extended()) return base + 600;
        if (expanded) return base + 300;
        return Math.max(900, base - Math.min(2, streak / 3) * 100);
    }
}
