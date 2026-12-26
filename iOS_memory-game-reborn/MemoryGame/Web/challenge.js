import { GAMES } from './core/GameCatalog.js';
import { levelScore as points } from './core/Economy.js';
import { openDuels } from './duels.js';

// Android assets/challenge.json grouped by challenge_levels.json, with game names
// resolved to the one-based ids used by GameCatalog. Scores belong to a slot,
// since the same game appears again with a different target in later chapters.
const chapters = [
  { target: 8, games: [1, 2, 3] },
  { target: 10, games: [4, 5, 6] },
  { target: 12, games: [7, 8, 9] },
  { target: 14, games: [10, 11, 12] },
  { target: 16, games: [13, 14, 15] },
  { target: 18, games: [16, 17, 18] },
  { target: 20, games: [19, 20, 21] },
  { target: 22, games: [22, 23, 1] },
  { target: 24, games: [2, 3, 4] },
  { target: 26, games: [5, 6, 7] },
  { target: 28, games: [8, 9, 10] },
];

// Timed boards in challenge mode use a budget per level. For all other
// games the normal session clock (including an unlimited clock) applies.
const secondsPerLevel = { 10: 3.1, 13: 3.1, 14: 3.4, 18: 3.1, 19: 3.1, 21: 5.7, 22: 4 };

function challenge(id, target, number) {
  const game = GAMES.find(item => item.id === id);
  const level = game.adaptive || id === 21 ? Math.max(1, target - 5) : 1;
  const duration = secondsPerLevel[id]
    ? (target - level + 1) * secondsPerLevel[id]
    : game.duration;
  const levelScore = current => points(id, current);
  let goal = 0;
  for (let i = level; i <= target; i++) goal += levelScore(i);
  const thresholds = [Math.floor(goal / 2), Math.floor(goal * 3 / 4), goal];
  return {
    number,
    game,
    options: { mode: 'challenge', level, target, duration, goal, thresholds, levelScore },
    stars: score => thresholds.filter(threshold => score >= threshold).length,
  };
}

const stages = chapters.map(({ games, target }, chapter) =>
  games.map((id, index) => challenge(id, target, chapter * 3 + index + 1))
);

export function challengeRating(state) {
  const scores = state.challenge.scores ?? {};
  let hundredths = 0;
  for (const stage of stages.flat()) {
    const earned = stage.stars(scores[stage.number]);
    hundredths += (10 + 3 * (stage.number - 1)) * [0, 8, 9, 10][earned];
  }
  return hundredths / 100;
}

function stars(ui, count) {
  const row = ui.el('span', 'challenge-stars');
  row.setAttribute('aria-label', `${count} 颗星`);
  for (let i = 0; i < 3; i++) {
    row.append(ui.el('span', i < count ? 'earned' : ''));
  }
  return row;
}

function preview(ui, game) {
  const image = ui.el('img', 'challenge-preview');
  image.src = `media/${game.thumbnail}.webp`;
  image.alt = '';
  image.style.borderColor = game.color;
  return image;
}

function startDialog(ui, group, index) {
  const { game, number } = group[index];
  const body = ui.el('div', 'challenge-dialog');
  body.append(
    ui.el('div', '', `第 ${number} 个挑战。至少获得一颗星即可继续，也可先查看玩法教程。`),
    preview(ui, game)
  );
  const cleared = stages.flat().some(stage =>
    stage.game.id === game.id && stage.stars(ui.state.challenge.scores[stage.number]) > 0
  );
  ui.modal(game.name, body, [
    { label: '开始挑战', primary: true, action: () => play(ui, group, index, !cleared) },
    { label: '玩法教程', action: () => play(ui, group, index, true) },
    { label: '取消' },
  ]);
}

