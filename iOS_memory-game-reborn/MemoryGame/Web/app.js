import { GAMES } from './core/GameCatalog.js';
import { unlockCost } from './core/Economy.js';
import { dailyTrial, mean, owned, purchase, shownLevel } from './progress.js';
import { state, save, load, sound } from './store.js';
import { el, button, image, modal, closeModal, share, toast } from './ui.js';
import { showWorkout } from './workout.js';
import { challengeRating, showChallenge } from './challenge.js';
import { showLesson } from './lessons.js';
import { showTrophies } from './trophies.js';
import { showOnline, onlineProfile } from './online.js';
import { openDiagnostics } from './diagnostics.js';
import { avatarPath, initAccount, getProfile, openAccount, openProfile } from './account.js';
import { play, endOnlineRound, updateRival } from './game.js';

const page = document.getElementById('page');
const wallet = document.getElementById('wallet');
const nav = document.getElementById('tabs');
const tabs = [
  ['冲刺', 'ic_cup', showSprint],
  ['训练', 'ic_icon_daily_workout', showWorkout],
  ['挑战', 'ic_challenge', showChallenge],
  ['在线', 'ic_online', showOnline],
  ['我的', 'ic_person_black_24dp', showProfile]
];
const scrollPositions = [];
let activeTab;
let cleanup;

const ui = {
  state, save, sound, share, el, button, modal, closeModal, toast,
  refreshWallet, go, selectGame, endOnlineRound, updateRival,
  play: (id, options) => play(ui, id, options),
  welcome: () => showLesson(ui, null, () => go(1))
};

function go(index, destination) {
  function open() {
    if (activeTab != null) scrollPositions[activeTab] = page.scrollTop;
    cleanup?.();
    closeModal();
    activeTab = index;
    Array.from(nav.children).forEach((item, i) => {
      if (i === index) item.setAttribute('aria-current', 'page');
      else item.removeAttribute('aria-current');
    });
    page.replaceChildren();
    page.className = '';
    refreshWallet();
    cleanup = tabs[index][2](page, ui, destination);
    page.scrollTop = scrollPositions[index] ?? 0;
  }
  if (cleanup?.canLeave) cleanup.canLeave(open);
  else open();
}

function walletDetails() {
  const online = activeTab === 3;
  const trial = GAMES.find(g => g.id === dailyTrial(state));
  const message = online
    ? '在线金币用于排位赛入场，获胜可赢取金币。练习和好友对战均可免费参加。\n\n在线金币与单机金币分别结算。'
    : '单机金币可用于永久解锁游戏和重试当前关卡。\n\n每款冲刺游戏首次通过首关可得 10 金币。首次获得水晶、铜、银、金奖杯分别奖励 20、40、60、100 金币。每天完成四项训练可得 20 金币。'
      + (trial ? '\n\n今日限免 · ' + trial.name : '');
  const actions = [{ label: '知道了' }];
  if (!online && trial) actions.push({ label: '免费试玩', primary: true, action: () => selectGame(trial) });
  modal(online ? '在线金币' : '单机金币', message, actions);
}

function refreshWallet() {
  wallet.hidden = activeTab === 1 || activeTab === 4;
  if (wallet.hidden) return;
  const online = activeTab === 3;
  const profile = onlineProfile();
  const rating = challengeRating(state) + Object.values(state.stats)
    .reduce((total, game) => total + 2 * mean(game.recent), 0);
  const coins = button('', walletDetails, 'balance');
  const balance = online ? profile?.coins ?? '—' : state.coins;
  coins.append(el('span', '', online ? '在线金币' : '单机金币'), String(balance), image('ic_coin.svg'));
  const score = button(String(online ? profile?.rating ?? '—' : Math.round(rating)),
    () => online ? go(3, 'ranking') : showTrophies(ui), 'rating');
  score.append(image('ic_reward.png', online ? '排位分' : '我的奖杯'));
  wallet.replaceChildren(coins, score);
}

