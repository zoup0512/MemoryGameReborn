import { foldScore } from '../core/SpatialGames.js';

function add(parent, tag, className = '') {
  const child = document.createElement(tag);
  child.className = className;
  parent.append(child);
  return child;
}

function button(parent, label, onClick) {
  const item = add(parent, 'button');
  item.type = 'button';
  item.setAttribute('aria-label', label);
  item.onclick = onClick;
  return item;
}

function image(parent, name, rotation = 0) {
  const item = add(parent, 'img');
  item.alt = '';
  item.draggable = false;
  item.src = `media/${name}.webp`;
  if (rotation) item.style.transform = `rotate(${rotation}deg)`;
  return item;
}

function grid(parent, columns, rows = columns) {
  const cells = add(parent, 'div', 'spatial-grid');
  cells.style.setProperty('--columns', columns);
  cells.style.setProperty('--rows', rows);
  return cells;
}

// Draw and hit-test in the same coordinate system, one unit per cell including its gap.
function lineLayer(cells, columns) {
  const canvas = add(cells, 'canvas');
  canvas.width = canvas.height = columns * 128;
  const context = canvas.getContext('2d');
  context.scale(128, 128);
  context.lineJoin = 'round';
  return context;
}

function cellAt(bounds, x, y, columns, margin = 0) {
  const col = Math.floor((x - bounds.left) * (columns + 2 * margin) / bounds.width) - margin;
  const row = Math.floor((y - bounds.top) * (columns + 2 * margin) / bounds.height) - margin;
  if (col < 0 || col >= columns || row < 0 || row >= columns) return -1;
  return row * columns + col;
}

function direction(dx, dy) {
  if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? 1 : 3;
  return dy > 0 ? 2 : 0;
}

// Keep a drag local until release. A cancelled gesture must never bank points or move a mirror.
function onDrag(element, begin) {
  let active;
  element.onpointerdown = event => {
    if (active || !event.isPrimary || event.button !== 0) return;
    const actions = begin(event);
    if (!actions) return;
    element.setPointerCapture(event.pointerId);
    active = { actions, start: event };
  };
  element.onpointermove = event => {
    if (event.pointerId === active?.start.pointerId) active.actions.drag?.(event, active.start);
  };
  element.onpointerup = element.onlostpointercapture = element.onpointercancel = event => {
    if (event.pointerId !== active?.start.pointerId) return;
    const { actions, start } = active;
    active = null;
    if (event.type === 'pointerup') actions.end(event, start);
    else actions.cancel?.();
  };
}

// Keep the Android sprite positions stable across pauses without consuming the puzzle RNG.
const skyLayouts = new WeakMap();

function scatter(width, height, size, count) {
  const points = [];
  for (let attempt = 0; attempt < 100 && points.length < count; attempt++) {
    const x = Math.random();
    const y = Math.random();
    const overlaps = points.some(point =>
      Math.abs(point.x - x) * (width - size) < size && Math.abs(point.y - y) * (height - size) < size);
    if (!overlaps) points.push({ x, y });
  }
  return points;
}

