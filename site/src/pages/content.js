import heroImage from '../assets/medkit-hero.webp';
import arcadeImage from '../assets/medkit-arcade.webp';
import { icon } from '../components/icons.js';
import { linkButton } from '../components/layout.js';

const cards = [
  { icon: 'list', tone: 'mint', title: 'Всё в одном списке', text: 'Добавляйте лекарства, указывайте даты и находите нужное по названию.' },
  { icon: 'clock', tone: 'peach', title: 'Срок видно сразу', text: 'Цвет подскажет, что в порядке, что скоро закончится и у чего срок уже истёк.' },
  { icon: 'camera', tone: 'lavender', title: 'Упаковка на фото', text: 'Снимите коробку или добавьте фото из галереи, чтобы быстро узнать лекарство.' },
];
const extra = [
  { icon: 'bag', tone: 'peach', title: 'Список покупок', text: 'Соберите позиции, которые нужно докупить, и откройте сайт аптеки из приложения.' },
  { icon: 'cloud', tone: 'lavender', title: 'Синхронизация', text: 'Войдите в аккаунт, чтобы сохранять аптечку в облаке. Изменения без сети отправятся, когда она вернётся.' },
];

const tag = (text) => `<span class="eyebrow"><span></span>${text}</span>`;
const card = (entry) => `<article class="feature-card"><div class="tile-icon ${entry.tone}">${icon(entry.icon, 24)}</div><h3>${entry.title}</h3><p>${entry.text}</p></article>`;

function gamePromo(links) {
  return `<section class="shell section">
    <article class="game-promo">
      <div class="game-promo-copy">
        ${tag('МИНИ-ИГРА')}
        <h2>Капсульный<br>переполох<span>.</span></h2>
        <p>Ловите бонусы, меняйте темп игры и уворачивайтесь от всего, что отнимает жизни. С каждым уровнем предметы сыплются быстрее.</p>
        ${linkButton(links.play, 'Играть', 'game', 'light')}
      </div>
      <img src="${arcadeImage}" alt="Оранжевая игрушечная аптечка прыгает за капсулами" width="1254" height="1254" loading="lazy">
    </article>
  </section>`;
}
export function home(links) {
  return `<section class="shell hero">
    <div class="hero-copy">
      ${tag('ПРИЛОЖЕНИЕ ДЛЯ ANDROID')}
      <h1>Аптечка<br>под <em>рукой<span>.</span></em></h1>
      <p>Все домашние лекарства в одном месте. Добавляйте фото упаковок, следите за сроками годности и собирайте список покупок.</p>
      <div class="actions">
        ${linkButton(links.download, 'Скачать APK', 'download')}
        ${linkButton(links.play, 'Мини-игра', 'game', 'outline')}
      </div>
      <div class="hero-meta">${icon('android', 18)} Тестовая сборка <span></span> Android 7.0+</div>
    </div>
    <div class="hero-art">
      <img src="${heroImage}" alt="Игрушечная аптечка, баночка, коробка, блистер и капсулы" width="1360" height="907" fetchpriority="high">
    </div>
  </section>
  <section class="shell section home-features">
    <div class="section-head">
      <div><h2>Что умеет аптечка</h2><p>Откройте список и сразу увидите, что есть дома.</p></div>
      <a class="text-link" href="${links.features}">Все возможности ${icon('diagonal', 18)}</a>
    </div>
    <div class="feature-grid">${cards.map(card).join('')}</div>
  </section>
  ${gamePromo(links)}`;
}

export function features(links) {
  return `<div class="shell section page">
    <header class="page-head">${tag('ВОЗМОЖНОСТИ')}<h1>Порядок<br>в <em>аптечке<span>.</span></em></h1>
    <p>Храните список лекарств на телефоне. Карточки можно добавлять, редактировать и удалять даже без сети и аккаунта.</p></header>
    <section class="feature-demo" aria-labelledby="demo-title">
      <div><h2 id="demo-title">Цвет подскажет срок</h2><p>Проверьте, как список выглядит с разными фильтрами.</p>
      <ul class="legend"><li><i class="green"></i> В порядке</li><li><i class="amber"></i> Скоро истекает</li><li><i class="red"></i> Срок истёк</li></ul></div>
      <div class="demo-list">
        <h3>Пример аптечки</h3>
        <div class="filters" role="group" aria-label="Статус срока годности">
          <button type="button" data-filter="all" aria-pressed="true">Все</button>
          <button type="button" data-filter="green" aria-pressed="false">В порядке</button>
          <button type="button" data-filter="amber" aria-pressed="false">Скоро</button>
          <button type="button" data-filter="red" aria-pressed="false">Истёк</button>
        </div>
        <ul>
          <li data-status="green"><i class="green"></i><strong>Физраствор</strong><span>В порядке</span></li>
          <li data-status="amber"><i class="amber"></i><strong>Антисептик</strong><span>Скоро истекает</span></li>
          <li data-status="red"><i class="red"></i><strong>Мазь</strong><span>Срок истёк</span></li>
        </ul>
      </div>
    </section>
    <div class="feature-grid detail-grid">${[cards[0], cards[2], ...extra].map(card).join('')}</div>
    <div class="actions">${linkButton(links.download, 'Скачать APK', 'download')}</div>
  </div>`;
}

