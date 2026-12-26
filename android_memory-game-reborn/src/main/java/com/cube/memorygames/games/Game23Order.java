package com.cube.memorygames.games;

enum Game23Order {
    ASCENDING, DESCENDING, ALTERNATING;

    int targetAt(int position, int count) {
        switch (this) {
            case DESCENDING:
                return count - position;
            case ALTERNATING:
                // Odd numbers climb while even numbers descend from the largest even tile.
                return position % 2 == 0 ? position + 1 : count - count % 2 - (position - 1);
            default:
                return position + 1;
        }
    }
}