function planes(board, puzzle, phase, move) {
  const [rule, motion, heading, cloudMotion] = puzzle.data;
  if (!skyLayouts.has(puzzle)) {
    const width = board.clientWidth || 320;
    const height = board.clientHeight || 440;
    const planes = scatter(width, height, 73, puzzle.tiles.length);
    skyLayouts.set(puzzle, {
      clouds: scatter(width, height, 128, 4),
      planes: planes.length === puzzle.tiles.length ? planes : puzzle.tiles
    });
  }
  const layout = skyLayouts.get(puzzle);
  const sprites = [];
  function sprite(name, x, y, size, course, duration, rotation) {
    const primary = image(board, name);
    primary.style.width = `${size}px`;
    const wrap = course >= 0 ? image(board, name) : null;
    if (wrap) wrap.style.width = primary.style.width;
    sprites.push({ primary, wrap, x, y, size, course, duration, rotation });
  }
  for (const { x, y } of layout.clouds) {
    sprite('rain_cloud', x, y, 128, cloudMotion, 4000, 0);
  }
  layout.planes.forEach(({ x, y }, i) => {
    sprite(rule ? 'paperplane_orange' : 'paperplane_cyan', x, y, 73,
      motion, puzzle.data[4 + i], puzzle.tiles[i].rotation);
  });
  if (phase === 'review') {
    const arrow = ['↑', '→', '↓', '←'];
    add(board, 'div', 'spatial-plane-answer').textContent =
      `机头 ${arrow[heading]}　飞行 ${arrow[motion]}　应滑 ${arrow[puzzle.answers[0]]}`;
  }
  onDrag(board, () => ({
    end(event, start) {
      const dx = event.clientX - start.clientX;
      const dy = event.clientY - start.clientY;
      if (Math.max(Math.abs(dx), Math.abs(dy)) >= 18) {
        move({ kind: 'swipe', index: 0, direction: direction(dx, dy) });
      }
    }
  }));

  return elapsed => {
    const width = board.clientWidth;
    const height = board.clientHeight;
    if (!width || !height) return;
    for (const { primary, wrap, x, y, size, course, duration, rotation } of sprites) {
      const distance = width * elapsed / duration;
      let left = x * (width - size);
      let top = y * (height - size);
      if (course === 1 || course === 3) {
        left = (left + (course === 1 ? distance : -distance) % width + width) % width;
      } else if (course === 0 || course === 2) {
        top = (top + (course === 2 ? distance : -distance) % height + height) % height;
      }
      primary.style.transform = `translate3d(${left}px,${top}px,0) rotate(${rotation}deg)`;
      if (wrap) {
        if (course % 2) left -= width;
        else top -= height;
        wrap.style.transform = `translate3d(${left}px,${top}px,0) rotate(${rotation}deg)`;
      }
    }
  };
}

function fold(board, puzzle, phase, move) {
  const cells = grid(board, 8);
  const tiles = [];
  const score = add(board, 'output', 'spatial-chain-score');
  function arrow(name, label, index, direction) {
    const shift = button(cells, label, () => move({ kind: 'swipe', index, direction }));
    image(shift, name);
  }
  add(cells, 'div');
  for (let i = 0; i < 6; i++) arrow('up2', `第${i + 1}列向上`, i, 0);
  add(cells, 'div');
  for (let row = 0; row < 6; row++) {
    arrow('left2', `第${row + 1}行向左`, row * 6, 3);
    for (let col = 0; col < 6; col++) {
      const tile = add(cells, 'div', 'spatial-cell');
      tile.style.backgroundColor = puzzle.tiles[row * 6 + col].color;
      tiles.push(tile);
    }
    arrow('right2', `第${row + 1}行向右`, row * 6 + 5, 1);
  }
  add(cells, 'div');
  for (let i = 0; i < 6; i++) arrow('down2', `第${i + 1}列向下`, 30 + i, 2);
  const context = lineLayer(cells, 8);
  function showPath(path) {
    context.clearRect(0, 0, 8, 8);
    score.textContent = path.length > 1 ? foldScore(path.length) : '';
    tiles.forEach((tile, i) => {
      tile.style.visibility = path.length > 1 && path.includes(i) ? 'hidden' : '';
    });
    if (path.length < 2) return;
    context.beginPath();
    for (const index of path) context.lineTo(index % 6 + 1.5, Math.floor(index / 6) + 1.5);
    context.strokeStyle = puzzle.tiles[path[0]].color;
    context.lineWidth = 0.32;
    context.stroke();
  }
  onDrag(cells, start => {
    const bounds = cells.getBoundingClientRect();
    const first = cellAt(bounds, start.clientX, start.clientY, 6, 1);
    if (first < 0) return;
    const path = [first];
    let wasChain = false;
    let previous = start;
    function drag(event) {
      const dx = event.clientX - previous.clientX;
      const dy = event.clientY - previous.clientY;
      // Sample long gestures so a fast swipe cannot skip a cell.
      const steps = Math.ceil(Math.hypot(dx, dy) * 16 / bounds.width);
      for (let i = 1; i <= steps; i++) {
        const index = cellAt(bounds, previous.clientX + dx * i / steps, previous.clientY + dy * i / steps, 6, 1);
        const last = path.at(-1);
        if (index < 0 || index === last || puzzle.tiles[index].value !== puzzle.tiles[first].value) continue;
        const back = path.indexOf(index);
        if (back >= 0) path.length = back + 1;
        else if (Math.abs(last % 6 - index % 6) + Math.abs(Math.floor(last / 6) - Math.floor(index / 6)) === 1) {
          path.push(index);
          wasChain = true;
        } else continue;
        showPath(path);
      }
      previous = event;
    }
    return {
      drag,
      cancel: () => showPath([]),
      end(event) {
        drag(event);
        showPath([]);
        if (path.length > 1) {
          move({ kind: 'chain', indices: path });
          return;
        }
        const dx = event.clientX - start.clientX;
        const dy = event.clientY - start.clientY;
        if (!wasChain && Math.max(Math.abs(dx), Math.abs(dy)) >= 18) {
          move({ kind: 'swipe', index: first, direction: direction(dx, dy) });
        }
      }
    };
  });
}