export function play() {
  return `<div class="shell section page play-page">
    <header class="page-head">${tag('МИНИ-ИГРА НА THREE.JS')}<h1>Капсульный <em>переполох<span>.</span></em></h1>
    <p>Ловите бонусы и продержитесь как можно дольше. Чем выше уровень, тем быстрее и чаще падают предметы.</p>
    <p class="play-disclaimer">Эффекты препаратов в игре условны. Не используйте игру как руководство по применению лекарств.</p></header>
    <section class="arena" aria-label="Капсульный переполох">
      <div class="game-hud" hidden>
        <span>Очки <output data-score>0</output></span>
        <span>Уровень <output data-level>1</output></span>
        <span class="game-lives"><span aria-hidden="true">❤</span><output data-lives aria-label="Жизни"></output></span>
        <button type="button" data-pause aria-label="Поставить игру на паузу">Ⅱ</button>
      </div>
      <div class="game-heat" hidden>
        <span id="game-heat-label">Жар</span>
        <progress max="100" value="0" aria-labelledby="game-heat-label" data-heat></progress>
        <span data-heat-value aria-hidden="true">0%</span>
      </div>
      <div class="game-notices"><span data-pickup hidden></span><span data-effect hidden></span></div>
      <div class="game-field" tabindex="-1" aria-label="Игровое поле" aria-describedby="game-help"></div>
      <div class="game-overlay">
        <div class="game-intro">
          <h2 data-result>Аптечка голодна!</h2>
          <p data-message role="status">Ведите аптечку мышью, пальцем или стрелками. Игра закончится, когда кончатся жизни.</p>
          <button type="button" class="button button--primary" data-start>${icon('game', 20)} Начать игру</button>
        </div>
      </div>
    </section>
    <p class="game-help" id="game-help">Мышь, палец или стрелки — движение. Esc — пауза. <span data-heat-help hidden>При 100% жара теряется жизнь, а шкала обнуляется.</span></p>
    <section class="game-guide" aria-labelledby="guide-title">
      <h2 id="guide-title">Что падает</h2>
      <ul class="game-items" data-game-items></ul>
    </section>
  </div>`;
}

export function download(links) {
  return `<div class="shell section page">
    <section class="download-hero">
      <div class="page-head">${tag('ТЕСТОВАЯ СБОРКА · ANDROID')}<h1>Моя аптечка<br><em>для Android<span>.</span></em></h1>
        <p>Тестовая версия для ознакомления. Скачайте APK и попробуйте собрать домашнюю аптечку на телефоне.</p>
        <div class="actions"><a class="button button--primary" href="./my-medkit.apk" download="my-medkit.apk">${icon('download', 20)} Скачать APK</a></div>
        <div class="hero-meta">${icon('android', 19)} Android 7.0 и новее</div>
        <a class="download-terms-link" href="#demo-terms">Условия использования тестовой версии</a>
      </div>
      <div class="download-art"><img src="${heroImage}" alt="Игрушечная аптечка рядом с упаковками лекарств" width="1360" height="907"></div>
    </section>
    <section class="demo-terms" id="demo-terms" aria-labelledby="demo-terms-title">
      <h2 id="demo-terms-title">Условия использования</h2>
      <p>Сайт, мини-игра и APK предназначены только для демонстрации проекта и тестирования. Материалы сайта не являются публичной офертой.</p>
      <p>Тестовая сборка предоставляется «как есть», без гарантий бесперебойной работы, точности данных или пригодности для конкретной цели. В пределах, допускаемых применимым законодательством, разработчики не несут ответственности за убытки, сбои или потерю данных, связанные с использованием сайта, игры или тестовой сборки.</p>
      <p>«Моя аптечка» предназначена для учёта запасов. Материалы сайта и приложения не являются медицинскими рекомендациями.</p>
    </section>
    <section class="install" aria-labelledby="install-title">
      <h2 id="install-title">Как установить</h2>
      <ol>
        <li><strong>Скачайте файл</strong><p>Откройте эту страницу на Android и нажмите «Скачать APK».</p></li>
        <li><strong>Откройте загрузку</strong><p>Найдите my-medkit.apk в загрузках. Если Android запросит разрешение на установку для браузера или файлового менеджера, подтвердите его.</p></li>
        <li><strong>Добавьте лекарство</strong><p>Запустите приложение, укажите название и даты, добавьте фото упаковки.</p></li>
      </ol>
      <p>Учёт аптечки доступен офлайн. Вход и синхронизация требуют настроенного сервера в сборке.</p>
      <a class="text-link" href="${links.features}">Все возможности ${icon('diagonal', 18)}</a>
    </section>
  </div>`;
}
