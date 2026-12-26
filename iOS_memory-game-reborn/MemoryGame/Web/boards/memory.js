// Tile indices preserve identity when the board rotates or a tile changes position.
function picture(name, label = '') {
    const image = new Image();
    image.src = `media/${name}.webp`;
    image.alt = label;
    image.draggable = false;
    return image;
}

function countQuestion(stage, puzzle, phase, move) {
    const dialog = document.createElement('section');
    dialog.className = 'memory-question';
    const message = document.createElement('p');
    message.textContent = '请选择刚才看到的图案数量。';
    if (phase === 'review') {
        message.textContent = `${puzzle.solved ? '正确！答案是' : '错误，正确答案是'} ${puzzle.data[6]}。`;
        message.className = puzzle.solved ? 'correct' : 'wrong';
    }
    const title = document.createElement('strong');
    title.textContent = '几个格子？';
    dialog.append(title, message);
    puzzle.choices.forEach((value, index) => {
        const button = document.createElement('button');
        button.textContent = value;
        button.disabled = phase !== 'play';
        if (phase === 'review') {
            if (Number(value) === puzzle.data[6]) button.className = 'correct';
            else if (index === puzzle.answers[0]) button.className = 'wrong';
        }
        button.onclick = () => move({ kind: 'choice', index });
        dialog.append(button);
    });
    stage.classList.add('counting');
    stage.append(dialog);
}

function reviewText(puzzle) {
    const { game, target, answers, data } = puzzle;
    if (game === 1) {
        const hits = answers.filter(index => target.includes(index)).length;
        return `记对 ${hits}/${target.length} 格 · 虚线标出漏选位置`;
    }
    if (game === 2) return `${data[1] > 0 ? '顺' : '逆'}时针旋转 ${Math.abs(data[1])}°`;
    if (game === 6 && answers.length) {
        return `第 ${answers.length} 步，你点了第 ${target.indexOf(answers.at(-1)) + 1} 个`;
    }
    return '';
}

function reviewCell(cell, puzzle, index) {
    const { game, target, answers, failed, solved } = puzzle;
    const order = target.indexOf(index);
    const chosen = index === answers.at(-1);
    if (game === 6 && failed && order >= 0) {
        cell.textContent = order + 1;
        cell.classList.add('step', order < answers.length ? 'lit' : 'later');
        if (order === answers.length - 1) cell.classList.add('expected');
        if (chosen) cell.classList.add('mistake');
        cell.style.animationDelay = `${order * Math.min(140, 1150 / target.length)}ms`;
        return;
    }
    if (chosen && failed) {
        cell.classList.add('wrong');
        cell.append(picture('wronganswer', '答错了'));
    } else if (failed && order >= 0 && !answers.includes(index)) {
        if (game === 1 || game === 2) cell.classList.add('missed');
        else if (game === 7 || game === 9) cell.classList.add('solution');
        else cell.classList.add('unselected');
    } else if (chosen && solved && game !== 9) {
        cell.append(picture('rightanswer', '答对了'));
    }
}

function createCell(puzzle, tile, index, phase, move) {
    const { game, columns, hexagonal } = puzzle;
    const cell = document.createElement('button');
    cell.className = 'memory-cell';
    cell.disabled = phase !== 'play' || tile.disabled;
    cell.onclick = () => move({ kind: 'tile', index });
    const row = hexagonal ? Math.round(tile.y * 2 / Math.sqrt(3)) : Math.round(tile.y);
    cell.setAttribute('aria-label', `第 ${row + 1} 行，第 ${Math.floor(tile.x) + 1} 列`);

    // Android uses one tenth of a cell as the gap, including both outside edges.
    const size = 100 / (columns * 1.1 + 0.1);
    const pitch = size * 1.1;
    const height = hexagonal ? size * 2 / Math.sqrt(3) : size;
    const centerY = hexagonal ? 50 - (columns - 2) * Math.sqrt(3) * pitch / 4 : size * 0.6;
    const moving = phase === 'preview' && (game === 2 || game === 8);
    const x = moving ? index % columns : tile.x;
    const y = moving ? Math.floor(index / columns) : tile.y;
    cell.style.width = `${size}%`;
    cell.style.height = `${height}%`;
    cell.style.left = `${x * pitch + size * 0.1}%`;
    cell.style.top = `${y * pitch + centerY - height / 2}%`;

    if (game === 6 || game === 9) cell.classList.add('circle');
    if (hexagonal) cell.classList.add('hex');
    const wrongPicture = game === 9 && puzzle.failed && index === puzzle.answers.at(-1);
    if (tile.icon && (phase === 'preview' || (!tile.hidden && !wrongPicture))) {
        cell.classList.add('pictured');
        cell.append(picture(tile.icon));
    }
    if (phase === 'preview') return cell;

    if (game === 6 && tile.hidden && tile.value) cell.classList.add('masked');
    if (!tile.hidden && !tile.icon && (tile.active || tile.selected)) cell.classList.add('lit');
    if (phase === 'play' && ((game === 4 && tile.active) || game === 7)) {
        cell.classList.add('appearing');
    }
    if (phase === 'review') reviewCell(cell, puzzle, index);
    return cell;
}

