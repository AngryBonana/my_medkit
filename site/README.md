# Моя аптечка · сайт

Статический сайт на Vite с отдельными страницами и игрой на Three.js. Корень сайта можно разместить на домене или во вложенной папке. Для сайта достаточно раздачи файлов по HTTP.

## Запуск

Нужен Node.js 20.19+ в ветке 20 или Node.js 22.12+.

```powershell
cd site
npm ci
npm run dev
```

## Сборка для хостинга

Из корня репозитория соберите тестовую Android-версию и затем соберите сайт.

```powershell
./gradlew.bat :app:assembleDebug
cd site
npm ci
npm run build
npm run preview
```

Сайт копирует `app/build/outputs/apk/debug/app-debug.apk` в `dist/download/my-medkit.apk`. Чтобы выбрать другую уже подписанную сборку, перед запуском dev-сервера или сборкой задайте `$env:MEDKIT_APK = 'C:/path/to/my-medkit.apk'`. Стандартная debug-сборка рассчитана на локальную аптечку и сервер эмулятора. Для проверки входа и синхронизации с телефона укажите адрес доступного HTTPS-сервера при сборке APK через `"-PmedkitBackendUrl=https://your-api.example"`.

На хостинг загрузите **содержимое `site/dist/`** целиком. Включите выдачу `index.html` для запросов к директориям и тип `application/vnd.android.package-archive` для `.apk`. URL страниц заканчиваются на `/`. Правила перенаправления для SPA не нужны.

## Структура

- `index.html`, `features/`, `play/`, `download/` — точки входа страниц.
- `src/pages/` — содержимое страниц.
- `src/components/` — общая навигация, кнопки и иконки.
- `src/features/game/` — управление, состояние раунда и модели Three.js.
- `src/assets/`, `src/styles/` — иллюстрации и общие стили.
- `scripts/` — упаковка APK для публикации.
