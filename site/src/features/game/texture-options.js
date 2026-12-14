export const boxFaces = ['right', 'left', 'top', 'bottom', 'front', 'back'];

export function textureOptions(value) {
  return typeof value === 'string' ? { src: value } : value;
}

export function textureRefs(item) {
  return item.textures ? Object.values(item.textures) : item.texture ? [item.texture] : [];
}
