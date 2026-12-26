package com.cube.memorygames.ui;

import com.cube.memorygames.logic.GameRandom;

final class Game20Question {
    final int ink;
    final int word;
    final int shapeColor;
    final int shape;

    private Game20Question(int ink, int word, int shapeColor, int shape) {
        this.ink = ink;
        this.word = word;
        this.shapeColor = shapeColor;
        this.shape = shape;
    }

    static Game20Question next(int paletteSize, boolean online) {
        int ink = GameRandom.nextInt(paletteSize);
        int word = GameRandom.nextInt(paletteSize);
        int shapeColor = word;
        if (GameRandom.nextBoolean()) {
            // Online rounds must consume the same four random draws as older clients.
            // Locally, draw a non-matching shape independently of the ink.
            shapeColor = online ? ink : (word + 1 + GameRandom.nextInt(paletteSize - 1)) % paletteSize;
        }
        return new Game20Question(ink, word, shapeColor, GameRandom.nextInt(7));
    }

    boolean matches() {
        return word == shapeColor;
    }
}
