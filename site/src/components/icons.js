const paths = {
  cross: '<path d="M9 3h6v6h6v6h-6v6H9v-6H3V9h6z"/>',
  download: '<path d="M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4"/>',
  arrow: '<path d="M4 12h15m-6-6 6 6-6 6"/>',
  diagonal: '<path d="M6 18 18 6M8 6h10v10"/>',
  game: '<path d="M7.5 7h9a4 4 0 0 1 4 3.5l.8 4.5a2.5 2.5 0 0 1-4.1 2.2l-2.1-1.7H9l-2.1 1.7A2.5 2.5 0 0 1 2.8 15l.8-4.5a4 4 0 0 1 3.9-3.5ZM8 10v4m-2-2h4m6 0h.01m2.5-2h.01"/>',
  clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7v5l3 2"/>',
  camera: '<path d="M3 7h4l2-3h6l2 3h4v13H3z"/><circle cx="12" cy="13" r="3"/>',
  list: '<rect x="5" y="3" width="14" height="18" rx="2"/><path d="M9 8h6m-6 4h6m-6 4h3"/>',
  bag: '<rect x="4" y="7" width="16" height="14" rx="2"/><path d="M8 9V6a4 4 0 0 1 8 0v3"/>',
  cloud: '<path d="M7 18a5 5 0 0 1-.7-10 6 6 0 0 1 11.4 1A4.5 4.5 0 0 1 18 18M10 15l2 2 4-4"/>',
  android: '<path d="m6 9-2-3m14 3 2-3M3 18h18a9 9 0 0 0-18 0Zm5-4h.01m8 0h.01"/>',
};

export function icon(name, size = 22) {
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name]}</svg>`;
}
