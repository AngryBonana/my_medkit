import * as THREE from 'three';
import { fallingObject, mascot, sparks } from './models.js';

const ROUND = 30;
const HALF_HEIGHT = 4;
const PLAYER_Y = -2.95;
const directions = new Map([['ArrowLeft', -1], ['ArrowRight', 1], ['a', -1], ['d', 1], ['ф', -1], ['в', 1]]);

export function mountGame(arena) {
  const field = arena.querySelector('.game-field');
  const overlay = arena.querySelector('.game-overlay');
  const start = arena.querySelector('[data-start]');
  const hud = arena.querySelector('.game-hud');
  const scoreOutput = arena.querySelector('[data-score]');
  const timeOutput = arena.querySelector('[data-time]');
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
  const pressed = new Set();

  let halfWidth = 7;
  let target = 0;
  let score = 0;
  let elapsed = 0;
  let spawnIn = 0;
  let chomp = 0;
  let mode = 'ready';
  let lastFrame;

  const steer = (x) => THREE.MathUtils.clamp(x, -halfWidth + 1.04, halfWidth - 1.04);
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
    for (const { model } of objects) model.position.x = steer(model.position.x);
    draw();
  }

  function updateHud() {
    scoreOutput.value = score;
    timeOutput.value = Math.max(0, Math.ceil(ROUND - elapsed));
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
    if (mode === 'running') showOverlay('Пауза', 'Капсулы подождут.', 'Продолжить', 'paused');
  }

  function spawn() {
    const bad = elapsed > 3 && Math.random() < 0.26;
    const model = fallingObject(bad);
    model.position.set(steer((Math.random() * 2 - 1) * halfWidth), HALF_HEIGHT + 0.5, 0.4);
    scene.add(model);
    objects.push({ model, bad });
  }

  function tick(now) {
    if (lastFrame === undefined) lastFrame = now;
    const dt = Math.min((now - lastFrame) / 1000, 0.06);
    lastFrame = now;
    elapsed += dt;
    if (elapsed >= ROUND) {
      updateHud();
      showOverlay('Время вышло!', `Очки за раунд — ${score}.`, 'Играть снова', 'ended');
      return;
    }

    const movement = [...pressed].reduce((sum, direction) => sum + direction, 0);
    target = steer(target + movement * dt * 12);
    const gap = target - body.position.x;
    body.position.x += gap * (1 - Math.exp(-19 * dt));
    body.rotation.y = reducedMotion ? 0 : THREE.MathUtils.clamp(gap * 0.17, -0.35, 0.35);
    body.position.y = PLAYER_Y + (reducedMotion ? 0 : Math.sin(elapsed * 8) * 0.06);

    spawnIn -= dt;
    if (spawnIn <= 0) {
      spawn();
      spawnIn = Math.max(0.35, 0.78 - elapsed * 0.011);
    }

    chomp = Math.max(0, chomp - dt);
    for (let i = objects.length - 1; i >= 0; i--) {
      const { model, bad } = objects[i];
      const position = model.position;
      position.y -= dt * (3.15 + elapsed * 0.064);
      if (!reducedMotion) {
        model.rotation.x += dt * 2;
        model.rotation.z += dt * 2.4;
      }
      const caught = Math.abs(position.x - body.position.x) < 0.76 && Math.abs(position.y - PLAYER_Y - 0.3) < 0.51;
      if (caught) {
        score = Math.max(0, score + (bad ? -2 : 1));
        if (!bad) {
          chomp = 0.38;
          particles.position.set(body.position.x, PLAYER_Y + 0.23, 0.75);
        }
      }
      if (caught || position.y < -HALF_HEIGHT - 0.5) {
        scene.remove(model);
        objects.splice(i, 1);
      }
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
    updateHud();
    draw();
  }

  function begin() {
    if (mode !== 'paused') {
      for (const { model } of objects) scene.remove(model);
      objects.length = 0;
      body.position.set(0, PLAYER_Y, 0);
      target = score = elapsed = spawnIn = chomp = 0;
    }
    mode = 'running';
    lastFrame = undefined;
    start.disabled = false;
    overlay.hidden = true;
    hud.hidden = false;
    updateHud();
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
