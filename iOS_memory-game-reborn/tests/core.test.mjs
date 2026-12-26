import assert from 'node:assert/strict';
import { readdirSync } from 'node:fs';
import { afterEach, test } from 'node:test';
import { JavaRandom, seedRandom } from '../MemoryGame/Web/core/Contract.js';
import { GAMES } from '../MemoryGame/Web/core/GameCatalog.js';
import { animate, applyMove, createPuzzle } from '../MemoryGame/Web/core/GameEngine.js';
import { revealQuickPuzzle } from '../MemoryGame/Web/core/QuickGames.js';
import { levelCoins, levelScore, requiresUnlock, scoreCoins248, unlockCost } from '../MemoryGame/Web/core/Economy.js';

afterEach(() => seedRandom(null));

test('Android sprint order, tutorial pages and bundled media', () => {
  const files = new Set(readdirSync(new URL('../MemoryGame/Web/media/', import.meta.url)));
  assert.deepEqual(GAMES.map(g => g.id), [1, 3, 4, 6, 7, 9, 2, 8, 23, 10, 13, 14, 19, 15, 16, 20, 22, 21, 11, 12, 17, 5, 18]);
  assert.equal(GAMES.flatMap(g => g.tutorialImages).length, 63);
  for (const game of GAMES) {
    assert.equal(game.tutorialImages.length, game.tutorialText.length);
    for (const image of [game.thumbnail, ...game.tutorialImages]) {
      assert.ok(files.has(image + '.webp'), image);
    }
  }
  for (const sound of ['tap', 'error', 'win', 'wrong']) assert.ok(files.has(sound + '.mp3'), sound);
});

test('Android release locks, zero-price unlock and reward boundaries', () => {
  const prices = GAMES.filter(g => requiresUnlock(g.id)).map(g => [g.id, unlockCost(g.id)]);
  assert.deepEqual(Object.fromEntries(prices), {
    8: 150, 9: 300, 10: 400, 12: 500, 14: 600, 17: 1000, 18: 0, 19: 600, 22: 300, 23: 300
  });
  assert.deepEqual([3, 4, 10, 11, 14, 15].map(n => levelCoins(1, n)), [0, 1, 1, 2, 2, 3]);
  for (const id of [4, 15, 16, 20]) assert.equal(levelCoins(id, 15), 1);
  assert.deepEqual([2, 3, 4, 48].map(n => levelCoins(23, n)), [0, 1, 0, 1]);
  assert.equal(levelCoins(17, 15), 0);
  assert.deepEqual([1023, 1024, 1536, 2048, 2560, 3072, 3584].map(scoreCoins248), [0, 1, 3, 6, 10, 15, 20]);
});

test('signed 64-bit seed follows java.util.Random and PK score follows server catalog', () => {
  const seed = '-8765432109876543210';
  const rng = new JavaRandom(seed);
  assert.deepEqual([rng.nextInt(64), rng.nextInt(48), rng.nextBoolean(), rng.nextDouble(), rng.nextInt(1073741825)],
    [9, 12, true, 0.6231134680046088, 403498490]);
  const games = [1, 5, 11, 16, 20, 23];
  assert.deepEqual(games.map(id => levelScore(id, 7, true)), [24, 24, 24, 8, 8, 14]);
  const replay = () => {
    seedRandom(seed);
    return games.map(id => createPuzzle(id, 1));
  };
  assert.deepEqual(replay(), replay());

  // Java Game23TableActivity shuffles in column-major order. Check the rendered first row.
  seedRandom(seed);
  const table = createPuzzle(23, 1);
  assert.deepEqual(table.tiles.slice(0, 6).map(t => t.value), [20, 32, 14, 43, 37, 45]);
  seedRandom(seed);
  const colors = [1, 2, 3, 4].map(level => {
    const round = createPuzzle(20, level);
    return [...round.data, round.tiles[0].value];
  });
  assert.deepEqual(colors, [[0, 4, 4, 4], [1, 4, 1, 6], [3, 2, 3, 6], [1, 2, 2, 6]]);
});