const chosenProjection = new WeakMap();

function pyramid(board, puzzle, phase, move) {
  const layers = puzzle.data[0];
  const stack = add(board, 'div', 'spatial-stack');
  function paint(parent, tile) {
    const layer = add(parent, 'div');
    layer.style.width = `${tile.value / 10}%`;
    layer.style.backgroundColor = tile.color;
  }
  for (let i = 0; i < layers; i++) paint(stack, puzzle.tiles[i]);
  add(board, 'div', 'spatial-question').textContent = '选择正确答案';
  puzzle.choices.forEach((choice, index) => {
    const option = button(board, `俯视图 ${choice}`, () => {
      chosenProjection.set(puzzle, index);
      move({ kind: 'choice', index });
    });
    option.className = 'spatial-projection';
    option.style.left = ['25%', '75%', '50%'][index];
    option.style.top = index === 2 ? '76%' : '49%';
    for (let i = 0; i < layers; i++) paint(option, puzzle.tiles[(index + 1) * layers + i]);
    if (phase === 'review' || puzzle.solved) {
      if (puzzle.answers[0] === index) image(option, 'rightanswer');
      else if (chosenProjection.get(puzzle) === index) image(option, 'wronganswer');
    }
  });
}

function symmetry(board, puzzle, phase, move) {
  const [half, rows] = puzzle.data;
  const cells = grid(board, puzzle.columns, rows);
  if (half === 2) cells.style.width = 'min(80cqw, 98cqh)';
  puzzle.tiles.forEach((tile, index) => {
    if (tile.x < half) {
      add(cells, 'div', tile.active ? 'spatial-square' : 'spatial-dot');
      return;
    }
    const cell = button(cells, `第${tile.y + 1}行第${tile.x + 1}列`, () => move({ kind: 'tile', index }));
    cell.className = 'spatial-cell';
    cell.disabled = tile.disabled || tile.selected;
    if (tile.active) {
      cell.style.background = '#03a9f4';
      if (puzzle.solved && puzzle.answers.at(-1) === index) image(cell, 'rightanswer');
    } else if (tile.selected) {
      cell.style.background = '#f44336';
      image(cell, 'wronganswer');
    } else if (phase === 'review' && puzzle.target.includes(index)) {
      cell.classList.add('spatial-missed');
    }
  });
}

function drawBeam(cells, puzzle) {
  const columns = puzzle.columns;
  const context = lineLayer(cells, columns);
  const points = puzzle.answers.map(index => ({ x: index % columns + 0.5, y: Math.floor(index / columns) + 0.5 }));
  const last = points.at(-1);
  const previous = points.at(-2);
  context.beginPath();
  for (const point of points.slice(0, -1)) context.lineTo(point.x, point.y);
  context.lineTo(last.x + (previous.x - last.x) * 0.4, last.y + (previous.y - last.y) * 0.4);
  context.lineWidth = 0.18;
  context.strokeStyle = '#ed8988';
  context.stroke();
  context.lineTo(last.x + (previous.x - last.x) * 0.2, last.y + (previous.y - last.y) * 0.2);
  context.lineWidth = 0.075;
  context.strokeStyle = '#f34334';
  context.stroke();
}

