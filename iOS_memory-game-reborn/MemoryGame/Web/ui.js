export function el(tag, className = '', text = '') {
  const element = document.createElement(tag);
  element.className = className;
  element.textContent = text;
  return element;
}

export function button(text, action, className = 'btn') {
  const item = el('button', className, text);
  item.type = 'button';
  item.onclick = action;
  return item;
}

export function image(file, alt = '') {
  const item = el('img');
  item.src = 'media/' + file;
  item.alt = alt;
  item.draggable = false;
  return item;
}

const dialog = document.querySelector('.dialog');
const toastBox = document.getElementById('toast');
let toastTimer;
dialog.addEventListener('cancel', event => event.preventDefault());

export function toast(text) {
  clearTimeout(toastTimer);
  // Native modal dialogs occupy the top layer, above all ordinary z-indices.
  (dialog.open ? dialog : document.body).append(toastBox);
  toastBox.textContent = text;
  toastBox.hidden = false;
  toastTimer = setTimeout(() => { toastBox.hidden = true; }, 2600);
}

export function closeModal() {
  if (dialog.open) dialog.close();
  if (dialog.contains(toastBox)) document.body.append(toastBox);
  dialog.replaceChildren();
}

export function modal(title, content, actions = []) {
  closeModal();
  const heading = el('h2', 'modal-title', title);
  heading.id = 'title';
  heading.hidden = !title;
  dialog.append(heading);
  if (content) dialog.append(typeof content === 'string' ? el('p', 'message', content) : content);
  const close = () => {
    if (heading.parentElement === dialog) closeModal();
  };
  if (actions.length) {
    const controls = el('div', 'modal-actions');
    for (const { label, action, primary, disabled } of actions) {
      const item = button(label, () => {
        close();
        action?.();
      }, primary ? 'btn primary' : 'btn');
      item.disabled = !!disabled;
      controls.append(item);
    }
    dialog.append(controls);
  }
  dialog.showModal();
  dialog.scrollTop = 0;
  return close;
}

export async function share(text) {
  try {
    const bridge = window.webkit?.messageHandlers?.native;
    if (bridge) await bridge.postMessage({ action: 'share', value: text });
    else if (navigator.share) await navigator.share({ text });
    else {
      await navigator.clipboard.writeText(text);
      toast('已复制');
    }
  } catch (error) {
    if (error.name !== 'AbortError') toast('无法分享，请稍后重试');
  }
}
