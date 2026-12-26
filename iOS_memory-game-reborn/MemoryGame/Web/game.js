import { GAMES } from './core/GameCatalog.js';
import { seedRandom } from './core/Contract.js';
import { createPuzzle, applyMove, animate } from './core/GameEngine.js';
import { memoryReady } from './core/MemoryGames.js';
import { revealQuickPuzzle } from './core/QuickGames.js';
import { levelCoins, levelScore, scoreCoins248 } from './core/Economy.js';
import { renderMemory } from './boards/memory.js';
import { renderQuick } from './boards/quick.js';
import { renderSpatial } from './boards/spatial.js';
import { award, buyContinue, continueCost, shownLevel, startingLevel, startSprint, settleSprint } from './progress.js';
import { el, button, image, modal, closeModal, toast } from './ui.js';
import { showIntro } from './intro.js';
import { cup, tierNames } from './trophies.js';

const overlay = document.getElementById('game');
const home = document.getElementById('app');
let current;

export function play(ui, id, options) {
  const game = GAMES.find(entry => entry.id === id);
  if (current || !game) return;
  closeModal();
  home.inert = true;
  overlay.hidden = false;
  current = new Session(ui, game, options);
  current.enter();
}

export function endOnlineRound() {
  if (current?.online) current.leave(false, true);
}

export function updateRival(score) {
  if (!current?.online) return;
  current.rivalScore = score;
  current.updateHeader();
}

function background() {
  if (current && !current.online && current.running) current.pause();
}
window.addEventListener('nativepause', background);
document.addEventListener('visibilitychange', () => { if (document.hidden) background(); });

function feedbackTime(id, puzzle, correct, online) {
  if (correct) return [15, 16, 20].includes(id) ? 120 : 420;
  if (online) return id === 11 ? 4000 : 2000;
  if (id === 2) return 1000 + 3 * Math.abs(puzzle.data[1]);
  if (id === 5) return 1800;
  if (id === 6) return Math.min(2300, 1150 + 140 * puzzle.target.length);
  return 1300;
}

class Session {
  constructor(ui, game, options) {
    this.ui = ui;
    this.game = game;
    this.id = game.id;
    this.options = options;
    this.sprint = options.mode === 'sprint';
    this.online = options.mode === 'online';
    this.challenge = options.mode === 'challenge';
    this.render = this.id <= 9 ? renderMemory :
      [15, 17, 18, 21, 22].includes(this.id) ? renderSpatial : renderQuick;
    this.sessionLimit = (options.duration ?? game.duration) * 1000;
    this.rivalScore = 0;
    this.level = options.level ?? startingLevel(ui.state, game);
    this.score = 0;
    this.lostLives = 0;
    this.running = false;
    this.frame = () => {
      if (!this.running) return;
      this.tick();
      if (this.running) this.frameId = requestAnimationFrame(this.frame);
    };
  }

  enter() {
    if (this.online) this.start();
    else showIntro(overlay, this.ui, this.game, this.options, () => this.start(), () => this.leave(true));
  }

  start() {
    seedRandom(this.options.seed);
    this.level = this.options.level ?? startingLevel(this.ui.state, this.game);
    this.score = 0;
    this.lostLives = 0;
    this.elapsed = 0;
    this.settled = false;
    this.tableSummary = '';
    this.target = this.options.target;
    if (this.sprint) {
      startSprint(this.ui.state, this.id, this.level);
      this.ui.save();
    }
    this.header = el('div', 'game-header round-header');
    this.lives = el('span', 'lives');
    this.title = el('strong');
    const control = button('', () => this.pause(), 'game-icon');
    control.append(this.online ? image('ic_exit.svg', '退出对局') : image('ic_pause_new.svg', '暂停'));
    this.header.append(this.lives, this.title, control);
    this.subtitle = el('div', 'round-subtitle');
    this.clock = el('div', 'round-clock');
    this.bar = el('div');
    this.clock.append(this.bar);
    this.board = el('div', 'round-board');
    this.mount();
    this.nextPuzzle(null);
    this.resume();
  }

