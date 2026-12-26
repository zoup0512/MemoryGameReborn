import { GAMES } from './core/GameCatalog.js';
import { requiresUnlock, unlockCost } from './core/Economy.js';

export function newProgress() {
  return {
    version: 1, coins: 60, sound: true, welcome: true, lessons: {}, badge: false,
    unlocked: [], trial: {}, stats: {}, lastGame: null, active: null,
    workout: {}, challenge: {}, practice: {}, duels: {}
  };
}

export function mean(levels) {
  return levels.length ? levels.reduce((sum, n) => sum + n, 0) / levels.length : 0;
}

export function startingLevel(state, game) {
  const levels = state.stats[game.id]?.recent ?? [];
  return game.adaptive ? Math.max(1, Math.round(mean(levels)) - 5) : 1;
}

export function owned(state, id) {
  return !requiresUnlock(id) || state.unlocked.includes(id);
}

export function dailyTrial(state, date = new Date()) {
  const day = [date.getFullYear(), date.getMonth() + 1, date.getDate()].join('-');
  if (state.trial.day !== day) {
    const eligible = GAMES.map(g => g.id).filter(id => !owned(state, id) && unlockCost(id) > 0);
    const next = eligible.indexOf(state.trial.id) + 1;
    state.trial = { day, id: eligible[next] ?? eligible[0] ?? null };
  }
  return owned(state, state.trial.id) ? null : state.trial.id;
}

export function purchase(state, id) {
  const cost = unlockCost(id);
  if (owned(state, id) || cost > state.coins) return false;
  state.coins -= cost;
  state.unlocked.push(id);
  return true;
}

export function continueCost(used) {
  return used >= 0 && used < 7 ? 10 * Math.min(3, used + 1) : null;
}

export function buyContinue(state) {
  if (!state.active) return false;
  const cost = continueCost(state.active.continues);
  if (cost === null || cost > state.coins) return false;
  state.coins -= cost;
  state.active.continues++;
  return true;
}

export function tierFor(game, level) {
  return game.trophies.reduce((tier, target, index) => level > target ? index : tier, -1);
}

export function shownLevel(id, level) {
  return id === 23 ? Math.min(48, level) : level;
}

export function startSprint(state, id, level) {
  state.lastGame = id;
  state.active = { id, start: level, level, score: 0, earned: 0, continues: 0 };
}

export function award(state, coins) {
  state.active.earned += coins;
  state.coins += coins;
}

// Settle the checkpoint once, including on recovery after process termination.
export function settleSprint(state) {
  const run = state.active;
  if (!run) return;
  const { id, start, level, score } = run;
  const game = GAMES.find(g => g.id === id);
  const previous = state.stats[id] ?? { best: 0, recent: [], score: 0 };
  const priorTier = tierFor(game, previous.best);
  const tier = tierFor(game, level);
  if (level > Math.max(start, previous.best)) {
    if (previous.best <= 1) award(state, 10);
    for (let i = priorTier + 1; i <= tier; i++) {
      // 248 has coincident thresholds. Android pays the higher tier.
      if (game.trophies[i] !== game.trophies[i + 1]) award(state, [20, 40, 60, 100][i]);
    }
  }
  state.stats[id] = {
    best: Math.max(level, previous.best),
    score: Math.max(score, previous.score),
    recent: [level, ...previous.recent].slice(0, 7)
  };
  state.active = null;
  return { ...run, newTier: tier > priorTier ? tier : -1 };
}