function laser(board, puzzle, phase, move) {
  const [source, receiver, , selected, count, status] = puzzle.data;
  const positions = puzzle.data.slice(6 + count);
  const columns = puzzle.columns;
  const cells = grid(board, columns);
  const tray = add(board, 'div', 'spatial-tray');
  const slots = [];
  cells.style.width = `min(98cqw, ${98 * columns / (columns + 2)}cqh)`;
  tray.style.width = `min(${98 * count / columns}cqw, ${98 * count / (columns + 2)}cqh)`;
  let emitter;
  puzzle.tiles.forEach((tile, index) => {
    if (index === source) {
      emitter = image(cells, 'laser_1', tile.rotation);
      emitter.className = 'spatial-emitter';
    } else if (index === receiver) {
      const angle = tile.x === 0 ? 0 : tile.x === columns - 1 ? 180 : tile.y === 0 ? 90 : 270;
      image(cells, status === 1 ? 'point_red' : 'point_gray', angle);
    } else if (tile.value === -1 || tile.value === 1) {
      add(cells, 'div', tile.value === 1 ? 'spatial-block' : '');
    } else {
      const label = `第${tile.y + 1}行第${tile.x + 1}列`;
      const cell = button(cells, label, () => {
        if (selected >= 0 || tile.value >= 4) move({ kind: 'tile', index });
      });
      cell.className = 'spatial-cell';
      if (tile.active) cell.classList.add('spatial-lit');
      slots[index] = cell;
    }
  });
  drawBeam(cells, puzzle);
  positions.forEach((position, token) => {
    const orientation = puzzle.data[6 + token];
    const slot = button(tray, `镜子 ${token + 1}`, () => {
      if (position >= 0) move({ kind: 'drop', token, index: -1 });
      else move({ kind: 'choice', index: token });
    });
    slot.className = 'spatial-cell';
    const current = position < 0 ? slot : slots[position];
    current.setAttribute('aria-label', `镜子 ${token + 1}，${orientation === 4 ? '左上斜镜' : '右上斜镜'}`);
    current.setAttribute('aria-pressed', selected === token);
    const mirror = add(current, 'div', 'spatial-mirror');
    if (orientation === 5) mirror.classList.add('spatial-reverse');
    onDrag(current, start => {
      const bounds = cells.getBoundingClientRect();
      function reset() {
        mirror.style.translate = '';
        current.classList.remove('spatial-dragging');
      }
      return {
        drag(event) {
          current.classList.add('spatial-dragging');
          mirror.style.translate = `${event.clientX - start.clientX}px ${event.clientY - start.clientY}px`;
        },
        cancel: reset,
        end(event) {
          reset();
          if (Math.hypot(event.clientX - start.clientX, event.clientY - start.clientY) < 8) return;
          const index = cellAt(bounds, event.clientX, event.clientY, columns);
          if (puzzle.tiles[index]?.value === 0) move({ kind: 'drop', token, index });
          else if (position >= 0 && event.clientY >= tray.getBoundingClientRect().top) {
            move({ kind: 'drop', token, index: -1 });
          }
        }
      };
    });
  });
  let frame = 0;
  return elapsed => {
    const nextFrame = Math.floor(elapsed / 100) % 6;
    if (nextFrame === frame) return;
    frame = nextFrame;
    emitter.src = `media/laser_${frame + 1}.webp`;
  };
}

const renderers = { 15: planes, 17: fold, 18: pyramid, 21: symmetry, 22: laser };

export function renderSpatial(root, puzzle, phase, move, elapsed = 0) {
  root.replaceChildren();
  const board = add(root, 'div', `spatial spatial-${puzzle.mode}`);
  board.inert = phase !== 'play' || puzzle.solved || puzzle.failed;
  const animate = renderers[puzzle.game](board, puzzle, phase, move);
  animate?.(elapsed);
  if (!board.inert) return animate;
}
