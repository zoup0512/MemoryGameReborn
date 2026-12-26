import { JavaRandom } from './core/Contract.js';
import { getEndpoint, getUserId, getGuestId } from './account.js';
import { dailyBoard } from './online/socket.js';

const names = ['黄色', '红色', '棕色', '绿色', '蓝色', '黑色'];
const palette = ['#ffc107', '#f44336', '#795548', '#4caf50', '#2196f3', '#000'];
const tabs = { total: '总分', memory: '记忆', schulte: '舒尔特', colors: '颜色' };
const rules = '记忆网格、舒尔特方格、颜色各 100 分。今日首次完成三项的成绩参与排名，之后可重复练习。';
const pendingHint = '首局已保存在本机，今天再次打开榜单可重试同步。';

function today() {
  return new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10);
}

// MG1 codes reproduce Android's exact shuffle and java.util.Random call order.
function puzzleFor(day) {
  const random = new JavaRandom(day.replaceAll('-', ''));
  function shuffle() {
    const cells = [];
    for (let i = 0; i < 16; i++) {
      const position = random.nextInt(i + 1);
      cells[i] = cells[position];
      cells[position] = i + 1;
    }
    return cells;
  }
  const targets = new Set(shuffle().slice(0, 5).map(n => n - 1));
  const numbers = shuffle();
  const questions = Array.from({ length: 10 }, () => {
    const word = random.nextInt(6);
    const ink = (word + 1 + random.nextInt(5)) % 6;
    const circle = random.nextBoolean() ? word : ink;
    return { word, ink, circle };
  });
  return { targets, numbers, questions };
}

function inviteCode(day, score) {
  const digits = day.replaceAll('-', '');
  const check = (Number(digits) * 1000 + score) % 97;
  return `MG1-${digits}-${String(score).padStart(3, '0')}-${String(check).padStart(2, '0')}`;
}

function parseInvite(input) {
  const code = input.trim().toUpperCase();
  const parts = /^MG1-(\d{4})(\d{2})(\d{2})-(\d{3})-\d{2}$/.exec(code);
  if (!parts) return null;
  const day = parts.slice(1, 4).join('-');
  const score = Number(parts[4]);
  const date = new Date(day);
  if (Number.isNaN(date.getTime()) || date.toISOString().slice(0, 10) !== day ||
      parts[1] === '0000' || day > today() || score > 300 || code !== inviteCode(day, score)) return null;
  return { day, score };
}

function playerKey() {
  return `${getEndpoint()}:${getGuestId() || getUserId()}`;
}

// A first result can still be in flight when the player opens the rankings.
const requests = new Map();
function ranking(ui, day) {
  const player = playerKey();
  const key = `${player}/${day}`;
  const saved = ui.state.duels[player];
  const pending = saved?.day === day ? saved.pending : null;
  const active = requests.get(key);
  if (active) {
    if (active.pending || !pending) return active.request;
    return active.request.then(board => board.mine ? board : ranking(ui, day));
  }
  const request = dailyBoard(day, pending, getUserId()).then(board => {
    if (playerKey() !== player) throw new Error('请在在线页面检查账号状态后重试。');
    if (board?.day !== day || (pending && !board.mine) ||
        Object.keys(tabs).some(key => !Array.isArray(board[key]))) {
      throw new Error('无法获取今日榜单');
    }
    if (board.mine && today() === day) {
      ui.state.duels[player] = { day, total: board.mine.total };
      ui.save();
    }
    return board;
  }).finally(() => requests.delete(key));
  requests.set(key, { request, pending });
  return request;
}

function showBoard(ui, root, board) {
  const { el, button } = ui;
  const nav = el('div', 'duel-tabs');
  const mine = el('div', 'duel-note');
  const list = el('div', 'duel-rows');
  root.replaceChildren(nav, mine, list);
  function select(key) {
    for (const tab of nav.children) {
      tab.setAttribute('aria-pressed', String(tab.dataset.key === key));
    }
    mine.textContent = board.mine
      ? `我的首局成绩 · ${board.mine[key]} / ${key === 'total' ? 300 : 100}`
      : '完成今日首局即可参与排名。';
    list.replaceChildren();
    for (const entry of board[key]) {
      const row = el('div', 'duel-row');
      row.append(el('b', '', entry.rank), el('span', '', entry.nickname), el('b', '', entry.score));
      list.append(row);
    }
    if (!list.childElementCount) list.append(el('div', 'duel-note', '今天还没有人上榜。'));
    list.scrollTop = 0;
  }
  for (const [key, title] of Object.entries(tabs)) {
    const tab = button(title, () => select(key), 'duel-tab');
    tab.dataset.key = key;
    nav.append(tab);
  }
  select('total');
}

