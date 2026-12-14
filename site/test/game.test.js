import assert from 'node:assert/strict';
import test from 'node:test';
import config from '../config/game.json' with { type: 'json' };
import { activeTimeEffect, advanceHeat, applyEffect, difficultyAt, effectText, pickItem, usesHeat } from '../src/features/game/rules.js';
import { validateGameConfig } from '../src/features/game/validate-config.js';

test('configuration supports all enabled shapes and rejects an invalid slow effect', () => {
  assert.doesNotThrow(() => validateGameConfig(config));
  const edited = structuredClone(config);
  edited.items.find((item) => item.id === 'slow').effect.time.multiplier = 1.5;
  assert.throws(() => validateGameConfig(edited), /items\[1\]\.effect\.time\.multiplier/);
  edited.items = edited.items.map((item) => ({ ...item, fromLevel: 2 }));
  edited.items[1].effect.time.multiplier = 0.5;
  assert.throws(() => validateGameConfig(edited), /первого уровня/);
});

test('a custom rectangle can combine catch effects and set a separate miss effect', () => {
  const edited = structuredClone(config);
  const bonus = {
    id: 'ice-box', name: 'Коробка льда', color: '#5BB7E4', accent: '#DAF6FF',
    shape: 'box', label: 'ЛЁД', weight: 8, fromLevel: 3,
    effect: { score: 2, time: { type: 'slow', multiplier: 0.6, seconds: 5 } },
    onMiss: { lives: -1 },
  };
  edited.items.push(bonus);
  assert.doesNotThrow(() => validateGameConfig(edited));
  assert.equal(pickItem(edited.items, 2, 0.99).id, 'ubn');
  assert.equal(pickItem(edited.items, 3, 0.99).id, bonus.id);
  const run = { elapsed: 0, time: null, score: 0, lives: 3 };
  applyEffect(run, bonus.effect, 3);
  assert.equal(run.score, 2);
  assert.equal(activeTimeEffect(run).multiplier, 0.6);
  applyEffect(run, bonus.onMiss, 3);
  assert.equal(run.lives, 2);
});

test('spawn selection respects weight, disabled types and unlock level', () => {
  const items = [
    { id: 'disabled', weight: 0 },
    { id: 'common', weight: 3 },
    { id: 'car', weight: 1, fromLevel: 2 },
  ];
  assert.equal(pickItem(items, 1, 0).id, 'common');
  assert.equal(pickItem(items, 1, 0.99).id, 'common');
  assert.equal(pickItem(items, 2, 0.74).id, 'common');
  assert.equal(pickItem(items, 2, 0.75).id, 'car');
});

test('difficulty keeps gaining levels while speed and spawn rate approach safe limits', () => {
  const settings = config.progression;
  const start = difficultyAt(0, settings);
  const next = difficultyAt(settings.secondsPerLevel, settings);
  const late = difficultyAt(10_000, settings);
  assert.equal(start.level, 1);
  assert.equal(next.level, 2);
  assert.ok(next.fallSpeed > start.fallSpeed && next.spawnInterval < start.spawnInterval);
  assert.ok(late.level > next.level && late.fallSpeed <= settings.maxFallSpeed);
  assert.ok(late.spawnInterval >= settings.minSpawnInterval);
});

test('tempo expires at the expected time and a new effect replaces it', () => {
  const run = { elapsed: 10, time: null, score: 0, lives: 2 };
  const maxLives = 3;
  const effect = (id) => config.items.find((item) => item.id === id).effect;
  applyEffect(run, effect('slow'), maxLives);
  assert.equal(activeTimeEffect(run).type, 'slow');
  run.elapsed = 14;
  applyEffect(run, effect('fast'), maxLives);
  run.elapsed = 18.9;
  assert.equal(activeTimeEffect(run).type, 'fast');
  run.elapsed = 19;
  assert.equal(activeTimeEffect(run), null);
  applyEffect(run, { lives: 9 }, maxLives);
  assert.equal(run.lives, maxLives);
  applyEffect(run, effect('ubn'), maxLives);
  applyEffect(run, { score: -10, lives: -2 }, maxLives);
  assert.equal(run.score, 0);
  assert.equal(run.lives, 0);
});

