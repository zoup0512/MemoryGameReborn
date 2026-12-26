import { GAMES } from './core/GameCatalog.js';
import { shuffled } from './core/Contract.js';
import { mean } from './progress.js';

const ROLES = ['热身', '重点练习', '探索', '挑战纪录'];
const AXES = ['记忆力', '注意力', '速度', '问题解决', '灵活性', '想象力'];
const RANKS = [50, 100, 200, 400, 600, 800, 1000, 1200, 5000];
const DAILY_COINS = 20;

// Use local calendar dates, including when an offset crosses a daylight-saving change.
function dayKey(date, daysAgo = 0) {
  const day = new Date(date);
  day.setDate(day.getDate() - daysAgo);
  const month = String(day.getMonth() + 1).padStart(2, '0');
  return `${day.getFullYear()}-${month}-${String(day.getDate()).padStart(2, '0')}`;
}

function workoutHistory(days, today) {
  const history = new Map(GAMES.map(game => [game.id, {
    game, gold: game.trophies.at(-1), entries: [], previousBest: 0
  }]));
  for (const date of Object.keys(days).sort()) {
    if (date > today) break;
    for (const { id, level } of days[date].games) {
      const item = history.get(id);
      if (!item || level <= 0) continue;
      item.entries.push({ date, level });
      if (date !== today) item.previousBest = Math.max(item.previousBest, level);
    }
  }
  for (const item of history.values()) {
    const levels = item.entries.map(entry => entry.level);
    item.recent = mean(levels.slice(-3));
    item.start = item.game.adaptive ? Math.max(1, Math.round(mean(levels)) - 5) : 1;
  }
  return history;
}

function makePlan(history, stats, yesterday) {
  let pool = shuffled(GAMES.length).map(index => {
    const game = GAMES[index];
    const item = history.get(game.id);
    const sprint = stats[game.id];
    // Sprint supplies a baseline until the first workout for that game.
    const recent = item.recent || mean(sprint?.recent ?? []);
    const record = item.previousBest || sprint?.best || 1;
    return {
      game, recent,
      strength: recent / item.gold,
      readiness: recent / record,
      exposure: item.entries.length + (sprint?.best > 0 ? 1 : 0),
      penalty: item.entries.at(-1)?.date === yesterday ? 0.15 : 0
    };
  });

  function takeCategory(score) {
    let selected = pool[0];
    let best = -Infinity;
    for (const candidate of pool) {
      if (!candidate.recent) continue;
      const value = score(candidate) - candidate.penalty;
      if (value > best) {
        best = value;
        selected = candidate;
      }
    }
    pool = pool.filter(other => other.game.category !== selected.game.category);
    return selected;
  }

  const warmup = takeCategory(item => item.strength);
  const practice = takeCategory(item => -item.strength);
  const challenge = takeCategory(item => item.readiness);
  const explore = pool.reduce((best, item) => item.exposure < best.exposure ? item : best);
  return [warmup, practice, explore, challenge].map(item => ({ id: item.game.id, level: 0 }));
}

function report(history, date, period) {
  const start = dayKey(date, period - 1);
  const previousStart = dayKey(date, 2 * period - 1);
  const axes = AXES.map(label => ({ label, scores: [], changes: [] }));
  for (const { game, entries, gold } of history.values()) {
    const current = [];
    const previous = [];
    for (const entry of entries) {
      if (entry.date >= start) current.push(entry.level);
      else if (entry.date >= previousStart) previous.push(entry.level);
    }
    if (!current.length) continue;
    const axis = axes[AXES.indexOf(game.category)];
    const average = mean(current);
    axis.scores.push(Math.min(1, average / gold));
    if (previous.length) axis.changes.push(average / mean(previous) - 1);
  }
  return axes.map(({ label, scores, changes }) => ({
    label,
    score: scores.length ? mean(scores) : null,
    change: changes.length ? Math.round(100 * mean(changes)) : null
  }));
}

