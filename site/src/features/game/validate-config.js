import { boxFaces, textureOptions } from './texture-options.js';

const shapes = ['capsule', 'box', 'blister', 'car'];
const colorPattern = /^#[\da-f]{6}$/i;

export function validateGameConfig({ progression, items }, hasTexture = () => true) {
  const fail = (path, message) => {
    throw new Error(`config/game.json → ${path}: ${message}`);
  };
  const number = (path, value, min, max, integer = false) => {
    if (!Number.isFinite(value) || value < min || value > max || (integer && !Number.isInteger(value))) {
      fail(path, `ожидается ${integer ? 'целое число' : 'число'} от ${min} до ${max}`);
    }
  };

  number('progression.lives', progression?.lives, 1, 9, true);
  number('progression.secondsPerLevel', progression.secondsPerLevel, 2, 120);
  number('progression.fallSpeed', progression.fallSpeed, 1, 10);
  number('progression.maxFallSpeed', progression.maxFallSpeed, progression.fallSpeed, 12);
  number('progression.spawnInterval', progression.spawnInterval, 0.2, 4);
  number('progression.minSpawnInterval', progression.minSpawnInterval, 0.2, progression.spawnInterval);

  number('progression.heatPerSecond', progression.heatPerSecond ?? 0, 0, 20);

  if (!Array.isArray(items) || !items.length) fail('items', 'нужен хотя бы один предмет');
  const ids = new Set();
  for (const [index, item] of items.entries()) {
    const path = `items[${index}]`;
    if (typeof item?.id !== 'string' || !/^[a-z0-9-]+$/.test(item.id) || ids.has(item.id)) {
      fail(`${path}.id`, 'нужно уникальное имя из латиницы в нижнем регистре, цифр или дефисов');
    }
    ids.add(item.id);
    if (typeof item.name !== 'string' || !item.name.trim()) fail(`${path}.name`, 'укажите название');
    if (!shapes.includes(item.shape)) fail(`${path}.shape`, `доступны ${shapes.join(', ')}`);
    for (const field of ['color', 'accent']) {
      if (!colorPattern.test(item[field])) fail(`${path}.${field}`, 'ожидается цвет #RRGGBB');
    }
    if (item.label !== undefined && (typeof item.label !== 'string' || item.label.length > 16)) {
      fail(`${path}.label`, 'надпись должна содержать не больше 16 символов');
    }
    number(`${path}.weight`, item.weight, 0, 1000);
    number(`${path}.fromLevel`, item.fromLevel ?? 1, 1, 100, true);
    number(`${path}.scale`, item.scale ?? 1, 0.5, 1.6);
    if (item.texture !== undefined && item.textures !== undefined) {
      fail(path, 'укажите texture или textures');
    }
    if (item.texture !== undefined) validateTexture(item.texture, `${path}.texture`);
    if (item.textures !== undefined) {
      if (item.shape !== 'box' || !item.textures || typeof item.textures !== 'object' || Array.isArray(item.textures)) {
        fail(`${path}.textures`, 'отдельные грани доступны для формы box');
      }
      const faces = Object.entries(item.textures);
      if (!faces.length) fail(`${path}.textures`, 'укажите хотя бы одну грань');
      for (const [face, value] of faces) {
        if (!boxFaces.includes(face)) fail(`${path}.textures.${face}`, `доступны ${boxFaces.join(', ')}`);
        validateTexture(value, `${path}.textures.${face}`);
      }
    }
    validateEffect(item.effect, `${path}.effect`);
    if (item.onMiss !== undefined) validateEffect(item.onMiss, `${path}.onMiss`);
  }
  if (!items.some((item) => item.weight > 0 && (item.fromLevel ?? 1) === 1)) {
    fail('items', 'с первого уровня должен выпадать хотя бы один предмет');
  }

  function validateTexture(value, path) {
    const options = textureOptions(value);
    if (!options || typeof options !== 'object' || Object.keys(options).some((key) => key !== 'src' && key !== 'crop')) {
      fail(path, 'ожидается имя файла или объект с полями src и crop');
    }
    const { src, crop } = options;
    if (typeof src !== 'string' || !/\.(png|jpe?g|webp)$/.test(src)
      || src.split('/').some((part) => !/^[\p{L}\p{N}_ -][\p{L}\p{N}_. -]*$/u.test(part))) {
      fail(path, 'укажите относительный путь к png, jpg, jpeg или webp внутри game-textures');
    }
    if (!hasTexture(src)) fail(path, `файл game-textures/${src} не найден`);
    if (crop === undefined) return;
    if (!Array.isArray(crop) || crop.length !== 4 || crop.some((value) => !Number.isFinite(value))) {
      fail(`${path}.crop`, 'ожидается массив [x, y, ширина, высота]');
    }
    const [x, y, width, height] = crop;
    if (x < 0 || y < 0 || width <= 0 || height <= 0 || x + width > 1 || y + height > 1) {
      fail(`${path}.crop`, 'область должна помещаться внутри изображения от 0 до 1');
    }
  }

  function validateEffect(effect, path) {
    if (!effect || typeof effect !== 'object' || Array.isArray(effect)) fail(path, 'ожидается объект эффектов');
    for (const key of Object.keys(effect)) {
      if (!['score', 'lives', 'heat', 'time'].includes(key)) fail(`${path}.${key}`, 'неизвестный эффект');
    }
    number(`${path}.score`, effect.score ?? 0, -100, 100, true);
    number(`${path}.lives`, effect.lives ?? 0, -9, 9, true);
    number(`${path}.heat`, effect.heat ?? 0, -100, 100, true);
    if (effect.time === undefined) return;
    const time = effect.time;
    if (time?.type !== 'slow' && time?.type !== 'fast') fail(`${path}.time.type`, 'укажите slow или fast');
    const range = time.type === 'slow' ? [0.2, 0.99] : [1.01, 2.5];
    number(`${path}.time.multiplier`, time.multiplier, ...range);
    number(`${path}.time.seconds`, time.seconds, 0.5, 30);
  }
}