function ease(fraction) {
    const clamped = Math.min(1, Math.max(0, fraction));
    return (1 - Math.cos(clamped * Math.PI)) / 2;
}

function rotation(angle) {
    const radians = angle * Math.PI / 180;
    const scale = 1 / (Math.abs(Math.cos(radians)) + Math.abs(Math.sin(radians)));
    return `rotate(${angle}deg) scale(${scale})`;
}

function replayRotation(grid, angle) {
    // Cells are already at their final coordinates. Rewind the grid before replay.
    const frames = [];
    const steps = Math.abs(angle) / 5;
    for (let i = 0; i <= steps; i++) {
        frames.push({ transform: rotation(angle * (i / steps - 1)) });
    }
    grid.animate(frames, {
        delay: 180, duration: 450 + 3 * Math.abs(angle), easing: 'ease-in-out', fill: 'backwards'
    });
}

function drawPreviewCell(cell, tile, index, puzzle, elapsed, entryTime, transition) {
    const { game, columns, data } = puzzle;
    if (game === 4) {
        if (tile.value !== 1) return;
        const showing = elapsed < 1400;
        cell.classList.toggle('lit', showing);
        const scale = elapsed < 1200 ? ease(elapsed / 200) : 1 - ease((elapsed - 1200) / 200);
        cell.style.transform = showing ? `scale(${scale})` : '';
        return;
    }
    if (game === 5 || game === 7) {
        cell.hidden = tile.hidden || elapsed < 0;
        cell.style.transform = `scale(${ease(elapsed / (game === 5 ? 200 : 300))})`;
        return;
    }
    const order = Math.floor(index / columns) + (index % columns) * columns;
    const delay = 400 * order / (columns * columns);
    cell.style.opacity = game === 3 ? ease(entryTime / 400) : ease((entryTime - delay) / 300);
    cell.classList.toggle('lit', elapsed >= 0 && tile.active && !tile.hidden);
    if (game === 9 && tile.icon) {
        const visible = elapsed >= 0 && !tile.hidden;
        cell.classList.toggle('pictured', visible);
        cell.firstElementChild.hidden = !visible;
    }
    if (game === 8) {
        const destination = data[8 + index];
        const dx = (destination % columns - index % columns) * 110 * transition;
        const dy = (Math.floor(destination / columns) - Math.floor(index / columns)) * 110 * transition;
        cell.style.transform = `translate(${dx}%, ${dy}%)`;
    }
}

// The host owns the active clock. Negative time covers the 800 ms ready dial
// and grid entry. The path game has an extra 500 ms wait before its first dot.
export function renderMemory(root, puzzle, phase, move, elapsed = 0) {
    const { game, columns, tiles, data } = puzzle;
    const stage = document.createElement('div');
    stage.className = 'memory-stage';
    root.replaceChildren(stage);
    if (game === 5 && phase !== 'preview') {
        countQuestion(stage, puzzle, phase, move);
        return;
    }
    const hint = document.createElement('div');
    hint.className = 'memory-hint';
    if (game === 9) {
        hint.classList.add('target');
        if (puzzle.targetIcon) hint.append(picture(puzzle.targetIcon, '找出这张图片的位置'));
    }
    if (puzzle.failed && game !== 9) hint.textContent = reviewText(puzzle);
    if ([1, 2, 6, 9].includes(game)) stage.append(hint);

    const arena = document.createElement('div');
    arena.className = 'memory-arena';
    const grid = document.createElement('div');
    grid.className = 'memory-grid';
    const width = puzzle.hexagonal ? 100 : Math.min(100, columns * 20);
    grid.style.width = `min(${width}cqw, 100cqh)`;
    grid.style.setProperty('--cell-size', `${100 / (columns * 1.1 + 0.1)}cqw`);
    const cells = new Map();
    tiles.forEach((tile, index) => {
        if ((game === 5 || game === 7 || game === 8) && !tile.value) return;
        const cell = createCell(puzzle, tile, index, phase, move);
        grid.append(cell);
        cells.set(index, cell);
    });
    arena.append(grid);
    stage.append(arena);
    if (phase === 'review' && puzzle.failed && game === 2) replayRotation(grid, data[1]);
    if (phase !== 'preview') return;

    const ready = document.createElement('div');
    ready.className = 'memory-ready';
    ready.textContent = '准备！';
    stage.append(ready);
    const entryDuration = game === 6 ? 1200 : 700;
    if (game === 1) {
        hint.textContent = `记住 ${puzzle.target.length} 格 · ${(puzzle.previewMs / 1000).toFixed(1)} 秒`;
    }
    function frame(time) {
        const entryTime = time + entryDuration;
        ready.hidden = entryTime >= 0;
        grid.hidden = entryTime < 0;
        hint.style.visibility = time < 0 ? 'hidden' : 'visible';
        if (entryTime < 0) {
            ready.style.setProperty('--progress', `${1 + entryTime / 800}turn`);
            return;
        }
        const transition = data[2] ? ease((time - puzzle.previewMs) / data[2]) : 0;
        if (game === 2) grid.style.transform = rotation(data[1] * transition);
        cells.forEach((cell, index) => {
            drawPreviewCell(cell, tiles[index], index, puzzle, time, entryTime, transition);
        });
    }
    frame(elapsed);
    return frame;
}
