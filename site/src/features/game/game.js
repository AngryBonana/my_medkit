import * as THREE from 'three';
import config from '../../../config/game.json';
import { fallingObject, mascot, sparks } from './models.js';

import { activeTimeEffect, advanceHeat, applyEffect, difficultyAt, effectText, pickItem, usesHeat } from './rules.js';
import { loadGameTextures } from './textures.js';

const { progression, items } = config;
const HALF_HEIGHT = 4;
const PLAYER_Y = -2.95;
const directions = new Map([['ArrowLeft', -1], ['ArrowRight', 1], ['a', -1], ['d', 1], ['ф', -1], ['в', 1]]);

export async function mountGame(arena) {
  const availableItems = items.filter((item) => item.weight > 0);
  const textureFor = await loadGameTextures(availableItems);
  const field = arena.querySelector('.game-field');
  const overlay = arena.querySelector('.game-overlay');
  const start = arena.querySelector('[data-start]');
  const hud = arena.querySelector('.game-hud');
  const scoreOutput = arena.querySelector('[data-score]');
  const heatMeter = arena.querySelector('.game-heat');
  const heatProgress = arena.querySelector('[data-heat]');
  const heatOutput = arena.querySelector('[data-heat-value]');
  const heatRate = progression.heatPerSecond ?? 0;
  const hasHeat = usesHeat(availableItems, heatRate);
  const levelOutput = arena.querySelector('[data-level]');
  const livesOutput = arena.querySelector('[data-lives]');
  const effectOutput = arena.querySelector('[data-effect]');
  const pickupOutput = arena.querySelector('[data-pickup]');
  const run = { score: 0, lives: progression.lives, elapsed: 0, heat: 0, time: null };
  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'low-power' });

  field.append(renderer.domElement);
  const scene = new THREE.Scene();
  scene.background = new THREE.Color(0x1e3b2e);
  const camera = new THREE.OrthographicCamera(-7, 7, HALF_HEIGHT, -HALF_HEIGHT, 0.1, 60);
  camera.position.set(0, 0, 12);
  scene.add(new THREE.HemisphereLight(0xfff4d8, 0x7c9b8a, 2.45));
  const keyLight = new THREE.DirectionalLight(0xffffff, 2.5);
  keyLight.position.set(-4, 6, 8);
  scene.add(keyLight);

  const dots = new THREE.BufferGeometry();
  const dotPositions = [];
  for (let y = -4; y <= 4; y += 0.5) {
    for (let x = -24; x <= 24; x += 0.5) dotPositions.push(x, y, -3);
  }
  dots.setAttribute('position', new THREE.Float32BufferAttribute(dotPositions, 3));
  scene.add(new THREE.Points(dots, new THREE.PointsMaterial({ color: 0x98bc99, size: 2, opacity: 0.27, transparent: true, sizeAttenuation: false })));

  const { body, mouth, tongue } = mascot();
  body.position.set(0, PLAYER_Y, 0);
  scene.add(body);
  const particles = sparks(8);
  particles.visible = false;
  scene.add(particles);
  const objects = [];
  const templates = new Map(availableItems.map((item) => [item.id, fallingObject(item, textureFor)]));
  const pressed = new Set();

  let halfWidth = 7;
  let target = 0;
  let spawnIn = 0;
  let chomp = 0;
  let pickupUntil = 0;
  let mode = 'ready';
  let lastFrame;

  const steer = (x) => THREE.MathUtils.clamp(x, -halfWidth + 1.04, halfWidth - 1.04);
  const placeItem = (x, radius) => {
    const limit = Math.max(0, halfWidth - radius);
    return THREE.MathUtils.clamp(x, -limit, limit);
  };
  const draw = () => renderer.render(scene, camera);

  function resize() {
    const { width, height } = field.getBoundingClientRect();
    if (!width || !height) return;
    halfWidth = HALF_HEIGHT * width / height;
    camera.left = -halfWidth;
    camera.right = halfWidth;
    camera.updateProjectionMatrix();
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.75));
    renderer.setSize(width, height, false);
    target = steer(target);
    body.position.x = steer(body.position.x);
    for (const { model, radius } of objects) model.position.x = placeItem(model.position.x, radius);
    draw();
  }

  function updateHud(level, time) {
    const rate = time?.multiplier.toLocaleString('ru');
    const seconds = time && Math.ceil(time.until - run.elapsed);
    const title = time?.type === 'slow' ? 'Замедление' : 'Ускорение';
    const effect = time ? `${title} ×${rate} · ${seconds} с` : '';
    if (scoreOutput.value !== String(run.score)) scoreOutput.value = run.score;
    if (livesOutput.value !== String(run.lives)) livesOutput.value = run.lives;
    const heat = Math.floor(run.heat);
    if (heatProgress.value !== heat) {
      heatProgress.value = heat;
      heatOutput.textContent = `${heat}%`;
      heatMeter.dataset.hot = String(heat >= 75);
    }
    if (levelOutput.value !== String(level)) levelOutput.value = level;
    if (effectOutput.textContent !== effect) effectOutput.textContent = effect;
    effectOutput.hidden = !time;
    const tempo = time?.type ?? '';
    if (arena.dataset.tempo !== tempo) arena.dataset.tempo = tempo;
    pickupOutput.hidden = run.elapsed >= pickupUntil;
  }

  function showOverlay(title, message, label, nextMode) {
    mode = nextMode;
    pressed.clear();
    renderer.setAnimationLoop(null);
    overlay.hidden = false;
    arena.querySelector('[data-result]').textContent = title;
    arena.querySelector('[data-message]').textContent = message;
    start.textContent = label;
    if (!document.hidden) start.focus();
  }

  function pause() {
    if (mode === 'running') showOverlay('Пауза', 'Предметы подождут.', 'Продолжить', 'paused');
  }

  function spawn(level) {
    const item = pickItem(items, level);
    const model = templates.get(item.id).clone();
    const radius = (item.shape === 'car' ? 0.81 : 0.55) * (item.scale ?? 1);
    const availableWidth = Math.max(0, halfWidth - radius);
    model.position.set((Math.random() * 2 - 1) * availableWidth, HALF_HEIGHT + radius, 0.4);
    if (item.shape === 'capsule') model.rotation.z = Math.PI / 4;
    scene.add(model);
    objects.push({ model, item, radius });
  }

  function affect(item, effect, missed) {
    applyEffect(run, effect, progression.lives);
    const details = effectText(effect);
    pickupOutput.textContent = `${missed ? 'Пропуск · ' : ''}${item.name}${details ? ` · ${details}` : ''}`;
    pickupUntil = run.elapsed + 1.7;
  }

  function tick(now) {
    if (lastFrame === undefined) lastFrame = now;
    const dt = Math.min((now - lastFrame) / 1000, 0.12);
    lastFrame = now;
    run.elapsed += dt;
    const { level, fallSpeed, spawnInterval } = difficultyAt(run.elapsed, progression);
    const time = activeTimeEffect(run);
    const worldStep = dt * (time?.multiplier ?? 1);

    const movement = [...pressed].reduce((sum, direction) => sum + direction, 0);
    target = steer(target + movement * dt * 12);
    const gap = target - body.position.x;
    body.position.x += gap * (1 - Math.exp(-19 * dt));
    body.rotation.y = reducedMotion ? 0 : THREE.MathUtils.clamp(gap * 0.17, -0.35, 0.35);
    body.position.y = PLAYER_Y + (reducedMotion ? 0 : Math.sin(run.elapsed * 8) * 0.06);

    spawnIn -= worldStep;
    if (spawnIn <= 0) {
      spawn(level);
      spawnIn += spawnInterval;
    }

    chomp = Math.max(0, chomp - dt);
    for (let i = objects.length - 1; i >= 0; i--) {
      const { model, item, radius } = objects[i];
      const position = model.position;
      const previousY = position.y;
      position.y -= worldStep * fallSpeed;
      if (!reducedMotion) {
        if (item.shape === 'car' || item.shape === 'box') {
          model.rotation.x = Math.sin(position.y * 1.15) * 0.27;
          model.rotation.y = Math.sin(position.y * 1.5) * 0.34;
          model.rotation.z = Math.cos(position.y * 1.2) * 0.19;
        } else {
          model.rotation.x += worldStep * 1.8;
          model.rotation.z += worldStep * 1.4;
        }
      }

      const mouthY = PLAYER_Y + 0.3;
      const caught = Math.abs(position.x - body.position.x) < 0.56 + radius * 0.55
        && previousY >= mouthY - 0.3 && position.y <= mouthY + radius * 0.5;
      const missed = position.y < -HALF_HEIGHT - radius;
      if (caught) {
        affect(item, item.effect, false);
        if ((item.effect.lives ?? 0) >= 0) {
          chomp = 0.38;
          particles.position.set(body.position.x, PLAYER_Y + 0.23, 0.75);
        }
      } else if (missed && item.onMiss) {
        affect(item, item.onMiss, true);
      }
      if (caught || missed) {
        scene.remove(model);
        objects.splice(i, 1);
      }
      if (run.lives === 0) break;
    }

    const overheated = run.lives > 0 && advanceHeat(run, dt, heatRate);
    if (overheated) {
      pickupOutput.textContent = 'Перегрев · −1 ❤';
      pickupUntil = run.elapsed + 1.7;
    }
    if (run.lives === 0) {
      updateHud(level, activeTimeEffect(run));
      draw();
      const title = overheated ? 'Аптечка перегрелась!' : 'Аптечка выдохлась!';
      showOverlay(title, `Очки — ${run.score}. Уровень — ${level}.`, 'Играть снова', 'ended');
      return;
    }

    mouth.scale.y = 0.068 + chomp * 0.23;
    tongue.position.y = 0.123 - chomp * 0.12;
    particles.visible = !reducedMotion && chomp > 0;
    for (const [index, spark] of particles.children.entries()) {
      const angle = index * Math.PI / 4;
      const radius = 0.32 + (0.38 - chomp) * 2.5;
      spark.position.set(Math.cos(angle) * radius, Math.sin(angle) * radius, 0);
      spark.scale.setScalar(chomp * 0.25);
    }
    updateHud(level, activeTimeEffect(run));
    draw();
  }

  function begin() {
    if (mode !== 'paused') {
      for (const { model } of objects) scene.remove(model);
      objects.length = 0;
      body.position.set(0, PLAYER_Y, 0);
      target = spawnIn = chomp = pickupUntil = 0;
      Object.assign(run, { score: 0, lives: progression.lives, elapsed: 0, heat: 0, time: null });
    }
    mode = 'running';
    lastFrame = undefined;
    start.disabled = false;
    overlay.hidden = true;
    hud.hidden = false;
    heatMeter.hidden = !hasHeat;
    updateHud(difficultyAt(run.elapsed, progression).level, activeTimeEffect(run));
    field.focus({ preventScroll: true });
    arena.scrollIntoView({ block: 'center' });
    renderer.setAnimationLoop(tick);
  }

  function point(event) {
    if (mode !== 'running') return;
    const rect = field.getBoundingClientRect();
    target = steer(((event.clientX - rect.left) / rect.width * 2 - 1) * halfWidth);
  }

  renderer.domElement.addEventListener('pointermove', point);
  renderer.domElement.addEventListener('pointerdown', (event) => {
    renderer.domElement.setPointerCapture(event.pointerId);
    field.focus({ preventScroll: true });
    point(event);
  });
  field.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') pause();
    const direction = directions.get(event.key.toLowerCase());
    if (mode === 'running' && direction) {
      event.preventDefault();
      pressed.add(direction);
    }
  });
  field.addEventListener('keyup', (event) => pressed.delete(directions.get(event.key.toLowerCase())));
  field.addEventListener('blur', pause);
  document.addEventListener('visibilitychange', () => { if (document.hidden) pause(); });
  const pauseButton = arena.querySelector('[data-pause]');
  pauseButton.addEventListener('pointerdown', (event) => event.preventDefault());
  pauseButton.addEventListener('click', pause);
  start.addEventListener('click', begin);
  new ResizeObserver(resize).observe(field);
  resize();
  begin();
}
