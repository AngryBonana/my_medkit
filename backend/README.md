# my_medkit — Backend

Серверная часть учебного сервиса для инвентаризации медицинских препаратов (резервное копирование и синхронизация между устройствами).

На текущем этапе реализована базовая серверная основа:
- HTTP-сервер на Go (`net/http`)
- SQLite-база данных (только таблицы пользователей: `users` и `password_reset_tokens`)
- Авторизация и управление доступом: регистрация, вход, получение профиля по JWT и восстановление пароля

## Структура (`backend/`)

- `cmd/server/main.go` — точка входа и запуск HTTP-сервера
- `internal/config/config.go` — конфигурация через переменные окружения
- `internal/database/` — подключение SQLite, миграция схемы и репозиторий пользователей
- `internal/auth/` — хеширование паролей (`bcrypt`), JWT (`HS256`), middleware и HTTP-обработчики

## Переменные окружения

| Переменная | По умолчанию | Описание |
| --- | --- | --- |
| `SERVER_ADDR` | `:8080` | Адрес прослушивания HTTP-сервера |
| `DB_PATH` | `medkit.db` | Путь к файлу SQLite |
| `JWT_SECRET` | `dev-insecure-secret-change-me` | Секрет для подписи JWT |
| `JWT_EXPIRY` | `24h` | Время жизни JWT |
| `RESET_TOKEN_TTL` | `15m` | Время жизни токена сброса пароля |
| `EXPOSE_RESET_TOKEN` | `true` | Возвращать `reset_token` в ответе `/api/auth/forgot-password` (удобно для локального/учебного тестирования без SMTP) |

## API эндпоинты

- `GET /health` — проверка состояния сервера
- `POST /api/auth/register` — регистрация (`{"email": "...", "password": "..."}`)
- `POST /api/auth/login` — вход (`{"email": "...", "password": "..."}`)
- `POST /api/auth/forgot-password` — запрос сброса пароля (`{"email": "..."}`)
- `POST /api/auth/reset-password` — установка нового пароля (`{"token": "...", "new_password": "..."}`)
- `GET /api/auth/me` — профиль текущего пользователя (заголовок `Authorization: Bearer <token>`)

## Запуск и тесты

Из директории `backend/`:

```powershell
go test -v ./...
go run ./cmd/server
```
