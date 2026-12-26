import { randomInt, shuffled } from './core/Contract.js';
import { createPuzzle, applyMove } from './core/GameEngine.js';
import { renderQuick } from './boards/quick.js';
import { renderSpatial } from './boards/spatial.js';

export const practiceLabels = {
  1: '网格专项练习', 2: '网格专项练习',
  15: '规则切换 · 无失误挑战', 20: '规则切换 · 无失误挑战',
  22: '激光解谜', 23: '舒尔特专项练习'
};

// Practice clocks exclude time in the background, including a system interruption.
let pausedAt = null;
let pausedDuration = 0;
function pause() {
  pausedAt ??= performance.now();
}
function resume() {
  if (pausedAt !== null) pausedDuration += performance.now() - pausedAt;
  pausedAt = null;
}
window.addEventListener('nativepause', pause);
window.addEventListener('nativeresume', resume);
document.addEventListener('visibilitychange', () => document.hidden ? pause() : resume());

function now() {
  return (pausedAt ?? performance.now()) - pausedDuration;
}

// Replacing the exercise or closing the dialog cancels its pending frames.
function animate(owner, update) {
  const start = now();
  function frame() {
    if (owner.isConnected && update(now() - start)) requestAnimationFrame(frame);
  }
  requestAnimationFrame(frame);
}

export function openPractice(id, ui) {
  const root = ui.el('div', 'drill');
  ui.modal(practiceLabels[id], root, [{ label: '关闭' }]);
  if (id === 1 || id === 2) gridMenu(root, ui, id);
  if (id === 15 || id === 20) switchDrill(root, ui, id);
  if (id === 22) laserDrill(root, ui);
  if (id === 23) schulteDrill(root, ui);
}

const gridModes = {
  1: [
    ['sequence', '依次记忆', '观察 4 个依次亮起的格子，按原顺序点回。'],
    ['batch', '分批闪现', '每次亮起 2 格，共两批。记住全部 4 格，点击顺序不限。'],
    ['distractors', '排除干扰', '只记住 4 个圆点，忽略带叉的格子。'],
    ['timed', '限时回忆', '圆点消失后，在 4 秒内找出全部 4 格。']
  ],
  2: [
    ['turns', '连续旋转', '棋盘会连续旋转两到三次。找出 4 个圆点旋转后的位置。'],
    ['mirror', '镜像翻转', '棋盘会左右或上下翻转。找出 4 个圆点翻转后的位置。'],
    ['predict', '方向预判', '根据箭头提示，在脑中旋转棋盘，点出 4 个圆点的落点。']
  ]
};

const transforms = [
  ['↻ 顺时针 90°', t => 'rotate(' + t * 90 + 'deg)', (r, c) => c * 4 + 3 - r],
  ['↺ 逆时针 90°', t => 'rotate(' + t * -90 + 'deg)', (r, c) => (3 - c) * 4 + r],
  ['上下翻转', t => 'scaleY(' + (1 - 2 * t) + ')', (r, c) => (3 - r) * 4 + c],
  ['左右翻转', t => 'scaleX(' + (1 - 2 * t) + ')', (r, c) => r * 4 + 3 - c]
];

function gridMenu(root, ui, id) {
  const { button, el } = ui;
  const back = () => button('切换练习', () => gridMenu(root, ui, id));
  root.replaceChildren(...gridModes[id].map(([mode, title, hint]) => button(title, () => {
    const start = () => gridRound(root, ui, mode, start, back);
    root.replaceChildren(el('strong', '', title), el('div', '', hint),
      button('开始', start, 'btn primary'), back());
  })));
}

