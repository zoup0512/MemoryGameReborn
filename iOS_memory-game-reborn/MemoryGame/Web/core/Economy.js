// Android Games.java distinguishes a free unlock (Pyramids) from ownership.
const PRICES = new Map([
  [8, 150], [9, 300], [10, 400], [12, 500], [14, 600],
  [17, 1000], [18, 0], [19, 600], [22, 300], [23, 300]
]);

export function requiresUnlock(id) {
  return PRICES.has(id);
}

export function unlockCost(id) {
  return PRICES.get(id) ?? 0;
}

// One-based game ids. Android's level score and online score share a base
// except for Schulte, where the server scores only the level bonus.
export function levelScore(id, level, online = false) {
  if (id === 17) return 10;
  if (id === 15 || id === 16 || id === 20) return 8;
  if (online && id === 23) return 2 * level;
  let base = 10;
  if (id === 2 || id === 6 || id === 9) base = 16;
  if (id === 10 || id === 13) base = 8;
  if (id === 4 || id === 12) base = 4;
  return base + 2 * level;
}

// Call only for a successful level. 248 uses the difference of scoreCoins248
// before/after a move, never a level reward. Schulte rewards every third number.
export function levelCoins(id, level) {
  if (!Number.isInteger(id) || id < 1 || id > 23 ||
    !Number.isSafeInteger(level) || level < 1 || id === 17) { return 0; }
  if (id === 23) { return level % 3 === 0 ? 1 : 0; }
  if (level <= 3) { return 0; }
  if (id === 4 || id === 15 || id === 16 || id === 20) { return 1; }
  if (level <= 10) { return 1; }
  if (level <= 14) { return 2; }
  return 3;
}

// Total coins earned at a cumulative 248 score, in constant time.
// 1024/1536/2048/2560/3072 => 1/3/6/10/15; each later 512 adds 5.
export function scoreCoins248(score) {
  if (!Number.isFinite(score) || score < 1024) { return 0; }
  const step = Math.floor((score - 1024) / 512) + 1;
  if (step < 5) { return step * (step + 1) / 2; }
  return 15 + (step - 5) * 5;
}