export function openDuels(ui) {
  const { el, button } = ui;
  const note = text => el('div', 'duel-note', text);
  const primary = (text, action) => button(text, action, 'btn primary');

  function page(title, back = menu) {
    const root = el('div', 'duel');
    ui.modal(title, root, [{ label: back ? '返回' : '取消', action: back || ui.closeModal }]);
    return root;
  }

  function invite(root, day, total) {
    const code = inviteCode(day, total);
    root.append(el('code', 'duel-code', code), button('分享挑战码', () => ui.share(code)));
  }

  async function rankings() {
    const day = today();
    const root = page(`同题前 20 名 · ${day}`);
    root.append(note('正在加载榜单…'));
    try {
      const board = await ranking(ui, day);
      if (root.isConnected) showBoard(ui, root, board);
    } catch (error) {
      if (!root.isConnected) return;
      root.replaceChildren(note(error.message || '无法获取今日榜单'));
      const saved = ui.state.duels[playerKey()];
      if (saved?.day === day && saved.pending) root.append(note(pendingHint));
      root.append(primary('重试', rankings));
    }
  }

  function menu() {
    const day = today();
    const root = page('每日同题', null);
    const saved = ui.state.duels[playerKey()];
    const played = saved?.day === day;
    root.append(note(`${day} · 北京时间零点更新`));
    if (played) {
      root.append(el('strong', 'duel-total', `今日首局 · ${saved.total} / 300`));
      invite(root, day, saved.total);
    } else {
      root.append(note(rules));
    }
    root.append(primary(played ? '再练一次' : '开始三项挑战', () => start()),
      button('今日总榜与单项榜', rankings), button('输入好友挑战码', join));
  }

  function join() {
    const root = page('输入好友挑战码');
    const field = el('input', 'duel-input');
    field.placeholder = '挑战码';
    field.maxLength = 40;
    field.autocapitalize = 'characters';
    field.autocomplete = 'off';
    field.spellcheck = false;
    function check() {
      const friend = parseInvite(field.value);
      if (!friend) {
        ui.toast('请检查挑战码和挑战日期');
        field.focus();
        return;
      }
      const preview = page('好友挑战');
      preview.append(note(`${friend.day} · 好友成绩 ${friend.score} / 300`));
      if (friend.day === today()) preview.append(note(rules));
      preview.append(primary('开始三项挑战', () => start(friend)));
    }
    field.onkeydown = event => {
      if (event.key === 'Enter') check();
    };
    root.append(note('粘贴好友发来的挑战码，完成相同的三道关卡，比一比谁的得分更高。'),
      field, primary('查看挑战', check));
  }

  function grid(root, select) {
    const board = el('div', 'duel-grid');
    root.append(board);
    return Array.from({ length: 16 }, (_, i) => {
      const cell = button('', () => select(cell, i), 'duel-cell');
      board.append(cell);
      return cell;
    });
  }

  function start(friend) {
    const day = friend?.day ?? today();
    const player = playerKey();
    const { targets, numbers, questions } = puzzleFor(day);
    let memory = 0;
    let schulte = 0;
    let colors = 0;

    function memorize() {
      const root = page('记忆网格');
      const hint = note('记住 5 个蓝格的位置');
      root.append(hint);
      let attempts = 0;
      const cells = grid(root, (cell, index) => {
        const hit = targets.has(index);
        cell.disabled = true;
        cell.textContent = hit ? '✓' : '×';
        cell.classList.add(hit ? 'hit' : 'miss');
        if (hit) memory += 20;
        if (++attempts < 5) return;
        cells.forEach((cell, i) => {
          if (!cell.disabled && targets.has(i)) {
            cell.classList.add('missed');
            cell.textContent = '○';
          }
          cell.disabled = true;
        });
        hint.textContent = `记忆网格 ${memory} 分 · 记对 ${memory / 20} / 5 格`;
        root.append(primary('下一项 · 舒尔特方格', () => {
          page('舒尔特方格').append(note('在 20 秒内从 1 点到 16，每个数字 5 分。全部点完后，剩余时间每满一秒加 1 分。'),
            primary('开始', findNumbers));
        }));
      });
      cells.forEach((cell, i) => {
        cell.disabled = true;
        cell.setAttribute('aria-label', `第 ${Math.floor(i / 4) + 1} 行，第 ${i % 4 + 1} 列`);
        if (targets.has(i)) cell.classList.add('hit');
      });
      setTimeout(() => {
        if (!root.isConnected) return;
        hint.textContent = '点出刚才的 5 个蓝格';
        for (const cell of cells) {
          cell.classList.remove('hit');
          cell.disabled = false;
        }
      }, 1800);
    }

    function findNumbers() {
      const root = page('舒尔特方格');
      let solved = 0;
      function complete(remaining) {
        const bonus = solved === 16 ? Math.min(20, Math.floor(remaining / 1000)) : 0;
        schulte = solved * 5 + bonus;
        page('颜色').append(note(`舒尔特方格 ${schulte} 分 · 找到 ${solved} / 16 个`),
          note('文字含义与圆点颜色相同吗？忽略字体颜色。15 秒内完成 10 题，每答对一题得 10 分。'),
          primary('开始', compareColors));
      }
      const remaining = countdown(root, 20, () => `寻找 ${solved + 1}`, complete);
      const cells = grid(root, (cell, index) => {
        const left = remaining();
        if (!left) return;
        if (numbers[index] !== solved + 1) {
          cell.classList.add('wrong');
          setTimeout(() => cell.classList.remove('wrong'), 220);
          return;
        }
        cell.disabled = true;
        cell.classList.add('hit');
        cell.textContent = '✓';
        if (++solved === 16) complete(left);
      });
      cells.forEach((cell, i) => { cell.textContent = String(numbers[i]); });
    }

    function compareColors() {
      const root = page('颜色');
      let index = 0;
      const remaining = countdown(root, 15, () => `第 ${index + 1} / 10 题`, finish);
      const word = el('strong', 'duel-word');
      const circle = el('div', 'duel-circle');
      circle.setAttribute('role', 'img');
      const answers = el('div', 'duel-answers');
      root.append(word, circle, answers);
      function render() {
        const question = questions[index];
        word.textContent = names[question.word];
        word.style.color = palette[question.ink];
        circle.style.background = palette[question.circle];
        circle.setAttribute('aria-label', names[question.circle]);
      }
      for (const same of [false, true]) {
        const choice = button(same ? '相同' : '不同', () => {
          if (!remaining() || index >= questions.length) return;
          const { word, circle } = questions[index];
          if ((word === circle) === same) colors += 10;
          else {
            choice.classList.add('wrong');
            setTimeout(() => choice.classList.remove('wrong'), 150);
          }
          if (++index === questions.length) finish();
          else render();
        });
        answers.append(choice);
      }
      render();
    }

    function countdown(root, seconds, progress, expired) {
      const label = note('');
      root.append(label);
      const deadline = performance.now() + seconds * 1000;
      const remaining = () => Math.max(0, deadline - performance.now());
      function tick() {
        if (!root.isConnected) return;
        const left = remaining();
        if (left <= 0) {
          expired(0);
          return;
        }
        label.textContent = `${progress()} · 剩余 ${Math.ceil(left / 1000)} 秒`;
        setTimeout(tick, 100);
      }
      tick();
      return remaining;
    }

    function finish() {
      const total = memory + schulte + colors;
      const first = day === today() && player === playerKey() && ui.state.duels[player]?.day !== day;
      const root = page(first ? '今日首局成绩' : '练习成绩');
      root.append(el('strong', 'duel-total', `${total} / 300 分`),
        note(`记忆 ${memory} · 舒尔特 ${schulte} · 颜色 ${colors}`));
      if (first) {
        ui.state.duels[player] = { day, total, pending: { memory, schulte, colors, total } };
        ui.save();
        ranking(ui, day).catch(() => {
          if (root.isConnected) root.append(note(pendingHint));
        });
      }
      if (friend) {
        const gap = total - friend.score;
        root.append(note(gap === 0 ? `双方同获 ${total} 分，打成平手` :
          `好友 ${friend.score} 分 · 你${gap > 0 ? '领先' : '落后'} ${Math.abs(gap)} 分`));
      }
      invite(root, day, total);
      if (day === today()) root.append(button('今日总榜与单项榜', rankings));
    }

    page('记忆网格').append(note('用 1.8 秒记住 5 个蓝格。蓝格消失后，点出你记住的 5 个位置，每点对一个得 20 分。'),
      primary('开始', memorize));
  }

  menu();
}
