import { quickCenterColor, quickTargetSamples } from '../core/QuickGames.js';

const shapes = {
  '●': 'circle', '◆': 'diamond', '■': 'square', '✦': 'star',
  '▲': 'triangle', '⬟': 'pentagon', '⬢': 'hexagon'
};
const colorWords = ['黄色', '红色', '棕色', '绿色', '蓝色', '黑色'];

// Failed moves aren't added to puzzle.answers. Keep the attempted index for review.
const attempted = new WeakMap();

function element(tag, className, text = '') {
  const node = document.createElement(tag);
  node.className = className;
  node.textContent = text;
  return node;
}

function button(puzzle, phase, move, index, label) {
  const kind = puzzle.mode === 'choice' ? 'choice' : 'tile';
  const node = element('button', 'quick-' + kind);
  node.type = 'button';
  node.dataset.index = index;
  node.setAttribute('aria-label', label);
  node.disabled = phase !== 'play' || puzzle.failed || puzzle.solved;
  node.addEventListener('click', () => {
    attempted.set(puzzle, index);
    move({ kind, index });
  });
  if (phase === 'review' || puzzle.failed || puzzle.solved) {
    const target = puzzle.sequence
      ? puzzle.target[puzzle.answers.length] === index
      : puzzle.target.includes(index);
    if (target) node.classList.add('quick-answer');
    else if (puzzle.failed && attempted.get(puzzle) === index) node.classList.add('quick-error');
  }
  return node;
}

function figure(symbol, color) {
  const shape = element('span', 'quick-shape quick-' + shapes[symbol]);
  shape.style.backgroundColor = color;
  return shape;
}

function pair(tile) {
  const frame = element('span', 'quick-pair');
  frame.append(figure('⬢', tile.color), figure('⬢', quickCenterColor(tile)));
  frame.setAttribute('role', 'img');
  frame.setAttribute('aria-label', tile.text);
  return frame;
}

// Match Game23Colors' black/white contrast on the shuffled palette.
function numberInk(color) {
  const [red, green, blue] = color.slice(1).match(/../g).map(hex => {
    const value = parseInt(hex, 16) / 255;
    return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  });
  return red * 0.2126 + green * 0.7152 + blue * 0.0722 > 0.179 ? '#000' : '#fff';
}

function renderGrid(board, puzzle, phase, move) {
  const { game, columns, tiles } = puzzle;
  if (game === 19) {
    const samples = element('div', 'quick-samples');
    samples.append(...quickTargetSamples(puzzle).map(pair));
    board.append(samples);
  }
  if (game === 23) {
    const text = puzzle.solved ? puzzle.targetText : '请找 ' + puzzle.targetText;
    board.append(element('div', 'quick-number', text));
  }

  const area = element('div', 'quick-area');
  const grid = element('div', 'quick-grid');
  const rows = Math.ceil(tiles.length / columns);
  grid.style.setProperty('--columns', columns);
  grid.style.setProperty('--rows', rows);
  tiles.forEach((tile, index) => {
    if (tile.hidden) return;
    const cell = button(puzzle, phase, move, index, tile.text);
    cell.disabled ||= tile.disabled;
    // Consumed cells leave a hole, so later numbers stay in the same place.
    cell.style.gridColumn = index % columns + 1;
    cell.style.gridRow = Math.floor(index / columns) + 1;
    if (game === 19) {
      cell.append(pair(tile));
    } else if (game === 14 || game === 23) {
      const number = element('span', 'quick-digit', tile.text);
      number.style.backgroundColor = tile.color;
      number.style.color = game === 23 ? numberInk(tile.color) : '#fff';
      cell.append(number);
    } else {
      cell.append(figure(tile.text, tile.color));
    }
    grid.append(cell);
  });
  area.append(grid);
  board.append(area);
}

function reviewText(puzzle) {
  const [, left, right] = puzzle.data;
  if (puzzle.game === 11) return '正确结果为 ' + left;
  if (puzzle.game === 12) return '上方 ' + left + '，下方 ' + right;
  if (puzzle.game === 20) {
    const symbol = puzzle.target[0] === 0 ? '✓' : '×';
    return '词义' + puzzle.targetText + '，图形' + colorWords[right] + '，选 ' + symbol;
  }
  return '';
}

function renderChoice(board, puzzle, phase, move) {
  const { game, choices, targetText, targetColor } = puzzle;
  if (puzzle.solved) board.classList.add(puzzle.target[0] === 0 ? 'quick-right' : 'quick-left');
  if (game === 12) {
    choices.forEach((text, index) => {
      const option = button(puzzle, phase, move, index, index === 1 ? '相等' : text);
      option.append(element('span', index === 1 ? 'quick-equals' : 'quick-card', text));
      board.append(option);
    });
  } else {
    const field = element('div', 'quick-field');
    const card = element('div', 'quick-card');
    if (game === 11) {
      card.textContent = targetText;
    } else if (game === 16) {
      card.append(figure(targetText, targetColor));
    } else {
      const word = element('span', 'quick-word', targetText);
      word.style.color = targetColor;
      card.append(word, figure(puzzle.tiles[0].text, puzzle.tiles[0].color));
    }
    field.append(card);
    const controls = element('div', 'quick-controls');
    if (choices.length) {
      // Android places the negative response on the left.
      for (const index of [1, 0]) {
        const option = button(puzzle, phase, move, index, choices[index]);
        const icon = document.createElement('img');
        icon.alt = '';
        icon.src = index === 1 ? 'media/ic_game12_cancel.svg' : 'media/ic_game12_tick.svg';
        option.append(icon);
        controls.append(option);
      }
    }
    board.append(field, controls);
  }
  if (phase === 'review' && !puzzle.solved) {
    const text = reviewText(puzzle);
    if (text) board.append(element('div', 'quick-review', text));
  }
}

export function renderQuick(root, puzzle, phase, move) {
  const board = element('div', 'quick-board quick-game-' + puzzle.game);
  board.setAttribute('aria-label', puzzle.subtitle);
  if (puzzle.mode === 'choice') renderChoice(board, puzzle, phase, move);
  else renderGrid(board, puzzle, phase, move);
  root.replaceChildren(board);
}
