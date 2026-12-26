import { newProgress, settleSprint } from './progress.js';
import { toast } from './ui.js';

const key = 'memory-game-v1';
const bridge = window.webkit?.messageHandlers?.native;
export const state = newProgress();

export async function load() {
  const json = bridge ? await bridge.postMessage({ action: 'load' }) : localStorage.getItem(key);
  if (json) {
    const saved = JSON.parse(json);
    if (saved.version !== state.version || !Number.isSafeInteger(saved.coins) || saved.coins < 0) {
      throw new Error('无法识别存档版本');
    }
    Object.assign(state, saved);
    if (state.active) {
      settleSprint(state);
      await save();
    }
  }
}

let pending = Promise.resolve();
export function save() {
  const value = JSON.stringify(state);
  pending = pending.then(async () => {
    try {
      if (bridge) await bridge.postMessage({ action: 'save', value });
      else localStorage.setItem(key, value);
      return true;
    } catch {
      toast('本次存档失败，请检查可用空间');
      return false;
    }
  });
  return pending;
}

export function sound(name) {
  if (!state.sound) return;
  if (bridge) bridge.postMessage({ action: 'sound', value: name }).catch(() => {});
  else new Audio('media/' + name + '.mp3').play().catch(() => {});
}
