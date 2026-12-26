import assert from 'node:assert/strict';
import { test } from 'node:test';
import { GAMES } from '../MemoryGame/Web/core/GameCatalog.js';
import {
  award, buyContinue, dailyTrial, newProgress, owned, purchase, settleSprint,
  shownLevel, startingLevel, startSprint, tierFor
} from '../MemoryGame/Web/progress.js';

test('trial follows locked sprint order, zero-cost unlock needs confirmation and purchases are permanent', () => {
  const state = newProgress();
  assert.equal(state.coins, 60);
  assert.equal(owned(state, 18), false);
  assert.equal(purchase(state, 18), true);
  assert.equal(purchase(state, 18), false);
  assert.equal(state.coins, 60);
  const day = new Date(2026, 11, 27);
  assert.equal(dailyTrial(state, day), 9);
  assert.equal(dailyTrial(state, day), 9);
  assert.equal(purchase(state, 8), false);
  assert.equal(dailyTrial(state, new Date(2026, 11, 28)), 8);
  state.coins = 200;
  assert.equal(purchase(state, 8), true);
  assert.equal(purchase(state, 8), false);
  assert.equal(state.coins, 50);
  assert.equal(dailyTrial(state, new Date(2026, 11, 28)), null);
  assert.equal(dailyTrial(state, new Date(2026, 11, 29)), 9);
});

test('continue has rising costs, a per-session limit and an insufficient balance guard', () => {
  const state = newProgress();
  startSprint(state, 1, 1);
  state.coins = 200;
  for (const balance of [190, 170, 140, 110, 80, 50, 20]) {
    assert.ok(buyContinue(state));
    assert.equal(state.coins, balance);
  }
  state.coins = 100;
  assert.equal(buyContinue(state), false);
  assert.equal(state.coins, 100);
  settleSprint(state);
  assert.equal(buyContinue(state), false);
  startSprint(state, 1, 1);
  state.coins = 9;
  assert.equal(buyContinue(state), false);
  assert.equal(state.active.continues, 0);
  assert.equal(state.coins, 9);
});

test('a recovered checkpoint grants cups and first clear once, even across replays', () => {
  const state = newProgress();
  startSprint(state, 17, 1);
  state.active.level = 26;
  award(state, 10);
  const recovered = structuredClone(state);
  assert.equal(settleSprint(recovered).earned, 10 + 10 + 40);
  assert.equal(settleSprint(recovered), undefined);
  startSprint(recovered, 17, 1);
  recovered.active.level = 26;
  assert.equal(settleSprint(recovered).earned, 0);
  assert.equal(recovered.coins, 120);
  assert.deepEqual(recovered.stats[17].recent, [26, 26]);
});

test('Schulte awards gold only on finding the final number, with a visible maximum of 48', () => {
  const game = GAMES.find(g => g.id === 23);
  assert.equal(tierFor(game, 48), 2);
  assert.equal(tierFor(game, 49), 3);
  assert.equal(shownLevel(23, 49), 48);
});

test('adaptive start uses the last seven reached levels with Android rounding', () => {
  const state = newProgress();
  const grid = GAMES.find(g => g.id === 1);
  for (const level of [30, 6, 7, 8, 9, 10, 11, 12]) {
    startSprint(state, grid.id, 1);
    state.active.level = level;
    settleSprint(state);
  }
  assert.equal(startingLevel(state, grid), 4);
  assert.equal(state.stats[grid.id].best, 30);
});
