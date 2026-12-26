import { createMemoryPuzzle, revealMemory, applyMemoryMove, animateMemory } from './MemoryGames.js';
import { createQuickPuzzle, applyQuickMove } from './QuickGames.js';
import { createSpatialPuzzle, applySpatialMove } from './SpatialGames.js';

export function createPuzzle(game, level, previous = null, options = {}) {
  if (game <= 9) { return createMemoryPuzzle(game, level, previous, options); }
  if ([15, 17, 18, 21, 22].indexOf(game) >= 0) { return createSpatialPuzzle(game, level, previous); }
  return createQuickPuzzle(game, level, previous, options);
}

export function reveal(puzzle) {
  if (puzzle.game <= 9) { revealMemory(puzzle); }
}

export function animate(puzzle, elapsed) {
  if (puzzle.game <= 9) { animateMemory(puzzle, elapsed); }
}

export function applyMove(puzzle, move) {
  if (puzzle.game <= 9) { return applyMemoryMove(puzzle, move); }
  if ([15, 17, 18, 21, 22].indexOf(puzzle.game) >= 0) { return applySpatialMove(puzzle, move); }
  return applyQuickMove(puzzle, move);
}
