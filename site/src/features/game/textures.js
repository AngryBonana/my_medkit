import { SRGBColorSpace, TextureLoader } from 'three';
import { textureOptions, textureRefs } from './texture-options.js';

const textureRoot = '/src/assets/game-textures/';
const urls = import.meta.glob('/src/assets/game-textures/**/*.{png,jpg,jpeg,webp}', {
  eager: true,
  import: 'default',
  query: '?url',
});

export async function loadGameTextures(items) {
  const sources = [...new Set(items.flatMap(textureRefs).map((value) => textureOptions(value).src))];
  const loader = new TextureLoader();
  const images = new Map(await Promise.all(sources.map(async (src) => {
    try {
      const texture = await loader.loadAsync(urls[textureRoot + src]);
      texture.colorSpace = SRGBColorSpace;
      return [src, texture];
    } catch (error) {
      console.warn('Не удалось загрузить игровую текстуру:', src, error);
      return [src, null];
    }
  })));
  const views = new Map();

  return (value) => {
    if (!value) return null;
    const { src, crop } = textureOptions(value);
    const image = images.get(src);
    if (!image || !crop) return image;
    const key = JSON.stringify([src, crop]);
    if (!views.has(key)) {
      const [x, y, width, height] = crop;
      const view = image.clone();
      view.repeat.set(width, height);
      view.offset.set(x, 1 - y - height);
      views.set(key, view);
    }
    return views.get(key);
  };
}
