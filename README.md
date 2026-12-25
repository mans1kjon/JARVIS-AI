# JARVIS AI

Персональный голосовой ассистент для Android и Windows с русским интерфейсом.

## Состояние проекта

- Android: Kotlin, Jetpack Compose, интерфейс JARVIS, голосовой ввод по кнопке, русская озвучка, локальные команды, история чата.
- Windows: .NET 8 WinForms, голосовой ввод/вывод (при наличии русских речевых компонентов Windows), локальные команды, история.
- Сервер: Node.js 20+ gateway, bearer-аутентификация клиента, ограничение частоты запросов, поддержка Gemini API и OpenAI-compatible провайдеров.
- Android version: 1.3.0 (versionCode 3), minimum Android 8.0 (API 26), target SDK 35.

## Скачать сборки

После успешного GitHub Actions запуска:
1. Открой вкладку **Actions** в репозитории.
2. Выбери успешный запуск workflow **Build JARVIS AI**.
3. Внизу страницы скачай артефакт **JARVIS-AI-APK** или **JARVIS-AI-Windows-x64**.

APK из CI — debug APK. Windows-пакет — self-contained x64 приложение. Эти сборки пока не подписаны коммерческим сертификатом и не являются установщиком Windows.

Для релизной сборки создай тег вида `v1.3.0`. Workflow `.github/workflows/release.yml` соберёт Android release APK (unsigned), Windows x64 single-file EXE и приложит архивы к GitHub Release.

## Сборка локально

Android:
```bash
gradle assembleDebug
```

Windows:
```powershell
dotnet publish windows/JARVIS-AI/JARVIS-AI.csproj -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true -o publish/windows
```

## Подключение Gemini AI

Свободный ИИ-диалог требует развернутого сервера и ключа Google AI Studio. Сервер по умолчанию настроен на нативный Gemini REST API `generateContent`; ключ передаётся Google в заголовке `x-goog-api-key`, а не как Bearer-токен.

Разверни папку `server/` на Node.js 20+ хостинге. В настройках хостинга задай секретные переменные:

- `JARVIS_ACCESS_TOKEN` — длинный случайный секрет для авторизации приложения.
- `AI_API_KEY` — новый ключ Gemini из Google AI Studio. Вставляй его только в поле секретов хостинга.
- `AI_PROVIDER=gemini`
- `AI_MODEL=gemini-3.8-flash`
- `PORT` — только если хостинг требует задать порт.

Хостинг должен предоставлять HTTPS снаружи (например, через TLS reverse proxy). Сам Node.js процесс слушает HTTP внутри контейнера. В Android и Windows укажи HTTPS-адрес сервера с путём `/api/chat` и значение `JARVIS_ACCESS_TOKEN`. Не добавляй Gemini-ключ в приложение, репозиторий или переписку.

Для другого OpenAI-compatible API можно задать `AI_PROVIDER=openai-compatible`, `AI_BASE_URL` и `AI_MODEL`.

Проверка состояния: `GET /health`.

## Голос и приватность

- Android сейчас использует системное распознавание речи по нажатию кнопки. Постоянное прослушивание ключевой фразы «Джарвис» не включено.
- Фоновое прослушивание требует отдельного foreground service, постоянного уведомления, явного согласия пользователя, управления батареей и тестирования на реальном устройстве. Оно не должно запускаться скрытно.
- Windows распознаёт речь через системный пакет `ru-RU`; если он не установлен, голосовой ввод недоступен.
- Управление устройствами ограничено обычными разрешёнными действиями ОС; скрытый доступ не реализован.

## Подпись и тестирование

- CI debug APK не подписан release-ключом.
- Release APK из tag workflow будет unsigned, пока владелец не добавит собственный keystore и пароли как GitHub Actions secrets.
- Windows EXE не подписан Authenticode-сертификатом.
- Сборка CI подтверждает компиляцию, но не заменяет установку и проверку на реальном Redmi 12/Windows ПК.
- До развёртывания сервера приложение работает с локальными командами и историей.

## Безопасность

Не публикуй API-ключи, access tokens, keystore-файлы или пароли в репозитории. Используй секреты хостинга и GitHub Actions Secrets. Не устанавливай APK из неизвестных источников.