function openHelp(ui) {
  const body = ui.el('div', 'workout-help');
  for (const [title, details] of [
    ['每日四款游戏', '根据近期表现安排热身、重点练习、探索和纪录挑战。每日新计划覆盖四种不同能力。'],
    ['训练日历', '每完成一天的四项训练，日历上就会出现一个对勾。'],
    ['训练等级', '提升能力积分可解锁下一等级。'],
    ['能力积分（SP）', '每款游戏最近三次训练的平均到达关卡乘以二，合计为你的能力积分。']
  ]) {
    body.append(ui.el('strong', '', title), ui.el('p', '', details));
  }
  ui.modal('每日训练说明', body, [{ label: '知道了', primary: true }]);
}

function startGame(ui, today, day, entry, start) {
  if (today !== dayKey(new Date())) {
    ui.go(1);
    return;
  }
  ui.play(entry.id, {
    mode: 'workout',
    level: start,
    onFinish({ level, lostLives }) {
      // Quitting an untouched starting board cannot complete a workout.
      if (entry.level === 0 && (level > start || lostLives > 0)) {
        entry.level = entry.id === 23 ? Math.min(level, 48) : level;
        if (day.games.every(game => game.level > 0) && !day.rewarded) {
          day.rewarded = true;
          ui.state.coins += DAILY_COINS;
          ui.toast(`今日训练完成 · 单机金币 +${DAILY_COINS}`);
        }
        ui.save();
        ui.refreshWallet();
      }
      ui.go(1);
    }
  });
}

function dailyGames(ui, page, today, day, history) {
  const { el, button } = ui;
  const title = el('div', 'workout-title');
  const info = button('', () => openHelp(ui), 'workout-info');
  info.setAttribute('aria-label', '每日训练说明');
  const grid = el('div', 'workout-grid');
  let records = 0;
  let completed = 0;
  day.games.forEach((entry, index) => {
    const { game, start, previousBest } = history.get(entry.id);
    const card = button('', () => startGame(ui, today, day, entry, start), 'workout-game');
    card.style.borderColor = game.color;
    let role = ROLES[index];
    let image;
    if (entry.level > 0) {
      completed++;
      const record = previousBest > 0 && entry.level > previousBest;
      if (record) records++;
      role = `${record ? '新纪录' : '已完成'} · 第 ${entry.level} 关`;
      image = el('span', 'workout-check');
      card.disabled = true;
    } else {
      image = el('img');
      image.src = `media/${game.thumbnail}.webp`;
      image.alt = '';
    }
    card.append(el('span', 'workout-role', role), image, el('span', '', game.name));
    grid.append(card);
  });
  title.append(el('h2', '', `今日训练 · ${completed}/4`), info);
  const message = completed === 4
    ? `训练完成！刷新 ${records} 项个人纪录 · 单机金币 +${DAILY_COINS}`
    : `完成四项训练，获得 ${DAILY_COINS} 枚单机金币。`;
  page.append(title, el('p', 'workout-summary', message), grid);
}

function calendar(el, page, days, date, today) {
  const week = el('div', 'workout-week');
  const monday = (date.getDay() + 6) % 7;
  let count = 0;
  for (let index = 0; index < 7; index++) {
    const key = dayKey(date, monday - index);
    const done = days[key]?.games.filter(game => game.level > 0).length === 4;
    if (done) count++;
    const column = el('div', done || key === today ? 'active' : '');
    const icon = el('img');
    const asset = done ? 1 : key < today ? 2 : key === today ? 3 : 4;
    icon.src = `media/calendar_${asset}.png`;
    icon.alt = done ? '已完成' : key === today ? '今天' : '';
    column.append(`周${'一二三四五六日'[index]}`, el('span', '', key.slice(-2)), icon);
    week.append(column);
  }
  page.append(el('h3', '', `本周完成训练 · ${count}/7 天`), week);
}

function points(el, page, history) {
  const rating = Math.trunc([...history.values()].reduce((sum, item) => sum + 2 * item.recent, 0));
  let rank = 0;
  while (rank < RANKS.length - 1 && rating >= RANKS[rank]) rank++;
  const base = RANKS[rank - 1] || 0;
  const remaining = Math.max(0, RANKS[rank] - rating);
  const line = el('div', 'workout-points', '你的 SP');
  line.append(el('strong', '', String(rating)), el('small', '', `距下一等级还差 ${remaining}`));
  const progress = el('div', 'workout-progress');
  const bar = el('div');
  bar.style.width = `${100 * (1 - remaining / (RANKS[rank] - base))}%`;
  progress.append(bar);
  page.append(line, progress, el('div', 'workout-rank', `等级 ${rank + 1}`));
}