  mount() {
    overlay.replaceChildren(this.header, this.subtitle, this.clock, this.board);
  }

  nextPuzzle(previous) {
    this.puzzle = createPuzzle(this.id, this.level, previous, { challenge: this.challenge });
    this.phase = this.puzzle.previewMs ? 'preview' : 'play';
    this.roundTime = 0;
    if ([1, 2, 3, 5, 6, 8, 9].includes(this.id)) this.roundTime = this.id === 6 ? -2000 : -1500;
    this.questionLimit = [11, 12].includes(this.id) ? this.puzzle.timeLimitMs : 0;
    this.draw();
  }

  draw() {
    const puzzle = this.puzzle;
    this.animation = this.render(this.board, puzzle, this.phase, move => {
      if (this.running && this.phase === 'play' && this.puzzle === puzzle) this.move(move);
    }, this.roundTime);
    this.updateHeader();
  }

  updateHeader() {
    this.lives.replaceChildren();
    if (!this.online && ![13, 17, 22].includes(this.id)) {
      for (let i = this.lostLives; i < 2; i++) this.lives.append(image('ic_life.svg', '生命'));
    }
    this.title.textContent = '等级 ' + this.level;
    if (this.id === 17) this.title.textContent += '　' + this.puzzle.score + ' 分';
    if (this.online) {
      const total = (this.options.startingScore ?? 0) + this.score;
      this.subtitle.textContent = '我  ' + total + '　 · 　' + this.options.rival + '  ' + this.rivalScore;
    } else if (this.challenge) {
      const next = this.options.thresholds.find(score => score > this.score) ?? this.options.goal;
      this.subtitle.textContent = '挑战得分　' + this.score + ' / ' + next;
    }
    this.updateClock();
  }

  updateClock() {
    this.clock.hidden = !this.sessionLimit && !this.questionLimit;
    if (this.clock.hidden) return;
    const session = this.sessionLimit ? 1 - this.elapsed / this.sessionLimit : 1;
    const question = this.questionLimit ? 1 - this.roundTime / this.questionLimit : 1;
    const left = Math.max(0, Math.min(session, question));
    this.bar.style.transform = 'scaleX(' + left + ')';
    this.bar.classList.toggle('urgent', left < 0.2);
  }

  tick() {
    const now = performance.now();
    const delta = now - this.lastTime;
    this.lastTime = now;
    if (this.online || this.phase !== 'review' || this.puzzle.solved) this.elapsed += delta;
    if (this.sessionLimit && this.elapsed >= this.sessionLimit) return this.finish('时间到');
    if (this.phase === 'waiting') return;
    if (this.phase === 'review') {
      this.reviewTime -= delta;
      if (this.reviewTime <= 0) this.advance();
      return;
    }
    this.roundTime += delta;
    this.updateClock();
    const puzzle = this.puzzle;
    if (this.phase === 'preview') {
      animate(puzzle, Math.max(0, this.roundTime));
      if (puzzle.solved) return this.completed(true);
      if (this.id === 16 && this.roundTime >= puzzle.previewMs) {
        if (!this.online) this.score += levelScore(this.id, this.level);
        this.puzzle = revealQuickPuzzle(puzzle);
        this.level = this.puzzle.level;
        this.checkpoint();
        this.phase = 'play';
        this.draw();
      } else if (memoryReady(puzzle)) {
        this.phase = 'play';
        this.draw();
      }
    } else if (this.questionLimit && this.roundTime >= this.questionLimit) {
      puzzle.failed = true;
      return this.failed();
    }
    this.animation?.(this.roundTime);
  }

  checkpoint(coins = 0) {
    if (!this.sprint) return;
    const { state } = this.ui;
    award(state, coins);
    // Android stores the next target (49) for a fully completed Schulte board.
    state.active.level = this.id === 23 && this.puzzle.solved ? 49 : this.level;
    state.active.score = this.score;
    this.ui.save();
  }

