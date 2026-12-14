import * as THREE from 'three';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';

const material = (color) => new THREE.MeshStandardMaterial({ color, roughness: 0.47 });
const orange = material(0xff762e);
const caramel = material(0xae3e20);
const ivory = material(0xffedcf);
const ink = material(0x301c19);
const pink = material(0xff877b);
const mint = material(0xa6e966);
const foil = material(0xca91aa);
const cherry = material(0xee5150);
const star = material(0xfaf49f);
const sphere = new THREE.SphereGeometry(1, 16, 12);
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

export function fallingObject(isBlister) {
  const item = new THREE.Group();
  if (isBlister) {
    mesh(item, blisterBase, cherry);
    for (const x of [-0.24, 0, 0.24]) {
      for (const y of [-0.13, 0.13]) ellipsoid(item, foil, x, y, 0.065, 0.085, 0.085, 0.066);
    }
  } else {
    mesh(item, pillBarrel, mint, 0, 0.113);
    mesh(item, pillBarrel, ivory, 0, -0.113);
    mesh(item, pillTip, mint, 0, 0.227);
    mesh(item, pillTip, ivory, 0, -0.227);
    item.rotation.z = Math.PI / 4;
  }
  return item;
}

export function sparks(amount) {
  const group = new THREE.Group();
  for (let index = 0; index < amount; index++) ellipsoid(group, star, 0, 0, 0, 0.075, 0.075, 0.075);
  return group;
}