function gridRound(root, ui, mode, newRound, back) {
  const { button, el } = ui;
  const [direction, transform, destination] = transforms[randomInt(2) + (mode === 'mirror' ? 2 : 0)];
  const turns = mode === 'turns' ? 2 + randomInt(2) : Number(mode === 'mirror' || mode === 'predict');
  const order = shuffled(16);
  const targets = order.slice(0, 4);
  const answers = targets.map(position => {
    for (let turn = 0; turn < turns; turn++) {
      position = destination(Math.floor(position / 4), position % 4);
    }
    return position;
  });
  const sequential = mode === 'sequence';
  const batch = sequential ? 1 : mode === 'batch' ? 2 : 4;
  const hits = new Set();
  const hint = el('div', 'drill-hint');
  hint.setAttribute('aria-live', 'polite');
  const board = el('div', 'drill-grid');
  const cells = order.map((_, i) => button('', () => tap(i), 'drill-cell'));
  board.append(...cells);
  const actions = el('div', 'drill-actions');
  root.replaceChildren(hint, board, actions);
  let mistake = -1;
  let accepting = false;
  let deadline;

  function paint(index, text = '', style = '') {
    const node = cells[index];
    node.textContent = text;
    node.className = 'drill-cell ' + style;
    node.setAttribute('aria-label', '第' + (Math.floor(index / 4) + 1) + '行第' + (index % 4 + 1) + '列 ' + text);
  }

  function clear() {
    board.style.transform = '';
    cells.forEach((_, i) => paint(i));
  }

  function play(replay) {
    if (!replay) {
      hits.clear();
      mistake = -1;
    }
    clear();
    hint.textContent = mode === 'predict' ? direction : '记住圆点的位置';
    actions.replaceChildren(back());
    const duration = (400 + batch * 300) * (replay ? 2 : 1);
    const flashTime = (duration + 160) * (4 / batch) - 160;
    const turnTime = replay ? 1100 : 650;
    const rotations = mode === 'predict' && !replay ? 0 : turns;
    let lastBatch = -1;
    let rotating = false;
    animate(board, elapsed => {
      const time = elapsed - 400;
      if (time < 0) return true;
      if (time < flashTime) {
        const start = Math.floor(time / (duration + 160)) * batch;
        if (time % (duration + 160) >= duration) {
          if (lastBatch !== -1) clear();
          lastBatch = -1;
        } else if (start !== lastBatch) {
          clear();
          lastBatch = start;
          targets.slice(start, start + batch).forEach(i => paint(i, '●', 'hit'));
          if (mode === 'distractors') order.slice(4, 7).forEach(i => paint(i, '×', 'miss'));
        }
        return true;
      }
      const turn = (time - flashTime) / (turnTime + 220);
      if (turn < rotations) {
        if (!rotating) {
          rotating = true;
          if (!replay) clear();
          hint.textContent = direction;
        }
        const completed = Math.floor(turn);
        const progress = Math.min(1, (turn - completed) * (turnTime + 220) / turnTime);
        board.style.transform = transform(completed + progress);
        return true;
      }
      if (replay) review();
      else recall();
      return false;
    });
  }

  function recall() {
    clear();
    accepting = true;
    deadline = mode === 'timed' ? now() + 4000 : Infinity;
    progress();
    if (mode === 'timed') {
      animate(board, () => {
        if (!accepting) return false;
        if (now() >= deadline) review();
        else progress();
        return accepting;
      });
    }
  }

  function progress() {
    const count = '已找到 ' + hits.size + '/4';
    const prompt = sequential ? '按顺序点击' : '找出圆点';
    const prefix = mode === 'predict' ? direction + '\n' : '';
    const message = mode === 'timed'
      ? count + ' · 剩余 ' + Math.ceil((deadline - now()) / 1000) + ' 秒'
      : prefix + prompt + ' · ' + count;
    if (hint.textContent !== message) hint.textContent = message;
  }

  function tap(index) {
    if (!accepting || hits.has(index)) return;
    if (now() >= deadline) return review();
    if (!answers.includes(index) || (sequential && answers[hits.size] !== index)) {
      mistake = index;
      return review();
    }
    hits.add(index);
    paint(index, '✓', 'hit');
    if (hits.size === 4) review();
    else progress();
  }

  function review() {
    accepting = false;
    clear();
    answers.forEach((index, i) => {
      const mark = sequential ? String(i + 1) : hits.has(index) ? '✓' : '○';
      paint(index, mark, hits.has(index) ? 'hit' : 'missed');
    });
    if (mistake >= 0) paint(mistake, '×' + cells[mistake].textContent, 'miss');
    const success = hits.size === 4;
    hint.textContent = '答对 ' + hits.size + '/4 · ' + (sequential ? '数字表示正确顺序' : '× 误点 · ○ 漏点');
    if (mistake < 0) hint.textContent = success ? '全部正确' : '时间到 · 已找到 ' + hits.size + '/4';
    actions.replaceChildren();
    if (!success) actions.append(button('重试本题', () => play(false), 'btn primary'));
    actions.append(button('换一题', newRound, success ? 'btn primary' : 'btn'),
      button('慢速回看', () => play(true)), back());
  }
  play(false);
}