function drawRadar(canvas, axes) {
  const ctx = canvas.getContext('2d');
  const center = canvas.width / 2;
  ctx.clearRect(0, 0, canvas.width, canvas.height);
  const position = (index, fraction) => {
    const angle = index * Math.PI / 3;
    const radius = fraction * (center - 12);
    return [center + Math.sin(angle) * radius, center - Math.cos(angle) * radius];
  };
  ctx.beginPath();
  for (let ring = 1; ring <= 4; ring++) {
    ctx.moveTo(...position(0, ring / 4));
    for (let i = 1; i < axes.length; i++) ctx.lineTo(...position(i, ring / 4));
    ctx.closePath();
  }
  axes.forEach((_, i) => {
    ctx.moveTo(center, center);
    ctx.lineTo(...position(i, 1));
  });
  ctx.lineWidth = 3;
  ctx.strokeStyle = '#d9d9d9';
  ctx.stroke();
  ctx.lineWidth = 6;
  ctx.fillStyle = ctx.strokeStyle = '#00abf5';
  axes.forEach(({ score }, i) => {
    if (score == null) return;
    const point = position(i, score);
    ctx.beginPath();
    ctx.arc(...point, 10, 0, 2 * Math.PI);
    ctx.fill();
    const next = (i + 1) % axes.length;
    if (axes[next].score == null) return;
    ctx.beginPath();
    ctx.moveTo(...point);
    ctx.lineTo(...position(next, axes[next].score));
    ctx.stroke();
  });
}

function trainingReport(ui, page, history, date) {
  const { el, button } = ui;
  const section = el('section', 'workout-report');
  const filters = el('div', 'workout-period');
  const radar = el('div', 'workout-radar');
  const canvas = el('canvas');
  canvas.width = canvas.height = 480;
  canvas.setAttribute('aria-hidden', 'true');
  const comparison = el('p', 'workout-comparison');
  const explanation = el('p', 'workout-explanation',
    '雷达图按各游戏平均到达关卡占金杯目标的比例计算。变化趋势只比较两个时段都练过的同款游戏。');
  const periods = [7, 30];
  function update(period) {
    const axes = report(history, date, period);
    periods.forEach((value, index) => {
      filters.children[index].setAttribute('aria-pressed', String(value === period));
    });
    radar.replaceChildren(canvas);
    const changes = [];
    for (const { label, score, change } of axes) {
      const caption = el('div', '', label);
      const percent = score === null ? '—' : `${Math.round(score * 100)}%`;
      caption.append(el('strong', '', percent));
      if (score === null) caption.setAttribute('aria-label', `${label}暂无记录`);
      radar.append(caption);
      if (change != null) changes.push(`${label} ${change >= 0 ? '+' : ''}${change}%`);
    }
    drawRadar(canvas, axes);
    comparison.textContent = changes.length
      ? `与前 ${period} 天相比\n${changes.join('　')}`
      : `两个时段有相同游戏的训练记录后，就能看到与前 ${period} 天相比的变化。`;
  }
  for (const period of periods) {
    filters.append(button(`近 ${period} 天`, () => update(period), 'workout-filter'));
  }
  section.append(el('h3', '', '训练报告'), filters, radar, comparison, explanation);
  page.append(section);
  update(7);
}

export function showWorkout(root, ui) {
  const date = new Date();
  const today = dayKey(date);
  const days = ui.state.workout;
  const history = workoutHistory(days, today);
  if (!days[today]) {
    days[today] = { games: makePlan(history, ui.state.stats, dayKey(date, 1)), rewarded: false };
    ui.save();
  }
  const page = ui.el('div', 'workout-page');
  dailyGames(ui, page, today, days[today], history);
  calendar(ui.el, page, days, date, today);
  points(ui.el, page, history);
  trainingReport(ui, page, history, date);
  root.replaceChildren(page);
}
