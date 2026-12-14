export function difficultyAt(elapsed, settings) {
  const progress = elapsed / settings.secondsPerLevel;
  const ramp = 1 - Math.exp(-progress / 4);
  return {
    level: 1 + Math.floor(progress),
    fallSpeed: settings.fallSpeed + (settings.maxFallSpeed - settings.fallSpeed) * ramp,
    spawnInterval: settings.spawnInterval + (settings.minSpawnInterval - settings.spawnInterval) * ramp,
  };
}

export function pickItem(items, level, random = Math.random()) {
  const pool = items.filter((item) => item.weight > 0 && (item.fromLevel ?? 1) <= level);
  const total = pool.reduce((sum, item) => sum + item.weight, 0);
  let ticket = random * total;
  for (const item of pool) {
    ticket -= item.weight;
    if (ticket < 0) return item;
  }
  return pool.at(-1);
}

export function applyEffect(run, effect, maxLives) {
  run.score = Math.max(0, run.score + (effect.score ?? 0));
  run.lives = Math.max(0, Math.min(maxLives, run.lives + (effect.lives ?? 0)));
  if (effect.heat !== undefined) run.heat = Math.max(0, Math.min(100, run.heat + effect.heat));
  if (effect.time) run.time = { ...effect.time, until: run.elapsed + effect.time.seconds };
}

export function usesHeat(items, rate = 0) {
  return rate > 0 || items.some((item) => item.weight > 0 && (item.effect.heat > 0 || item.onMiss?.heat > 0));
}

export function advanceHeat(run, seconds, rate) {
  run.heat += seconds * rate;
  if (run.heat < 100) return false;
  run.heat = 0;
  run.lives -= 1;
  return true;
}

export function activeTimeEffect(run) {
  return run.time && run.time.until > run.elapsed ? run.time : null;
}

export function effectText(effect) {
  const signed = (value) => value < 0 ? `−${-value}` : `+${value}`;
  return [
    effect.score && `${signed(effect.score)} очк.`,
    effect.lives && `${signed(effect.lives)} ❤`,
    effect.heat === -100 ? 'Сбрасывает жар' : effect.heat && `${signed(effect.heat)}% жара`,
    effect.time && `×${effect.time.multiplier.toLocaleString('ru')} на ${effect.time.seconds} с`,
  ].filter(Boolean).join(' · ');
}
