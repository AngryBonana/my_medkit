import { icon } from './icons.js';

export function linksFor(page) {
  const base = page === 'home' ? './' : '../';
  return { home: base, features: base + 'features/', play: base + 'play/', download: base + 'download/' };
}

export function linkButton(url, label, symbol, kind = 'primary') {
  return `<a class="button button--${kind}" href="${url}">${icon(symbol, 19)} ${label}</a>`;
}

export function mountLayout(page, links) {
  const brand = `<a class="brand" href="${links.home}"><span class="brand-icon">${icon('cross', 17)}</span>Моя аптечка<span class="brand-dot">.</span></a>`;
  const item = (name, label) => `<a href="${links[name]}"${page === name ? ' aria-current="page"' : ''}>${label}</a>`;

  document.querySelector('#site-header').innerHTML = `
    <div class="shell nav-bar">
      ${brand}
      <nav class="nav-links" aria-label="Основное меню">
        ${item('home', 'Главная')}
        ${item('features', 'Возможности')}
        ${item('play', 'Мини-игра')}
      </nav>
      ${linkButton(links.download, 'Скачать APK', 'download', 'small')}
    </div>`;
  document.querySelector('#site-footer').innerHTML = `
    <div class="shell footer-inner">
      ${brand}
      <span>Домашняя аптечка для Android</span>
      <nav aria-label="Ссылки в подвале">${item('features', 'Возможности')}${item('download', 'Скачать APK')}</nav>
    </div>
    <div class="shell footer-legal">
      <p>Только для демонстрации и тестирования. Материалы сайта не являются публичной офертой.</p>
      <a href="${links.download}#demo-terms">Условия использования</a>
    </div>`;
}
