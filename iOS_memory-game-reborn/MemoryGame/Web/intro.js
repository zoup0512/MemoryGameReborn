import { button, el, image } from './ui.js';
import { shownLevel, tierFor } from './progress.js';
import { cup, tierNames } from './trophies.js';
import { openPractice, practiceLabels } from './practice.js';
import { showLesson } from './lessons.js';

function history(game, stats) {
  const view = el('div', 'history-chart');
  const tier = tierFor(game, stats.best);
  if (tier >= 0) {
    view.append(cup(game, tier), el('strong', '', tierNames[tier] + '奖杯'));
  }
  view.append(el('div', '', '最高等级 ' + shownLevel(game.id, stats.best)));
  const columns = el('div', 'history-bars');
  for (const level of stats.recent.slice().reverse()) {
    const bar = el('div', '', shownLevel(game.id, level));
    bar.style.height = Math.round(100 * level / stats.best) + '%';
    columns.append(bar);
  }
  view.append(columns, el('small', '', '最近 ' + stats.recent.length + ' 局'));
  return view;
}

export function showIntro(root, ui, game, options, start, back) {
  const { id, tutorialImages, tutorialText } = game;
  const { mode, tutorial } = options;
  const sprint = mode === 'sprint';
  const replay = mode === 'help';
  const stats = ui.state.stats[id];
  const hasHistory = sprint && stats && (stats.recent.length >= 3 || tierFor(game, stats.best) >= 0);
  const interactive = sprint && [1, 15, 20].includes(id);
  const guided = tutorial || (sprint && !interactive && !stats);
  const count = tutorialImages.length + (hasHistory ? 1 : 0);
  let current = 0;
  const header = el('div', 'game-header');
  const backButton = button('', back, 'game-icon');
  backButton.append(image('ic_arrow_back_white.webp', '返回'));
  header.append(backButton, el('strong', '', game.name), el('span', 'game-icon'));
  const content = el('div', 'intro-slide');
  const dots = el('div', 'intro-dots');
  const footer = el('div', 'intro-footer');
  const advance = button('', () => {
    if (guided && current < count - 1) show(current + 1);
    else start();
  }, 'intro-action');
  if (sprint && practiceLabels[id]) {
    footer.append(button(practiceLabels[id], () => openPractice(id, ui)));
  }
  if (!replay) footer.append(advance);
  root.replaceChildren(header, content, dots, footer);

  function show(index) {
    current = index;
    const step = index - (hasHistory ? 1 : 0);
    if (step < 0) content.replaceChildren(history(game, stats));
    else content.replaceChildren(el('p', '', tutorialText[step]), image(tutorialImages[step] + '.webp'));
    advance.textContent = guided && index < count - 1 ? '下一步' : '开始';
    for (const [i, indicator] of Array.from(dots.children).entries()) {
      indicator.classList.toggle('active', index === i);
    }
  }

  for (let i = 0; i < count; i++) {
    const dot = button('', () => show(i), 'intro-dot');
    dot.setAttribute('aria-label', '第 ' + (i + 1) + ' 页');
    dots.append(dot);
  }
  let startX = null;
  content.onpointerdown = event => { startX = event.clientX; };
  content.onpointerup = event => {
    if (startX === null) return;
    const dx = startX - event.clientX;
    startX = null;
    if (Math.abs(dx) > 32) show(Math.max(0, Math.min(count - 1, current + Math.sign(dx))));
  };
  show(0);
  if (interactive && !stats && !ui.state.lessons[id]) showLesson(ui, id, start);
}
