import './styles/site.css';
import { linksFor, mountLayout } from './components/layout.js';
import { home, features, play, download } from './pages/content.js';

const page = document.body.dataset.page;
const links = linksFor(page);
mountLayout(page, links);
document.querySelector('#main').innerHTML = { home, features, play, download }[page](links);

if (page === 'features') {
  const panel = document.querySelector('.demo-list');
  const filters = panel.querySelectorAll('button[data-filter]');
  for (const button of filters) {
    button.addEventListener('click', () => {
      for (const filter of filters) filter.setAttribute('aria-pressed', String(filter === button));
      for (const row of panel.querySelectorAll('[data-status]')) {
        row.hidden = button.dataset.filter !== 'all' && button.dataset.filter !== row.dataset.status;
      }
    });
  }
}

if (page === 'play') {
  const arena = document.querySelector('.arena');
  import('./features/game/guide.js').then(({ mountGuide }) => mountGuide(document.querySelector('[data-game-items]')));
  arena.querySelector('[data-start]').addEventListener('click', async function loadGame(event) {
    const start = event.currentTarget;
    start.disabled = true;
    start.textContent = 'Загрузка игры…';
    try {
      const { mountGame } = await import('./features/game/game.js');
      await mountGame(arena);
      start.removeEventListener('click', loadGame);
    } catch (error) {
      console.error(error);
      start.textContent = 'Повторить';
      start.disabled = false;
      arena.querySelector('[data-message]').textContent = 'Для запуска игры нужен WebGL 2. Проверьте настройки браузера.';
    }
  });
}