function showSprint(root) {
  const trial = dailyTrial(state);
  const list = el('div', 'sprint-list');
  for (const game of GAMES) {
    const item = button('', () => selectGame(game), 'sprint-game');
    const description = el('span', 'sprint-info');
    const category = el('small', '', game.category);
    category.style.color = game.color;
    description.append(el('span', '', game.name), category);
    const label = el('span', 'sprint-level');
    item.append(image(game.thumbnail + '.webp'), description, label);
    if (game.id === trial) {
      label.classList.add('free');
      label.textContent = '今日限免';
    } else if (!owned(state, game.id)) {
      item.classList.add('locked');
      const lock = image('ic_lock.svg', '未解锁');
      lock.className = 'lock';
      item.append(lock);
      label.append(String(unlockCost(game.id)), image('ic_coin.svg', '金币'));
    } else {
      label.append('等级', el('b', '', shownLevel(game.id, state.stats[game.id]?.best ?? 0)));
    }
    if (game.id === state.lastGame) item.classList.add('last-played');
    list.append(item);
  }
  root.append(list);
  save();
}

function selectGame(game) {
  const { id, name } = game;
  if (owned(state, id) || id === dailyTrial(state)) {
    ui.play(id, { mode: 'sprint', onFinish: () => go(activeTab) });
    return;
  }
  const cost = unlockCost(id);
  const gap = cost - state.coins;
  const message = '永久解锁需要 ' + cost + ' 金币，当前有 ' + state.coins + ' 金币。'
    + (gap > 0 ? '\n还差 ' + gap + ' 金币。' : '');
  modal('解锁「' + name + '」', message, [
    { label: '取消' },
    { label: cost + ' 金币解锁', disabled: gap > 0, primary: true, action: async () => {
      if (!purchase(state, id)) return;
      const close = modal('正在解锁', name);
      const saved = await save();
      close();
      if (!saved) {
        state.unlocked = state.unlocked.filter(gameId => gameId !== id);
        state.coins += cost;
        return;
      }
      go(0);
      toast('已解锁「' + name + '」');
    } }
  ]);
}

function showProfile(root) {
  const { name, avatar } = getProfile();
  const list = el('div', 'profile');
  const picture = el('img');
  picture.src = avatarPath(avatar);
  for (const [text, icon, action] of [
    [name, picture, () => openProfile(ui)],
    ['我的奖杯', image('ic_reward.png'), () => showTrophies(ui)],
    ['排行榜', image('ic_podium.svg'), () => go(3, 'ranking')],
    ['对战记录', image('ic_ranking_history.svg'), () => go(3, 'history')],
    ['账号与安全', image('ic_person_black_24dp.svg'), () => openAccount(ui)],
    [state.sound ? '音效已开启' : '音效已关闭', image(state.sound ? 'soundon.webp' : 'soundoff.webp'), () => {
      state.sound = !state.sound;
      save();
      sound('tap');
      go(4);
    }],
    ['重温入门教学', image('ic_questions_circular_button.svg'), ui.welcome],
    ['上传诊断日志', image('ic_menu.svg'), () => openDiagnostics(ui)]
  ]) {
    const row = button(text, action, 'profile-row');
    row.prepend(icon);
    list.append(row);
  }
  root.append(list);
}

async function start() {
  try {
    await load();
  } catch {
    modal('无法打开存档', '请解锁设备后重试。', [
      { label: '重试', primary: true, action: start }
    ]);
    return;
  }
  await initAccount();
  tabs.forEach(([title, icon], index) => {
    const item = button(title, () => {
      if (activeTab === index) page.scrollTop = 0;
      else go(index);
    }, 'tab');
    item.prepend(image(icon + '.svg'));
    nav.append(item);
  });
  go(0);
  if (state.welcome) ui.welcome();
  window.addEventListener('nativeresume', () => {
    if (activeTab === 0 && document.getElementById('game').hidden && !document.querySelector('dialog[open]')) {
      go(0);
    }
  });
}

start();