test('memory grid ignores premature input and extends observation only after repeated mistakes', () => {
  seedRandom(2, false);
  let grid = createPuzzle(1, 1);
  for (let attempt = 0; attempt < 2; attempt++) {
    assert.equal(grid.previewMs, 2000);
    const wrong = { kind: 'tile', index: grid.tiles.findIndex(t => !grid.target.includes(t.id)) };
    applyMove(grid, wrong);
    assert.equal(grid.failed, false);
    animate(grid, grid.previewMs);
    applyMove(grid, wrong);
    assert.equal(grid.failed, true);
    grid = createPuzzle(1, 1, grid);
  }
  assert.equal(grid.previewMs, 2600);
  assert.equal(createPuzzle(1, 1, null, { challenge: true }).previewMs, 1200);
});

test('Schulte stops at 48 and drills alternate odd and even targets on odd boards', () => {
  const table = createPuzzle(23, 1);
  assert.equal(table.target.length, 48);
  for (const [i, index] of table.target.entries()) assert.equal(table.tiles[index].value, i + 1);
  const drill = createPuzzle(23, 1, null, { side: 3, order: 'alternating' });
  assert.deepEqual(drill.target.map(i => drill.tiles[i].value), [1, 8, 3, 6, 5, 4, 7, 2, 9]);
});

function solution(puzzle) {
  switch (puzzle.game) {
    case 5:
      return [{ kind: 'choice', index: puzzle.choices.indexOf(String(puzzle.target.length)) }];
    case 13:
      return puzzle.tiles.filter(t => !t.hidden && t.value === 1).map(t => ({ kind: 'tile', index: t.id }));
    case 15:
      return [{ kind: 'swipe', direction: puzzle.data[0] === 0 ? puzzle.data[1] : puzzle.data[2] }];
    case 18:
      return [{ kind: 'choice', index: puzzle.answers[0] }];
    case 22:
      // The generator records one valid mirror arrangement as [cell, orientation] pairs.
      return puzzle.target.filter((_, i) => i % 2 === 0).map((index, token) => ({ kind: 'drop', token, index }));
    default:
      return puzzle.target.map(index => ({ kind: puzzle.mode === 'choice' ? 'choice' : 'tile', index }));
  }
}

test('all discrete boards accept their solutions and stop scoring at completion', () => {
  seedRandom(5019, false);
  for (const { id } of GAMES) {
    if (id === 17) continue; // 248 is a continuous board.
    for (const level of [1, 2, 12, 48]) {
      let puzzle = createPuzzle(id, level);
      animate(puzzle, puzzle.previewMs + 10000);
      if (id === 7 && level === 1) {
        assert.ok(puzzle.solved);
        continue;
      }
      if (id === 16) puzzle = revealQuickPuzzle(puzzle);
      const label = 'game ' + id + ', level ' + level;
      const moves = solution(puzzle);
      assert.ok(moves.length, label);
      for (const [i, move] of moves.entries()) {
        const result = applyMove(puzzle, move);
        assert.ok(result.correct, label);
        assert.equal(result.complete, i === moves.length - 1, label);
      }
      assert.ok(puzzle.solved && !puzzle.failed, label);
      assert.equal(applyMove(puzzle, moves.at(-1)).points, 0, label);
    }
  }
});

test('248 wraps a row and banks a valid chain only once', () => {
  const puzzle = createPuzzle(17, 1);
  const row = puzzle.tiles.slice(0, 6);
  row.forEach((tile, i) => { tile.value = i % 3; });
  applyMove(puzzle, { kind: 'swipe', index: 2, direction: 1 });
  assert.deepEqual(row.map(t => t.value), [2, 0, 1, 2, 0, 1]);
  row[1].value = row[0].value;
  assert.equal(applyMove(puzzle, { kind: 'chain', indices: [0, 1, 0] }).correct, false);
  assert.equal(applyMove(puzzle, { kind: 'chain', indices: [0, 1] }).points, 4);
  assert.equal(applyMove(puzzle, { kind: 'choice', index: 0 }).points, 0);
  assert.equal(puzzle.score, 4);
  assert.equal(puzzle.solved, false);
});
