import { GAMES } from './core/GameCatalog.js';
import { shownLevel, tierFor } from './progress.js';
import { button, image, el, modal } from './ui.js';

const categories = ['记忆力', '注意力', '速度', '想象力', '问题解决', '灵活性'];
const materials = ['glass', 'bronze', 'silver', 'gold'];
export const tierNames = ['水晶', '铜', '银', '金'];

export function cup(game, tier) {
  const category = categories.indexOf(game.category) + 1;
  const icon = image('cup_' + materials[Math.max(0, tier)] + '_' + category + '.webp');
  if (tier < 0) icon.className = 'empty';
  return icon;
}

export function showTrophies(ui) {
  const { state } = ui;
  const list = el('div', 'cups');
  let count = 0;
  for (const game of GAMES) {
    const level = state.stats[game.id]?.best ?? 0;
    const tier = tierFor(game, level);
    if (tier >= 0) count++;
    const row = button('', () => {
      const details = game.trophies.map((target, i) =>
        (tier >= i ? '✓　' : '　　') + tierNames[i] + '奖杯　通过第 ' + target + ' 关'
      );
      modal(game.name, details.join('\n'), [
        { label: '返回奖杯', action: () => showTrophies(ui) },
        { label: '前往冲刺', primary: true, action: () => ui.selectGame(game) }
      ]);
    }, 'trophy-item');
    row.append(cup(game, tier), el('span', '', game.name), el('small', '', '等级 ' + shownLevel(game.id, level)));
    list.append(row);
  }
  const actions = [{ label: '关闭', primary: true }];
  if (state.badge) actions.unshift({ label: '初试身手 · 重温教学', action: ui.welcome });
  modal('我的奖杯　' + count + ' / ' + GAMES.length, list, actions);
}