  report(correct, points) {
    this.score += points;
    this.options.onMove?.({
      correct, points, level: this.level, score: this.score, elapsedMs: Math.round(this.elapsed)
    });
  }

  move(input) {
    // A delayed animation frame must never extend the answer window.
    const delta = performance.now() - this.lastTime;
    if (this.sessionLimit && this.elapsed + delta >= this.sessionLimit) return this.finish('时间到');
    if (this.questionLimit && this.roundTime + delta >= this.questionLimit) {
      this.puzzle.failed = true;
      return this.failed();
    }
    const result = applyMove(this.puzzle, input);
    if (this.puzzle.failed) return this.failed();
    if (!result.correct) {
      if (result.message) toast(result.message);
      return;
    }
    if (this.id === 17 && result.points > 0) {
      const raw = this.puzzle.score;
      this.score = this.challenge ? Math.floor(raw / 10) : raw;
      this.level = 1 + Math.floor(raw / 100);
      this.checkpoint(scoreCoins248(raw) - scoreCoins248(raw - result.points));
      if (this.challenge && this.score >= this.options.goal) return this.finish('挑战完成');
    }
    if (result.complete || this.id === 23) return this.completed(false);
    this.ui.sound('tap');
    this.draw();
  }

  completed(automatic) {
    const level = this.level;
    const points = this.challenge ? this.options.levelScore(level) : levelScore(this.id, level, this.online);
    this.report(true, points);
    this.level = this.id === 23 ? Math.min(48, level + 1) : level + 1;
    this.checkpoint(levelCoins(this.id, level));
    if (this.challenge && level >= this.target) return this.finish('挑战完成');
    if (this.id === 23) {
      if (this.puzzle.solved) return this.finishTable();
      this.ui.sound('tap');
      return this.draw();
    }
    if (automatic) return this.nextPuzzle(this.puzzle);
    this.ui.sound('win');
    this.review(true);
  }

  failed() {
    this.report(false, 0);
    if (!this.online) this.lostLives++;
    this.ui.sound(this.lostLives > 2 ? 'error' : 'wrong');
    this.review(false);
  }

  finishTable() {
    if (this.online) {
      // The server keeps both players' scoring windows open until the shared deadline.
      this.phase = 'waiting';
      this.board.replaceChildren(el('p', 'table-finished', '本轮已完成，等待倒计时结束'));
      this.updateHeader();
      return;
    }
    this.phase = 'review';
    this.draw();
    const times = this.ui.state.tableTimes ??= {};
    const mode = this.options.mode;
    const ms = Math.round(this.elapsed + performance.now() - this.lastTime);
    times[mode] = Math.min(ms, times[mode] ?? ms);
    this.tableSummary = '用时 ' + (ms / 1000).toFixed(2) + ' 秒 · 失误 ' + this.lostLives +
      ' 次\n最快 ' + (times[mode] / 1000).toFixed(2) + ' 秒';
    this.ui.sound('win');
    this.ui.save();
    if (!this.sprint) toast(this.tableSummary);
    this.finish('48 个数字全部找到');
  }

  review(correct) {
    this.phase = 'review';
    this.reviewTime = feedbackTime(this.id, this.puzzle, correct, this.online);
    this.draw();
    if (correct) this.board.append(el('div', 'round-mark', '✓'));
    else if (!this.online) {
      this.title.textContent = '点按棋盘继续';
      this.board.onclick = event => {
        // The click that caused the error came from the now detached board.
        if (this.running && this.phase === 'review' && this.board.contains(event.target)) this.advance();
      };
    }
  }

  advance() {
    this.board.onclick = null;
    if (!this.puzzle.failed) return this.nextPuzzle(this.puzzle);
    if (this.lostLives > 2) {
      if (!this.sprint) return this.finish('本局结束');
      return this.offerContinue();
    }
    if (this.id === 23) {
      this.puzzle.failed = false;
      if (this.online) {
        const index = this.puzzle.target[this.puzzle.answers.length];
        applyMove(this.puzzle, { kind: 'tile', index });
        if (this.puzzle.solved) return this.finishTable();
        this.level++;
      }
      this.phase = 'play';
      return this.draw();
    }
    if (this.online) this.level++;
    else if (this.challenge) {
      if ([4, 7, 9].includes(this.id)) this.target--;
      else this.level++;
      if (this.level > this.target) return this.finish('挑战完成');
    }
    this.nextPuzzle(this.puzzle);
  }