function play(ui, group, index, tutorial) {
  const { game, options, number } = group[index];
  ui.play(game.id, {
    ...options,
    tutorial,
    onFinish({ score, abandoned }) {
      if (abandoned) return;
      const scores = ui.state.challenge.scores;
      if (score > (scores[number] ?? 0)) {
        scores[number] = score;
        ui.save();
        ui.refreshWallet();
      }
      ui.go(2);
      resultDialog(ui, group, index, score);
    },
  });
}

function resultDialog(ui, group, index, score) {
  const stage = group[index];
  const earned = stage.stars(score);
  const thresholds = stage.options.thresholds;
  const body = ui.el('div', 'challenge-dialog');
  const gap = earned < 3
    ? `距离第 ${earned + 1} 颗星还差 ${thresholds[earned] - score} 分`
    : '已达到三星目标';
  body.append(
    ui.el('strong', '', `本次得分 ${score}`),
    ui.el('div', '', gap),
    stars(ui, earned),
    ui.el('div', 'challenge-scale', `一星 ${thresholds[0]} 分 · 二星 ${thresholds[1]} 分 · 三星 ${thresholds[2]} 分`)
  );
  const actions = [];
  if (!earned) {
    actions.push({ label: '重新挑战', primary: true, action: () => play(ui, group, index, false) });
  } else if (index + 1 < group.length) {
    actions.push({ label: '下一个挑战', primary: true, action: () => startDialog(ui, group, index + 1) });
  }
  actions.push({ label: '返回挑战列表', primary: actions.length === 0 });
  ui.modal(`${stage.game.name} · 挑战结果`, body, actions);
}

function gameButton(ui, group, index, earned, locked) {
  const { game } = group[index];
  const card = ui.button('', () => startDialog(ui, group, index), 'challenge-game');
  card.disabled = locked;
  if (index % 2) card.classList.add('right');
  if (earned) card.classList.add('complete');
  if (!earned && !locked) card.setAttribute('aria-current', 'step');
  const label = ui.el('span', 'challenge-label');
  const category = ui.el('span', 'challenge-category', game.category);
  category.style.color = game.color;
  if (earned || locked) label.append(stars(ui, earned));
  label.append(ui.el('span', '', game.name), category);
  card.append(label, preview(ui, game));
  return card;
}

export function showChallenge(root, ui) {
  const data = ui.state.challenge;
  data.scores ??= {};
  const chapter = data.chapter ?? 0;
  const group = stages[chapter];
  const counts = group.map(stage => stage.stars(data.scores[stage.number]));
  const total = counts.reduce((a, b) => a + b, 0);
  const required = Math.floor(group.length * 3 * 0.6);
  const complete = counts.every(count => count > 0);
  function changeChapter(number) {
    data.chapter = number;
    ui.save();
    ui.go(2);
    root.scrollTop = 0;
  }

  const page = ui.el('section', 'challenge-page');
  page.append(ui.button('每日同题与好友挑战码', () => openDuels(ui), 'btn primary'));
  const header = ui.el('div', 'challenge-header');
  if (chapter > 0) {
    const prev = ui.button('‹', () => changeChapter(chapter - 1), 'challenge-prev');
    prev.setAttribute('aria-label', '上一关');
    header.append(prev);
  }
  const info = ui.el('div', 'challenge-info');
  info.append(ui.el('div', '', `第 ${chapter + 1} 关`), ui.el('span', '', `${total} / ${group.length * 3} ★`));
  header.append(info);
  page.append(header);
  group.forEach((_, index) => {
    const locked = index > 0 && !counts[index - 1];
    page.append(gameButton(ui, group, index, counts[index], locked));
  });
  if (chapter + 1 < stages.length) {
    const next = ui.button(`第 ${chapter + 2} 关`, () => changeChapter(chapter + 1), 'challenge-next');
    next.disabled = !complete || total < required;
    if (!complete) next.textContent = `完成本关全部挑战并获得 ${required} 颗星`;
    else if (total < required) next.textContent = `再得 ${required - total} 颗星即可进入下一关`;
    page.append(next);
  }
  root.replaceChildren(page);
}