test('box textures accept multiple faces and crops from one image', () => {
  const hasExample = (path) => path === 'package-example.png';
  assert.doesNotThrow(() => validateGameConfig(config, hasExample));
  const edited = structuredClone(config);
  const box = edited.items.find((item) => item.id === 'lyrica');
  box.textures.left = 'missing.png';
  assert.throws(() => validateGameConfig(edited, hasExample), /textures\.left.*файл/);
  delete box.textures.left;
  box.textures.top.crop = [0.8, 0.15, 0.5, 0.7];
  assert.throws(() => validateGameConfig(edited, hasExample), /textures\.top\.crop/);
});

test('one image can be assigned to any model, and invalid paths and faces are rejected', () => {
  const edited = structuredClone(config);
  const capsule = edited.items.find((item) => item.id === 'mint');
  capsule.texture = 'subfolder/текстура.webp';
  assert.doesNotThrow(() => validateGameConfig(edited));
  capsule.texture = '../private.png';
  assert.throws(() => validateGameConfig(edited), /items\[0\]\.texture/);
  delete capsule.texture;
  capsule.textures = { front: 'package-example.png' };
  assert.throws(() => validateGameConfig(edited), /textures.*box/);
  delete capsule.textures;
  edited.items.find((item) => item.id === 'lyrica').textures.unknown = 'package-example.png';
  assert.throws(() => validateGameConfig(edited), /textures\.unknown/);
});

test('named items keep the configured slow, fast and recovery effects', () => {
  const item = (id) => config.items.find((entry) => entry.id === id);
  assert.equal(item('slow').name, 'Лоперамид');
  assert.deepEqual(item('slow').effect.time, { type: 'slow', multiplier: 0.75, seconds: 3 });
  assert.equal(item('lyrica').textures.front.src, 'package-example.png');
  assert.deepEqual(item('lyrica').effect.time, { type: 'slow', multiplier: 0.3, seconds: 10 });
  assert.equal(item('fast').name, 'Кофеин');
  assert.deepEqual(item('fast').effect.time, { type: 'fast', multiplier: 1.65, seconds: 5 });
  assert.equal(item('box').name, 'Электролиты');
  assert.equal(item('box').effect.lives, 1);
});

test('paracetamol clears heat and overheating takes one life per full gauge', () => {
  const run = { elapsed: 0, heat: 0, score: 0, lives: 3 };
  const rate = config.progression.heatPerSecond;
  const effect = config.items.find((item) => item.id === 'paracetamol').effect;
  assert.ok(usesHeat(config.items, rate));
  assert.equal(advanceHeat(run, 10, rate), false);
  assert.equal(run.heat, 30);
  applyEffect(run, effect, 3);
  assert.match(effectText(effect), /Сбрасывает жар/);
  assert.equal(run.heat, 0);
  assert.equal(run.lives, 3);
  assert.equal(advanceHeat(run, 33, rate), false);
  assert.equal(run.heat, 99);
  assert.equal(advanceHeat(run, 1, rate), true);
  assert.deepEqual({ heat: run.heat, lives: run.lives }, { heat: 0, lives: 2 });
  assert.equal(advanceHeat(run, 1, rate), false);
  assert.equal(run.lives, 2);
});

test('older configs can omit heat, and invalid heat values are rejected', () => {
  const edited = structuredClone(config);
  delete edited.progression.heatPerSecond;
  delete edited.items.find((item) => item.id === 'paracetamol').effect.heat;
  assert.doesNotThrow(() => validateGameConfig(edited));
  assert.equal(usesHeat(edited.items), false);
  edited.progression.heatPerSecond = -1;
  assert.throws(() => validateGameConfig(edited), /progression\.heatPerSecond/);
  edited.progression.heatPerSecond = 3;
  edited.items.find((item) => item.id === 'paracetamol').effect.heat = -101;
  assert.throws(() => validateGameConfig(edited), /effect\.heat/);
});