  stopClock() {
    this.running = false;
    cancelAnimationFrame(this.frameId);
  }

  resume() {
    this.lastTime = performance.now();
    this.running = true;
    this.frameId = requestAnimationFrame(this.frame);
  }

  pause() {
    if (this.online) {
      modal('退出对局？', '对局会继续计时，退出将视为认输。', [
        { label: '继续对局' }, { label: '认输退出', action: () => this.leave(true) }
      ]);
      return;
    }
    this.stopClock();
    const { state } = this.ui;
    modal('已暂停', this.game.name + ' · 等级 ' + this.level, [
      { label: '继续游戏', primary: true, action: () => this.resume() },
      { label: '查看玩法', action: () => {
        showIntro(overlay, this.ui, this.game, { mode: 'help' }, null, () => {
          this.mount();
          this.pause();
        });
      } },
      { label: state.sound ? '关闭音效' : '开启音效', action: () => {
        state.sound = !state.sound;
        this.ui.save();
        this.pause();
      } },
      { label: '结束本局', action: () => this.leave(true) }
    ]);
  }

  offerContinue() {
    this.stopClock();
    const { state } = this.ui;
    const cost = continueCost(state.active.continues);
    const actions = [];
    if (cost !== null) {
      actions.push({ label: '花费 ' + cost + ' 金币重试', primary: true, disabled: cost > state.coins,
        action: () => {
          if (!buyContinue(state)) return this.offerContinue();
          this.ui.save();
          if (this.id === 23) {
            this.puzzle.failed = false;
            this.phase = 'play';
            this.draw();
          } else this.nextPuzzle(this.puzzle);
          this.resume();
        }
      });
    }
    actions.push({ label: '免费重开', action: () => { this.settle(); this.start(); } });
    actions.push({ label: '查看成绩', action: () => this.finish('本局结束') });
    modal('等级 ' + this.level + ' · 再试一次？', '单机金币　' + state.coins +
      (cost === null ? '\n本局已用完 7 次重试机会。' : '\n首次重试 10 金币，第二次 20 金币，之后每次 30 金币。'), actions);
  }

  settle() {
    if (!this.sprint || this.settled) return;
    this.settled = true;
    const result = settleSprint(this.ui.state);
    this.ui.save();
    this.ui.refreshWallet();
    return result;
  }

  finish(title) {
    this.stopClock();
    if (!this.sprint) return this.leave(false);
    const result = this.settle();
    const body = el('div', 'game-result');
    if (result.newTier >= 0) {
      body.append(cup(this.game, result.newTier), el('span', '', '获得' + tierNames[result.newTier] + '奖杯'));
    }
    body.append(el('strong', '', this.game.name + ' · 等级 ' + this.level));
    if (this.tableSummary) body.append(el('p', 'message', this.tableSummary));
    const best = this.ui.state.stats[this.id].best;
    body.append(el('span', '', '最高等级 ' + shownLevel(this.id, best)));
    const reward = el('div', 'reward', '得分 ' + this.score + '　　 +' + result.earned);
    reward.append(image('ic_coin.svg', '金币'));
    body.append(reward);
    modal(title, body, [
      { label: '返回', action: () => this.leave(false) },
      { label: '再来一局', primary: true, action: () => this.start() }
    ]);
  }

  leave(abandoned, silent = false) {
    if (current !== this) return;
    this.stopClock();
    this.settle();
    seedRandom(null);
    closeModal();
    current = null;
    overlay.replaceChildren();
    overlay.hidden = true;
    home.inert = false;
    if (!silent) this.options.onFinish?.({
      level: this.level, score: this.score, lostLives: this.lostLives, abandoned
    });
  }
}