const colorNames = ['黄色', '红色', '棕色', '绿色', '蓝色', '黑色'];
const colors = ['#ffc107', '#f44336', '#795548', '#4caf50', '#2196f3', '#000'];
const directions = ['↑', '→', '↓', '←'];

function colorQuestion(board, options, rule, answer, ui) {
  const palette = shuffled(6);
  const [word, ink, background] = palette;
  const target = palette[rule];
  const matches = randomInt(2) === 1;
  const dot = matches ? target : palette[(rule + 1 + randomInt(2)) % 3];
  const card = ui.el('div', 'drill-card');
  const text = ui.el('strong', '', colorNames[word]);
  text.style.color = colors[ink];
  const circle = ui.el('div', 'drill-dot');
  circle.style.backgroundColor = colors[dot];
  circle.setAttribute('aria-label', colorNames[dot]);
  card.append(text, circle);
  board.style.backgroundColor = colors[background];
  board.append(card);
  options.append(ui.button('不同', () => answer(!matches)), ui.button('一致', () => answer(matches)));
  return '圆点为' + colorNames[dot] + '，目标为' + colorNames[target] + '，应选“' + (matches ? '一致' : '不同') + '”';
}

function planeQuestion(board, options, rule, answer, ui) {
  const puzzle = createPuzzle(15, 1);
  const heading = puzzle.data[2];
  const movement = (heading + 1 + randomInt(3)) % 4;
  const followHeading = rule % 2 === 0;
  const target = followHeading ? heading : movement;
  const expected = rule >= 2 ? (target + 2) % 4 : target;
  puzzle.data[0] = Number(followHeading);
  puzzle.data[1] = movement;
  puzzle.answers[0] = expected;
  const frame = renderSpatial(board, puzzle, 'play', move => answer(move.direction === expected));
  animate(board, elapsed => {
    if (board.inert) return false;
    frame(elapsed);
    return true;
  });
  for (const direction of [3, 0, 2, 1]) {
    const choice = ui.button(directions[direction], () => answer(direction === expected));
    choice.setAttribute('aria-label', ['向上', '向右', '向下', '向左'][direction]);
    options.append(choice);
  }
  return '机头 ' + directions[heading] + ' · 飞行 ' + directions[movement] + ' · 应滑 ' + directions[expected];
}

