export class Tile {
  id = 0;
  text = '';
  icon = '';
  color = '#5B7DE8';
  active = false;
  selected = false;
  hidden = false;
  disabled = false;
  rotation = 0;
  x = 0;
  y = 0;
  value = 0;
}

export class Puzzle {
  game = 1;
  level = 1;
  columns = 3;
  tiles = [];
  target = [];
  answers = [];
  choices = [];
  title = '';
  subtitle = '';
  targetIcon = '';
  targetText = '';
  targetColor = '#26355D';
  previewMs = 0;
  timeLimitMs = 0;
  sequence = false;
  hexagonal = false;
  mode = 'grid';
  data = [];
  score = 0;
  solved = false;
  failed = false;
}

export class Move {
  kind = 'tile';
  index = 0;
  direction = 0;
  // Directions are up=0, right=1, down=2, left=3.
}

export class Outcome {
  correct = true;
  complete = false;
  points = 0;
  message = '';
}

// Online rounds use java.util.Random. Keep all 48 bits of state, even for a
// server-supplied long that cannot be represented exactly by a JS Number.
const MULTIPLIER = 0x5DEECE66Dn;
const MASK = (1n << 48n) - 1n;
export class JavaRandom {
  constructor(seed) {
    this.state = (BigInt(seed) ^ MULTIPLIER) & MASK;
  }

  nextBits(bits) {
    this.state = (this.state * MULTIPLIER + 11n) & MASK;
    return Number(this.state >> BigInt(48 - bits));
  }

  nextDouble() {
    return (this.nextBits(26) * 2 ** 27 + this.nextBits(27)) / 2 ** 53;
  }

  nextBoolean() {
    return this.nextBits(1) === 1;
  }

  nextInt(bound) {
    if (!Number.isInteger(bound) || bound < 1 || bound > 0x7FFFFFFF) {
      throw new RangeError('Expected a positive 32-bit bound');
    }
    if ((bound & (bound - 1)) === 0) {
      return Math.floor(bound * this.nextBits(31) / 2 ** 31);
    }
    const limit = 2 ** 31 - (2 ** 31 % bound);
    let bits;
    do {
      bits = this.nextBits(31);
    } while (bits >= limit);
    return bits % bound;
  }
}

let generator = null;
export let online = false;

export function seedRandom(seed, isOnline = true) {
  generator = seed == null ? null : new JavaRandom(seed);
  online = generator !== null && isOnline;
}

export function randomDouble() {
  return generator ? generator.nextDouble() : Math.random();
}

export function randomBoolean() {
  return generator ? generator.nextBoolean() : Math.random() >= 0.5;
}

export function randomInt(max) {
  const bound = Math.max(1, Math.floor(max));
  return generator ? generator.nextInt(bound) : Math.floor(Math.random() * bound);
}

export function shuffled(size) {
  const values = [];
  for (let i = 0; i < size; i++) { values.push(i); }
  for (let i = size - 1; i > 0; i--) {
    const j = randomInt(i + 1);
    [values[i], values[j]] = [values[j], values[i]];
  }
  return values;
}

export function makeTiles(size) {
  return Array.from({ length: size }, (_, id) => {
    const tile = new Tile();
    tile.id = id;
    return tile;
  });
}
