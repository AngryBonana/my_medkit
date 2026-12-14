import config from '../../../config/game.json';
import { effectText, usesHeat } from './rules.js';

export function mountGuide(list) {
  document.querySelector('[data-heat-help]').hidden = !usesHeat(config.items, config.progression.heatPerSecond);
  for (const item of config.items.filter(({ weight }) => weight > 0)) {
    const row = document.createElement('li');
    const swatch = document.createElement('i');
    swatch.className = 'game-item-swatch';
    swatch.dataset.shape = item.shape;
    swatch.style.setProperty('--swatch', item.color);
    swatch.style.setProperty('--accent', item.accent);

    const copy = document.createElement('div');
    const title = document.createElement('strong');
    title.textContent = item.name;
    const details = document.createElement('p');
    const text = effectText(item.effect) || 'Без эффекта';
    const onMiss = item.onMiss && effectText(item.onMiss);
    details.textContent = [
      text,
      (item.fromLevel ?? 1) > 1 && `с уровня ${item.fromLevel}`,
      onMiss && `при пропуске ${onMiss}`,
    ].filter(Boolean).join(' · ');
    copy.append(title, details);
    row.append(swatch, copy);
    list.append(row);
  }
}