function switchDrill(root, ui, id) {
  const { el, button, state } = ui;
  const rules = id === 15
    ? ['顺着机头朝向滑动', '顺着飞行方向滑动', '朝机头的反方向滑动', '朝飞行的反方向滑动']
    : ['圆点颜色和文字含义一致吗？', '圆点颜色和字体颜色一致吗？', '圆点颜色和背景颜色一致吗？'];
  const score = el('div', 'drill-progress');
  const feedback = el('div', 'drill-feedback');
  feedback.setAttribute('aria-live', 'polite');
  const options = el('div', id === 15 ? 'drill-options arrows' : 'drill-options');
  let streak = 0;
  let rule = -1;
  let best = state.practice[id] ?? 0;

  function updateScore() {
    score.textContent = '连对 ' + streak + ' 题 · 最佳 ' + best + ' 题';
  }

  function next() {
    rule = (rule + 1 + randomInt(rule === -1 ? rules.length : rules.length - 1)) % rules.length;
    feedback.className = 'drill-feedback';
    feedback.textContent = '每题切换规则，答错一次即结束。';
    const board = el('div', 'drill-switch');
    options.replaceChildren();
    root.replaceChildren(score, el('strong', '', rules[rule]), board, feedback, options);
    const question = id === 15 ? planeQuestion : colorQuestion;
    let accepting = true;
    const hint = question(board, options, rule, correct => {
      if (!accepting) return;
      accepting = false;
      board.inert = true;
      ui.sound(correct ? 'tap' : 'wrong');
      if (!correct) {
        feedback.classList.add('error');
        feedback.textContent = hint;
        options.replaceChildren(button('再来一次', () => switchDrill(root, ui, id), 'btn primary'));
        return;
      }
      streak++;
      if (streak > best) {
        best = streak;
        state.practice[id] = best;
        ui.save();
      }
      updateScore();
      feedback.textContent = '✓ 答对了';
      animate(board, elapsed => {
        if (elapsed < 350) return true;
        next();
        return false;
      });
    }, ui);
  }

  updateScore();
  next();
}

function schulteDrill(root, ui) {
  const { el, button, state } = ui;
  function setting(name, entries) {
    const label = el('label', 'drill-setting', name);
    const select = el('select');
    entries.forEach(([value, title]) => select.add(new Option(title, value)));
    label.append(select);
    return label;
  }
  const size = setting('棋盘大小', [3, 4, 5, 6, 7].map(n => [n, n + ' × ' + n]));
  const order = setting('点击顺序', [
    ['ascending', '从小到大'], ['descending', '从大到小'], ['alternating', '奇偶交替（奇数升序，偶数降序）']
  ]);
  function setup() {
    root.replaceChildren(el('div', '', '自由练习，按棋盘大小和点击顺序分别记录最佳用时。'),
      size, order, button('开始', start, 'btn primary'));
  }
  function start() {
    const options = { side: Number(size.control.value), order: order.control.value };
    const key = options.side + '_' + options.order;
    const puzzle = createPuzzle(23, 1, null, options);
    const summary = el('div', 'drill-progress');
    const board = el('div', 'drill-schulte');
    const change = button('更换练习', setup);
    let mistakes = 0;
    const started = now();
    function update() {
      summary.textContent = '已找到 ' + puzzle.answers.length + ' / ' + puzzle.tiles.length + ' · 误点 ' + mistakes + ' 次';
    }
    function move(input) {
      const result = applyMove(puzzle, input);
      if (result.complete) {
        const seconds = (now() - started) / 1000;
        const best = Math.min(seconds, state.practice[key] ?? Infinity);
        state.practice[key] = best;
        ui.save();
        ui.sound('win');
        root.replaceChildren(el('strong', '', '全部找到了！'),
          el('div', '', '用时 ' + seconds.toFixed(2) + ' 秒 · 误点 ' + mistakes + ' 次'),
          el('div', 'drill-progress', '个人最佳 ' + best.toFixed(2) + ' 秒'),
          button('换盘再来', start, 'btn primary'), change);
      } else if (result.correct) {
        ui.sound('tap');
        renderQuick(board, puzzle, 'play', move);
      } else {
        mistakes++;
        puzzle.failed = false;
        ui.sound('wrong');
        const tile = board.querySelector('[data-index="' + input.index + '"]');
        tile?.animate([{ opacity: 0.35 }, { opacity: 1 }], 250);
      }
      update();
    }
    update();
    root.replaceChildren(summary, board, change);
    renderQuick(board, puzzle, 'play', move);
  }
  setup();
}

