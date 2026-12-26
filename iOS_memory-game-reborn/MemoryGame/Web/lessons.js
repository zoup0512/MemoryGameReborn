import { renderSpatial } from './boards/spatial.js';

// Untimed examples use their own counters and never start a scored session.
export function showLesson(ui, id, onPlay) {
  const { el, button, state } = ui;
  const welcome = id === null;
  let misses = 0;
  let firstTry = 0;
  let missedQuestion = false;

  function markSeen() {
    if (welcome) state.welcome = false;
    else state.lessons[id] = true;
    ui.save();
  }

  function page(title, description, board, controls, finished = false) {
    const content = el('div', 'lesson');
    const hint = el('div', 'lesson-hint', description);
    hint.setAttribute('aria-live', 'polite');
    const skip = finished ? (welcome ? '去选游戏' : '返回玩法介绍') : '跳过';
    content.append(hint, board);
    if (controls) content.append(controls);
    content.append(button(skip, () => {
      if (!finished) markSeen();
      ui.closeModal();
    }, 'lesson-skip'));
    ui.modal(title, content, []);
    return hint;
  }

  function medal(title, message, finished) {
    const image = el('img', 'lesson-medal');
    image.src = 'media/ic_reward.png';
    image.alt = '初试身手';
    const label = welcome ? '查看每日训练' : '开始';
    const next = finished ? button(label, () => {
      ui.closeModal();
      onPlay();
    }, 'btn primary') : button('试试颜色判断', () => colors(false), 'btn primary');
    ui.sound('win');
    page(title, message, image, next, finished);
  }

  function memory(preview) {
    const grid = el('div', 'lesson-grid');
    const description = preview ? '记住两个蓝色格子的位置。准备好后，把它们藏起来。' : '点出刚才的两个蓝格，顺序随意。';
    const flip = button(preview ? '记好了，藏起来' : '重新看一遍', () => memory(!preview), 'btn primary');
    let found = 0;
    for (let i = 0; i < 9; i++) {
      const target = i === 1 || i === 6;
      const lit = preview && target;
      const cell = button('', () => {
        cell.disabled = true;
        cell.textContent = target ? '✓' : '×';
        cell.classList.add(target ? 'lit' : 'miss');
        if (!target) {
          misses++;
          ui.sound('wrong');
          hint.textContent = '这个格子没有亮过。可以再试，或重新看一遍。';
        } else if (++found < 2) {
          ui.sound('tap');
          hint.textContent = '找对了！再找出另一个蓝格。';
        } else {
          state.badge = true;
          state.lessons[1] = true;
          ui.save();
          medal('初试身手', '两个蓝格都找到了！入门徽章已收进奖杯页。', !welcome);
        }
      }, lit ? 'lesson-cell lit' : 'lesson-cell');
      cell.disabled = preview;
      cell.setAttribute('aria-label', `第 ${Math.floor(i / 3) + 1} 行，第 ${i % 3 + 1} 列${lit ? '，蓝格' : ''}`);
      grid.append(cell);
    }
    const hint = page('记忆网格', description, grid, flip);
  }

  function answer(correct, hint, retry, next) {
    if (!correct) {
      missedQuestion = true;
      hint.textContent = retry;
      ui.sound('wrong');
      return;
    }
    if (!missedQuestion) firstTry++;
    missedQuestion = false;
    if (next) {
      ui.sound('tap');
      next();
      return;
    }
    if (welcome) state.lessons[20] = true;
    markSeen();
    const report = welcome
      ? `记忆网格 · 找对 2 格，误点 ${misses} 次\n颜色判断 · ${firstTry} / 2 题一次答对\n\n今日训练还有四款游戏等你体验。`
      : `两次判断都完成了，其中 ${firstTry} 次一试就对。`;
    medal('练习完成', report, true);
  }

  function colors(second) {
    const board = el('div', 'lesson-colors');
    const circle = el('div', second ? 'lesson-circle blue' : 'lesson-circle');
    circle.setAttribute('role', 'img');
    circle.setAttribute('aria-label', second ? '蓝色圆形' : '红色圆形');
    board.append(el('strong', '', '红色'), circle);
    const choices = el('div', 'lesson-choices');
    const retry = second ? '字里写的是红色，圆形是蓝色。请选“不同”。' : '字里写的是红色，圆形也是红色。请选“一样”。';
    const select = same => answer(same !== second, hint, retry, second ? null : () => colors(true));
    choices.append(button('× 不同', () => select(false)), button('✓ 一样', () => select(true)));
    const description = second ? '答对了！换个圆形，再判断一次。' : '读字的意思。它和圆形的颜色一样吗？';
    const hint = page('颜色', description, board, choices);
  }

  function planes(moving) {
    const board = el('div', 'lesson-planes');
    const description = moving ? '绿色飞机看移动方向。顺着它飞行的方向滑动。' : '黄色飞机看机头。朝机头所指的方向滑动。';
    const hint = page('纸飞机', description, board);
    const retry = moving ? '绿色飞机正向左移动，向左滑试试。' : '黄色飞机的机头朝右，向右滑试试。';
    // In both examples the planes face right while travelling left.
    const tiles = [0, 0.5, 1].flatMap(y => {
      const columns = y === 0.5 ? [0.34, 0.96] : [0.04, 0.66];
      return columns.map(x => ({ x, y, rotation: 90 }));
    });
    const puzzle = {
      game: 15, mode: 'plane', tiles,
      data: [moving ? 0 : 1, 3, 1, -1, ...tiles.map(() => 2000)]
    };
    const animate = renderSpatial(board, puzzle, 'play', ({ direction }) => {
      answer(direction === (moving ? 3 : 1), hint, retry, moving ? null : () => planes(true));
    });
    const started = performance.now();
    function frame(now) {
      if (!board.isConnected) return;
      animate(now - started);
      requestAnimationFrame(frame);
    }
    requestAnimationFrame(frame);
  }

  if (id === 15) planes(false);
  else if (id === 20) colors(false);
  else memory(true);
}
