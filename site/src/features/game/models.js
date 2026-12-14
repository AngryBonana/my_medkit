import * as THREE from 'three';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';
import { boxFaces } from './texture-options.js';

const material = (color) => new THREE.MeshStandardMaterial({ color, roughness: 0.47 });
const orange = material(0xff762e);
const caramel = material(0xae3e20);
const ivory = material(0xffedcf);
const ink = material(0x301c19);
const pink = material(0xff877b);
const star = material(0xfaf49f);
const sphere = new THREE.SphereGeometry(1, 16, 12);
const capsuleBody = new THREE.CapsuleGeometry(0.21, 0.46, 8, 24);
const pillTip = new THREE.SphereGeometry(0.21, 20, 12);
const pillBarrel = new THREE.CylinderGeometry(0.21, 0.21, 0.23, 20);
const blisterBase = new RoundedBoxGeometry(0.83, 0.58, 0.12, 2, 0.07);

function mesh(group, geometry, paint, x = 0, y = 0, z = 0) {
  const part = new THREE.Mesh(geometry, paint);
  part.position.set(x, y, z);
  group.add(part);
  return part;
}

function ellipsoid(group, paint, x, y, z, width, height, depth) {
  const part = mesh(group, sphere, paint, x, y, z);
  part.scale.set(width, height, depth);
  return part;
}

function box(group, paint, x, y, z, width, height, depth, radius = 0.03) {
  return mesh(group, new RoundedBoxGeometry(width, height, depth, 3, radius), paint, x, y, z);
}

export function mascot() {
  const body = new THREE.Group();
  box(body, caramel, 0, 0, 0, 1.47, 1.11, 0.69, 0.19);
  box(body, orange, 0, 0.03, 0.19, 1.51, 1.11, 0.55, 0.19);
  const handle = mesh(body, new THREE.TorusGeometry(0.28, 0.073, 10, 25, Math.PI), orange, 0, 0.53, 0.05);
  handle.scale.y = 0.72;
  box(body, ivory, 0, -0.22, 0.49, 0.34, 0.125, 0.07);
  box(body, ivory, 0, -0.22, 0.49, 0.125, 0.34, 0.07);
  for (const side of [-1, 1]) {
    ellipsoid(body, ink, side * 0.23, 0.27, 0.47, 0.062, 0.092, 0.036);
    ellipsoid(body, ivory, side * 0.23 - 0.014, 0.298, 0.502, 0.017, 0.022, 0.012);
    ellipsoid(body, orange, side * 0.73, 0.03, 0.04, 0.24, 0.09, 0.11).rotation.z = side * 0.45;
    ellipsoid(body, ivory, side * 0.93, 0.13, 0.12, 0.155, 0.16, 0.12);
    ellipsoid(body, caramel, side * 0.39, -0.59, 0.15, 0.22, 0.13, 0.27);
  }
  const mouth = ellipsoid(body, ink, 0, 0.15, 0.485, 0.15, 0.068, 0.029);
  const tongue = ellipsoid(body, pink, 0.013, 0.123, 0.51, 0.07, 0.027, 0.014);
  return { body, mouth, tongue };
}

const rubber = material(0x171b28);
const hub = material(0xc5cfe6);
const glass = material(0x90dafa);
const siren = material(0x64b5ff);
const sirenRed = material(0xff3d55);

function addLabel(group, label, y, z, width) {
  if (!label) return;
  const canvas = document.createElement('canvas');
  canvas.width = 512;
  canvas.height = 128;
  const ctx = canvas.getContext('2d');
  ctx.font = '800 85px system-ui, sans-serif';
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  ctx.fillStyle = '#18243a';
  ctx.fillText(label, 256, 65, 490);
  const texture = new THREE.CanvasTexture(canvas);
  texture.colorSpace = THREE.SRGBColorSpace;
  mesh(group, new THREE.PlaneGeometry(width, width / 4),
    new THREE.MeshBasicMaterial({ map: texture, transparent: true, depthWrite: false }), 0, y, z);
}

function texturedMaterial(map, fallback) {
  return map ? new THREE.MeshStandardMaterial({ map, roughness: 0.55 }) : fallback;
}

export function fallingObject({ shape, color, accent, label, scale = 1, texture, textures }, textureFor) {
  const item = new THREE.Group();
  const base = material(color);
  const detail = material(accent);
  const map = textureFor(texture);
  if (shape === 'blister') {
    mesh(item, blisterBase, texturedMaterial(map, base));
    for (const x of [-0.24, 0, 0.24]) {
      for (const y of [-0.13, 0.13]) ellipsoid(item, detail, x, y, 0.065, 0.085, 0.085, 0.066);
    }
  } else if (shape === 'box') {
    // Order matches the material groups of BoxGeometry and RoundedBoxGeometry.
    const maps = boxFaces.map((face) => textureFor(textures?.[face]) ?? (face === 'front' ? map : null));
    const hasTexture = maps.some(Boolean);
    const depth = hasTexture ? 0.26 : 0.39;
    const paints = maps.map((faceMap) => texturedMaterial(faceMap, base));
    box(item, paints, 0, 0, 0, hasTexture ? 1.18 : 1.03, hasTexture ? 0.49 : 0.62, depth);
    if (!maps[boxFaces.indexOf('front')]) {
      box(item, detail, 0, 0, depth / 2 + 0.007, 0.9, 0.31, 0.026);
      addLabel(item, label, 0, depth / 2 + 0.025, 0.73);
    }
  } else if (shape === 'car') {
    box(item, texturedMaterial(map, base), 0, -0.07, 0, 1.52, 0.41, 0.64, 0.09);
    box(item, base, -0.14, 0.23, 0, 0.94, 0.37, 0.6, 0.09);
    box(item, glass, -0.15, 0.25, 0.31, 0.72, 0.2, 0.025);
    box(item, base, -0.18, 0.25, 0.33, 0.055, 0.2, 0.016);
    if (!map) {
      box(item, detail, 0, -0.04, 0.324, 1.3, 0.16, 0.035);
      addLabel(item, label, -0.043, 0.35, 0.67);
    }
    box(item, siren, -0.26, 0.45, 0, 0.22, 0.12, 0.34);
    box(item, sirenRed, -0.04, 0.45, 0, 0.18, 0.12, 0.34);
    for (const x of [-0.47, 0.49]) {
      for (const z of [-0.3, 0.3]) {
        ellipsoid(item, rubber, x, -0.27, z, 0.17, 0.17, 0.095);
        ellipsoid(item, hub, x, -0.27, z * 1.27, 0.084, 0.084, 0.028);
      }
    }
  } else if (map) {
    mesh(item, capsuleBody, texturedMaterial(map, base));
  } else {
    mesh(item, pillBarrel, base, 0, 0.113);
    mesh(item, pillBarrel, detail, 0, -0.113);
    mesh(item, pillTip, base, 0, 0.227);
    mesh(item, pillTip, detail, 0, -0.227);
  }
  item.scale.setScalar(scale);
  return item;
}

export function sparks(amount) {
  const group = new THREE.Group();
  for (let index = 0; index < amount; index++) ellipsoid(group, star, 0, 0, 0, 0.075, 0.075, 0.075);
  return group;
}