// Mirrors in the Android training templates encode the limit and optimal move count.
const laserLevels = [
  ['--o--', '-...-', '>./.-', '-...-', '-----'],
  ['-----', '-.#.-', '>.\\.-', '-...-', '--o--'],
  ['---o-', '>../-', '-.#.-', '-/..<', '-o---'],
  ['------', '-.#.#-', '-...#-', '-../.o', 'o.\\..-', '--^^--'],
  ['--voo-', '-.\\/.-', '-..#.-', '>.../<', '-#...-', '----o-'],
  ['--ov--', '-#...-', '>./..-', '-...#-', '-#.\\\\-', '----o-'],
  ['-ov-v-', '-\\../-', '-..##-', 'o./..-', '-../.<', '---o--'],
  ['-v--o-', '>.\\..-', 'o./#.-', 'o/#.\\<', '-....-', '------']
];
const sources = '>v<^';
const beams = ['#e44542', '#07846f', '#854ea6'];

function traceRay(cells, size, start) {
  let position = start;
  const path = [start];
  let direction = sources.indexOf(cells[start]);
  const steps = [1, size, -1, -size];
  // A cell can be crossed in four directions, including by the same ray.
  while (path.length <= 4 * cells.length) {
    position += steps[direction];
    path.push(position);
    const cell = cells[position];
    if (cell === '/') direction = 3 - direction;
    else if (cell === '\\') direction ^= 1;
    else if (cell !== '.') break;
  }
  return path;
}

function drawLaser(canvas, size, cells, rays, distance) {
  const context = canvas.getContext('2d');
  const scale = canvas.width / size;
  context.setTransform(scale, 0, 0, scale, 0, 0);
  context.clearRect(0, 0, size, size);
  context.lineCap = 'round';
  const x = i => i % size + 0.5;
  const y = i => Math.floor(i / size) + 0.5;
  function line(x1, y1, x2, y2) {
    context.beginPath();
    context.moveTo(x1, y1);
    context.lineTo(x2, y2);
    context.stroke();
  }

  const lit = new Map();
  rays.forEach((path, index) => {
    const start = path[0];
    const end = path.at(-1);
    context.strokeStyle = beams[index];
    context.fillStyle = beams[index];
    context.lineWidth = 0.075;
    context.save();
    context.translate(x(start), y(start));
    context.rotate(Math.PI / 2 * sources.indexOf(cells[start]));
    context.beginPath();
    context.moveTo(0.24, 0);
    context.lineTo(-0.16, -0.21);
    context.lineTo(-0.16, 0.21);
    context.fill();
    context.restore();
    for (let i = 1; i < path.length; i++) {
      const from = path[i - 1];
      const to = path[i];
      const last = i === path.length - 1;
      const fraction = Math.min(distance - i + 1, last && cells[to] !== 'o' ? 0.56 : 1);
      if (fraction <= 0) break;
      const nextX = x(from) + (x(to) - x(from)) * fraction;
      const nextY = y(from) + (y(to) - y(from)) * fraction;
      line(x(from), y(from), nextX, nextY);
      if (last && distance >= i) {
        if (cells[end] === 'o') lit.set(end, beams[index]);
        else {
          line(nextX - 0.1, nextY - 0.1, nextX + 0.1, nextY + 0.1);
          line(nextX - 0.1, nextY + 0.1, nextX + 0.1, nextY - 0.1);
        }
      }
    }
  });
  cells.forEach((cell, i) => {
    if (cell === 'o') {
      context.strokeStyle = lit.get(i) ?? '#65768a';
      context.beginPath();
      context.arc(x(i), y(i), 0.25, 0, Math.PI * 2);
      context.stroke();
    }
    if (cell === '/' || cell === '\\') {
      context.strokeStyle = '#087caf';
      context.lineWidth = 0.12;
      const offset = cell === '/' ? 0.32 : -0.32;
      line(x(i) - 0.32, y(i) + offset, x(i) + 0.32, y(i) - offset);
      context.lineWidth = 0.075;
    }
  });
}

function laserDrill(root, ui, level = ui.state.practice.laserLevel ?? 0) {
  const { el, button, state } = ui;
  const size = laserLevels[level].length;
  const template = laserLevels[level].join('').split('');
  const limit = template.filter(c => c === '/' || c === '\\').length;
  const optimal = limit + template.filter(c => c === '\\').length;
  const targets = template.filter(c => c === 'o').length;
  const cells = template.map(c => c === '/' || c === '\\' ? '.' : c);
  const board = el('div', 'drill-laser');
  board.style.setProperty('--size', size);
  const title = el('strong', '', '第 ' + (level + 1) + '/' + laserLevels.length + ' 关');
  const rules = el('div', '', '让所有圆环同时亮起。点空格放镜子，再点旋转，第三次点击收回。');
  const status = el('div', 'drill-progress');
  const record = el('div');
  const hint = el('div', 'drill-feedback');
  hint.setAttribute('aria-live', 'polite');
  const actions = el('div', 'drill-actions');
  const previous = button('上一关', () => laserDrill(root, ui, level - 1));
  const next = button('下一关', () => laserDrill(root, ui, level + 1));
  previous.disabled = level === 0;
  next.disabled = level === laserLevels.length - 1;
  actions.append(previous, next, button('重新开始', () => laserDrill(root, ui, level)),
    button('轨迹复盘', () => draw(true)));
  root.replaceChildren(title, rules, board, status, record, hint, actions);
  state.practice.laserLevel = level;
  ui.save();

  let moves = 0;
  let solved = false;
  let canvas;
  let rays;
  function draw(replay) {
    canvas?.remove();
    const layer = el('canvas');
    layer.width = layer.height = 900;
    canvas = layer;
    board.append(layer);
    if (replay) {
      const length = Math.max(...rays.map(ray => ray.length - 1));
      animate(layer, elapsed => {
        drawLaser(layer, size, cells, rays, elapsed / 205);
        return elapsed < length * 205;
      });
    } else drawLaser(layer, size, cells, rays, Infinity);
  }

  function refresh() {
    rays = [];
    const lit = new Set();
    cells.forEach((cell, i) => {
      if (sources.includes(cell)) {
        const path = traceRay(cells, size, i);
        rays.push(path);
        if (cells[path.at(-1)] === 'o') lit.add(path.at(-1));
      }
    });
    solved = lit.size === targets;
    const count = cells.filter(c => c === '/' || c === '\\').length;
    status.textContent = '镜子 ' + count + '/' + limit + ' · 点亮 ' + lit.size + '/' + targets + ' · ' + moves + ' 步';
    const key = 'laser_' + level;
    if (solved && moves < (state.practice[key] ?? Infinity)) {
      state.practice[key] = moves;
      ui.save();
    }
    record.textContent = '最优 ' + optimal + ' 步 · 个人最佳 ' + (state.practice[key] ?? '—');
    hint.textContent = '× 表示光束中断的位置';
    if (solved) hint.textContent = moves === optimal ? '完美！用最少步数点亮了所有圆环' : '成功点亮所有圆环！';
    cells.forEach((cell, i) => {
      const tile = board.children[i];
      if (tile.tagName !== 'BUTTON') return;
      tile.disabled = solved;
      const name = { '.': '空格', '/': '右上斜镜', '\\': '右下斜镜' }[cell];
      tile.setAttribute('aria-label', '第' + Math.floor(i / size) + '行第' + (i % size) + '列，' + name);
    });
    draw(false);
  }

  function tap(index) {
    if (solved) return;
    if (cells[index] === '.' && cells.filter(c => c === '/' || c === '\\').length >= limit) {
      hint.textContent = '镜子已用完，可点击已有镜子旋转或收回。';
      return;
    }
    cells[index] = { '.': '/', '/': '\\', '\\': '.' }[cells[index]];
    moves++;
    refresh();
    ui.sound(solved ? 'win' : 'tap');
  }

  cells.forEach((cell, i) => {
    if (cell === '.') board.append(button('', () => tap(i), 'drill-mirror'));
    else board.append(el('div', cell === '#' ? 'drill-block' : ''));
  });
  refresh();
}
