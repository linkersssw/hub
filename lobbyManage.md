# План русификации Hub plugin

Дата: 2026-04-28

Цель: привести все тексты, которые видит игрок или админ Hub plugin, к русскому языку. Технические ключи, id, permissions, server ids, enum-значения, MiniMessage-теги и placeholders не переводить.

Не переводить:

- YAML keys: `schema-version`, `server-status`, `lobby-distribution`, `items`, `actions` и т.д.
- id и target-значения: `server_selector`, `tnt_run`, `lobby-tntrun`, `tntrun`, `hub:connect`, `hub:status`.
- enum/action/material values: `MAIN_HUB`, `MODE_LOBBY`, `OPEN_MENU`, `PROXY_CONNECT`, `NETHER_STAR`, `ADVENTURE`, `BLOCK`.
- команды и permissions: `/hubcore`, `/hub`, `/sethub`, `hub.admin`.
- MiniMessage и placeholders: `<gray>`, `<yellow>`, `<prefix>`, `<server>`, `<player>`, `<server_status>`.

## Фаза 0. Инвентаризация и backup

Статус: выполнено 2026-04-28.

Backup runtime-конфигов:

```text
E:\production_plugins\build_artifacts\hub_rus_phase0_backup_20260428_225857
```

В backup сохранены:

- `hub-main`: `config.yml`, `data.yml`, `items.yml`, `messages.yml`, `menus\server_selector.yml`
- `lobby-tntrun`: `config.yml`, `data.yml`, `items.yml`, `messages.yml`, `menus\server_selector.yml`

Найденные реальные остатки английского visible text:

- `hub\hub-paper\src\main\resources\messages.yml`: `proxy.already-connected`, `lobby.unavailable`
- `hub\hub-paper\src\main\resources\menus\server_selector.yml`: `title`, `Status:`, `Click to join`
- `E:\server\hub\plugins\Hub\messages.yml`: `proxy.already-connected`, `lobby.unavailable`
- `E:\server\hub\plugins\Hub\menus\server_selector.yml`: `title`, `Status:`, `Click to join`
- `E:\server\lobby-tntrun\plugins\Hub\messages.yml`: `proxy.already-connected`, `lobby.unavailable`
- `E:\server\lobby-tntrun\plugins\Hub\menus\server_selector.yml`: `title`, `Status:`, `Click to join`
- `hub\hub-paper\src\main\java\com\yourserver\hub\proxy\ServerStatusFormatter.java`: `Online`, `Offline`, `Unavailable`, `Checking...`
- `hub\hub-paper\src\main\java\com\yourserver\hub\command\HubCoreCommand.java`: `Usage:` и несколько admin/debug сообщений

Примечание: `rg` также находит технические совпадения вроде `isOnline`, `OfflinePlayer`, enum `OFFLINE`; их не считать текстами для перевода.

Что сделать:

- Перед правками проверить остатки английского:

```powershell
rg -n "Server Selector|Click to join|Status:|Lobby is temporarily|You are already|Online|Offline|Unavailable|Checking|Usage:" hub\hub-paper\src\main hub\hub-paper\src\test
```

- Перед деплоем сохранить runtime-конфиги, потому что уже созданные файлы в `plugins\Hub` не перезаписываются из jar автоматически.

Где:

- source defaults: `E:\production_plugins\hub\hub-paper\src\main\resources`
- runtime hub-main: `E:\server\hub\plugins\Hub`
- runtime lobby: `E:\server\lobby-tntrun\plugins\Hub`

## Фаза 1. Source YAML defaults

Статус: выполнено 2026-04-28.

Изменены source defaults:

- `hub\hub-paper\src\main\resources\messages.yml`
- `hub\hub-paper\src\main\resources\menus\server_selector.yml`
- `hub\hub-paper\src\main\resources\config.yml`
- `hub\hub-paper\src\main\resources\data.yml`

Проверка после правок:

```powershell
rg -n "Server Selector|Click to join|Status:|Lobby is temporarily|You are already|Runtime data\. Use|Use /sethub" hub\hub-paper\src\main\resources
```

Результат: совпадений нет. Оставшиеся `Online`, `Offline`, `Unavailable`, `Checking...`, `Usage:` находятся в Java/tests и относятся к фазе 2.

Эта фаза закрывает тексты, которые берутся из конфигов и меню.

### `hub\hub-paper\src\main\resources\messages.yml`

Поменять оставшиеся английские player-facing сообщения:

```yaml
proxy:
  already-connected: "<prefix> <gray>Вы уже на сервере <yellow><server></yellow>."

lobby:
  unavailable: "<prefix> <red>Лобби временно недоступно. Возвращаем вас в хаб."
```

Проверить, что все остальные значения в `general`, `hubcore`, `spawn`, `proxy`, `protection`, `visibility`, `lobby` уже на русском и что placeholders сохранены без изменений.

### `hub\hub-paper\src\main\resources\menus\server_selector.yml`

Поменять заголовок и lore:

```yaml
title: "<dark_gray>Выбор сервера"

items:
  tnt_run:
    item:
      name: "<red><bold>TNT Run"
      lore:
        - "<gray>Лобби TNT Run"
        - "<gray>Статус: <server_status_color><server_status>"
        - "<yellow>Нажмите, чтобы войти"
```

`TNT Run` можно оставить как название режима/бренд, но описание вокруг него должно быть русским.

### `hub\hub-paper\src\main\resources\items.yml`

Сейчас файл уже на русском. Только проверить формулировки:

- `Выбор сервера`
- `Выберите игровой режим`
- `Игроки видимы`
- `ПКМ, чтобы скрыть игроков`
- `Игроки скрыты`
- `ПКМ, чтобы показать игроков`

### `hub\hub-paper\src\main\resources\config.yml`

Поменять комментарии, которые еще на украинском, на русский. Игровые join-сообщения уже русские, но их стоит вычитать на стиль:

- `Добро пожаловать, <player>.`
- `Выберите режим`
- `Используйте предмет выбора, чтобы выбрать сервер`

Технические значения вроде `least-players`, `MAIN_HUB`, `MODE_LOBBY`, `tntrun-lobby-1` не переводить.

### `hub\hub-paper\src\main\resources\data.yml`

Поменять только комментарии:

```yaml
# Runtime data. Use /sethub in-game...
```

на русский вариант. Данные `spawns` не трогать.

### `hub\hub-paper\src\main\resources\plugin.yml`

Файл уже на русском. Проверить только `description` команд, не менять `name`, `main`, `usage`.

## Фаза 2. Java hardcoded тексты

Статус: выполнено 2026-04-28.

Реализовано за один проход:

- command/admin chat output вынесен в `hub\hub-paper\src\main\resources\messages.yml`;
- добавлены новые `MessageKey` для `/hubcore lobbyworld`, `/hubcore status`, `/hubcore debug lobby`, `lobby-assignment`, `server-status-labels`, `values`;
- добавлены placeholder-константы в `MessagePlaceholders.java`;
- `HubCoreCommand.java` больше не собирает видимые chat-фразы через `sendConfigured`;
- `LobbyDebugDiagnostics.java` теперь отправляет template messages через `MessageKey`;
- `JoinService.java` отправляет admin assignment feedback через `MessageKey`, а не готовые строки;
- `ServerStatusFormatter.java` берет labels `Онлайн/Оффлайн/Недоступен/Проверка...` из `MessageRegistry`;
- `HubCoreMessenger.sendConfigured(...)` убран из command messenger интерфейса как больше не нужный;
- обновлены тесты `HubCoreCommandLobbyDebugTest`, `JoinServiceLobbyDistributionTest`, `ServerStatusFormatterTest`.

Проверки:

```powershell
mvn -f hub\pom.xml -pl hub-paper test
mvn -f hub\pom.xml -pl hub-paper package
```

Результат: `BUILD SUCCESS`, 147 тестов прошли, jar собран:

```text
E:\production_plugins\hub\hub-paper\target\hub-paper-0.1.1-SNAPSHOT.jar
```

Контрольный поиск по старым hardcoded chat-фразам в `src\main\java` совпадений не дал:

```powershell
rg -n "Assigned to|Reason:|Teleport:|Redirected to|Lobby Distribution Debug|Hub Status Debug|Usage: /hubcore" hub\hub-paper\src\main\java
rg -n "Lobby world <|Teleporting to lobby world|Teleported to lobby world|No lobby world available|Spawn invalid for|Assignment failed" hub\hub-paper\src\main\java
rg -n "Online|Offline|Unavailable|Checking" hub\hub-paper\src\main\java\com\yourserver\hub\proxy\ServerStatusFormatter.java
```

Да, лучше не просто переводить literals в Java, а вынести chat/admin output в `messages.yml`. Тогда Java остается только с логикой, `MessageKey` и placeholders.

Рекомендуемый подход:

1. Добавить новые ключи в `hub\hub-paper\src\main\resources\messages.yml`.
2. Добавить им enum entries в `hub\hub-paper\src\main\java\com\yourserver\hub\message\MessageKey.java`.
3. При необходимости добавить placeholder-константы в `MessagePlaceholders.java`: `action`, `world_name`, `state`, `reason`, `status_color`, `interval`, `timeout`, `updated_at`, `server_ids`, `selected`, `live`, `capacity`.
4. В `HubCoreCommand.java` и `LobbyDebugDiagnostics.java` заменить `messenger.sendConfigured(sender, "...")` на `messenger.send(sender, MessageKey.X, Map.of(...))`.
5. В `JoinService.java` для admin assignment feedback брать шаблоны из `messages.yml`; префикс `[LobbyDebug]` тоже лучше вынести в `messages.yml`, а не держать в `ASSIGNMENT_FEEDBACK_PREFIX`.
6. Оставить в Java только технические значения и форматирование списков/чисел, но не готовые фразы для чата.

Предложенная структура `messages.yml`:

```yaml
hubcore:
  usage:
    debug-lobby: "<red>Использование: /hubcore debug lobby"
    lobbyworld-load: "<red>Использование: /hubcore lobbyworld load <world_name>"
    lobbyworld-drain: "<red>Использование: /hubcore lobbyworld drain <world_name>"
    lobbyworld-tp: "<red>Использование: /hubcore lobbyworld tp <world_name>"
    lobbyworld-root: "<red>Использование: /hubcore lobbyworld <status|load|drain|tp>"

  lobbyworld:
    create-removed: "<red>/hubcore lobbyworld create удалена. Подготовьте lobby worlds перед запуском сервера."
    not-registered: "<red>Лобби-мир <yellow><world_name></yellow> не зарегистрирован."
    not-loaded: "<red>Лобби-мир <yellow><world_name></yellow> не загружен: <yellow><state></yellow>."
    teleport-target-error: "<red>Не удалось определить точку телепортации для <yellow><world_name></yellow>. Проверьте консоль."
    no-teleport-target: "<red>У лобби-мира <yellow><world_name></yellow> нет рабочей точки телепортации."
    teleport-start: "<gray>Телепортируем в лобби-мир <yellow><world_name></yellow>..."
    teleport-start-failed: "<red>Не удалось начать телепорт в лобби-мир <yellow><world_name></yellow>. Проверьте консоль."
    teleport-failed: "<red>Телепорт в лобби-мир <yellow><world_name></yellow> не удался. Проверьте консоль."
    teleport-success: "<green>Вы телепортированы в лобби-мир <yellow><world_name></yellow>."
    teleport-not-completed: "<red>Телепорт в лобби-мир <yellow><world_name></yellow> не был завершен."
    operation-result: "<status_color>Операция <action> для лобби-мира <yellow><world_name></yellow>: <status> <dark_gray>(состояние <white><state></white>, причина <white><reason></white>)"

  status-debug:
    header: "<dark_gray>----- <aqua><bold>Диагностика статуса Hub</bold></aqua> <dark_gray>-----"
    proxy-mode: "<gray>Режим прокси: <white><mode></white> <dark_gray>(адаптер <adapter>)"
    channels: "<gray>Каналы: подключение <white><connect_channel></white><dark_gray>,</dark_gray> статус <white><status_channel></white>"
    polling: "<gray>Опрос статуса: <status> <dark_gray>(интервал <interval>с, таймаут <timeout>мс, stale <stale_seconds>с)"
    last-update: "<gray>Последнее успешное обновление статуса: <white><updated_at>"
    pending: "<gray>Ожидающие запросы: статус <white><status_pending></white><dark_gray>,</dark_gray> подключение <white><connect_pending></white>"
    server-ids: "<gray>Server ids из меню: <white><server_ids>"
    server-line: "<gray>- <yellow><server></yellow><gray>: <status_color><status></status_color_name> <dark_gray>(игроки <players>/<max_players>, обновлено <updated_at><extra>)"
    last-decode-error: "<gray>Последняя ошибка декодирования: <white><message>"
    last-timeout: "<gray>Последний таймаут: <white><message>"

  lobby-debug:
    header: "<dark_gray>----- <aqua><bold>Диагностика распределения лобби</bold></aqua> <dark_gray>-----"
    server: "<gray>Сервер: роль <white><role></white><dark_gray>,</dark_gray> mode-id <white><mode_id></white>"
    distribution: "<gray>Распределение: <status> <dark_gray>(стратегия <white><strategy></white><dark_gray>,</dark_gray> по умолчанию <white><default_world></white>)"
    registry: "<gray>Реестр: кандидаты <white><count></white><dark_gray>,</dark_gray> состояния <white><states></white>"
    reload: "<gray>Перезагрузка: последняя <white><last></white><dark_gray>,</dark_gray> успешно <white><successes></white><dark_gray>,</dark_gray> ошибок <white><failures></white>"
    worlds-empty: "<gray>Миры: <white>нет</white>"
    worlds-header: "<gray>Миры:"
    world-line: "<gray>- <yellow><world_name></yellow><gray>: состояние <white><state></white><dark_gray>,</dark_gray> игроки snapshot/live <white><players>/<live_players>/<capacity></white><dark_gray>,</dark_gray> мягкий лимит <white><soft_capacity></white><dark_gray>,</dark_gray> принимает <white><accepting></white><dark_gray>,</dark_gray> spawn-id <white><spawn_id></white><dark_gray>,</dark_gray> доступен <white><available></white><dark_gray>,</dark_gray> причина <white><reason></white><dark_gray>,</dark_gray> спавн мира <white><per_world_spawn></white><dark_gray>,</dark_gray> источник спавна <white><spawn_source></white>"
    assignment-empty: "<gray>Назначение: последнее <white>нет</white>"
    assignment: "<gray>Назначение: последнее <white><status></white><dark_gray>,</dark_gray> игрок <white><player></white><dark_gray>,</dark_gray> мир <white><world_name></white><dark_gray>,</dark_gray> выбран <white><selected></white><dark_gray>,</dark_gray> онлайн <white><live_players></white><dark_gray>,</dark_gray> причина <white><reason></white><dark_gray>,</dark_gray> время <white><time></white>"
    assignment-candidates: "<gray>Кандидаты назначения: <white><candidates></white>"

lobby-assignment:
  prefix: "<dark_gray>[LobbyDebug]</dark_gray> "
  assigned: "<green>Назначен в <yellow><world_name></yellow>.</green>"
  reason: "<gray>Причина: <white><reason></white></gray>"
  teleport-success: "<gray>Телепорт: <green>успешно</green></gray>"
  teleport-status: "<gray>Телепорт: <red><status></red></gray>"
  no-world: "<red>Нет доступного лобби-мира: <reason></red>"
  spawn-invalid: "<red>Некорректный спавн для <world_name>: <reason></red>"
  failed-world: "<red>Назначение в <world_name> не удалось: <reason></red>"
  failed: "<red>Назначение не удалось: <reason></red>"

values:
  enabled: "<green>включено</green>"
  disabled: "<red>выключено</red>"
  none: "нет"
  never: "никогда"
  empty: "пусто"
  yes: "да"
  no: "нет"
  unknown: "неизвестно"
  not-applicable: "н/д"
```

Примечания к реализации:

- `MessageService` уже умеет подставлять любые `<placeholder>` из `Map<String, String>`, поэтому новый механизм не нужен.
- Для `HubCoreMessenger` можно оставить текущие методы `send(MessageKey, Map<...>)`; их достаточно.
- Для optional status values лучше сделать helper `rawValue(MessageKey)`/`messenger.raw(...)`, чтобы `enabled/disabled/none/never` тоже брались из `messages.yml`.
- Для `formatServerStatus(...)` и `formatCandidate(...)` лучше использовать template-ключи `server-line` и `world-line`, а не собирать видимый текст через `StringBuilder`.
- Если `messages.yml` валидируется по всем `MessageKey`, после добавления enum entries надо сразу добавить эти keys в default `messages.yml`, иначе reload будет падать с ошибкой валидации.

Конкретно по hardcoded command-текстам: сами command literals не переводить, переводить только вывод команд игроку/админу.

Не русифицировать названия команд и аргументов, потому что это API команд и tab-complete:

- `/hubcore`
- `/hubcore info`
- `/hubcore reload`
- `/hubcore debug lobby`
- `/hubcore lobby-debug`
- `/hubcore status`
- `/hubcore lobbyworld status`
- `/hubcore lobbyworld load <world-name>`
- `/hubcore lobbyworld drain <world-name>`
- `/hubcore lobbyworld tp <world-name>`
- `/hub`
- `/sethub`
- `/sethub global`
- `/sethub world <name>`

Русифицировать нужно hardcoded вывод этих команд:

### `/hubcore debug lobby`

Файл:

```text
hub\hub-paper\src\main\java\com\yourserver\hub\command\LobbyDebugDiagnostics.java
```

Заменить labels:

- `Lobby Distribution Debug` -> `Диагностика распределения лобби`
- `Server: role` -> `Сервер: роль`
- `mode-id` можно оставить как config-key или написать `mode-id`
- `Distribution:` -> `Распределение:`
- `strategy` -> `стратегия`
- `default` -> `по умолчанию`
- `Registry:` -> `Реестр:`
- `candidates` -> `кандидаты`
- `states` -> `состояния`
- `Reload: last` -> `Перезагрузка: последняя`
- `success` -> `успешно`
- `failure` -> `ошибок`
- `Worlds:` -> `Миры:`
- `Assignment: last` -> `Назначение: последнее`
- `player` -> `игрок`
- `world` -> `мир`
- `selected` -> `выбран`
- `live` -> `онлайн`
- `reason` -> `причина`
- `at` -> `время`
- `Assignment candidates:` -> `Кандидаты назначения:`

Заменить значения/причины:

- `enabled` -> `включено`
- `disabled` -> `выключено`
- `none` -> `нет`
- `never` -> `никогда`
- `yes` -> `да`
- `no` -> `нет`
- `<empty>` -> `<пусто>` или `пусто`
- `missing` -> `не найден`
- `folder missing` -> `папка отсутствует`
- `not loaded` -> `не загружен`
- `load failed` -> `ошибка загрузки`
- `spawn invalid` -> `спавн некорректен`
- `failed` -> `ошибка`
- `draining` -> `закрывается`
- `world not loaded` -> `мир не загружен`
- `not accepting` -> `не принимает игроков`
- `full` -> `заполнен`
- `ready` -> `готов`
- `n/a` -> `н/д`

В строке мира заменить labels:

- `state` -> `состояние`
- `players snapshot/live` -> `игроки snapshot/live` или `игроки снимок/онлайн`
- `soft` -> `мягкий лимит`
- `accepting` -> `принимает`
- `available` -> `доступен`
- `per-world-spawn` -> `спавн мира`
- `spawn-source` -> `источник спавна`

### `/hubcore lobbyworld ...`

Файл:

```text
hub\hub-paper\src\main\java\com\yourserver\hub\command\HubCoreCommand.java
```

Заменить usage/error/output строки:

- `Usage: /hubcore debug lobby` -> `Использование: /hubcore debug lobby`
- `/hubcore lobbyworld create was removed. Prepare lobby worlds before server startup.` -> `/hubcore lobbyworld create удалена. Подготовьте lobby worlds перед запуском сервера.`
- `Usage: /hubcore lobbyworld load <world-name>` -> `Использование: /hubcore lobbyworld load <world-name>`
- `Usage: /hubcore lobbyworld drain <world-name>` -> `Использование: /hubcore lobbyworld drain <world-name>`
- `Usage: /hubcore lobbyworld tp <world-name>` -> `Использование: /hubcore lobbyworld tp <world-name>`
- `Usage: /hubcore lobbyworld <status|load|drain|tp>` -> `Использование: /hubcore lobbyworld <status|load|drain|tp>`
- `Lobby world <world> is not registered.` -> `Лобби-мир <world> не зарегистрирован.`
- `Lobby world <world> is not loaded: <state>.` -> `Лобби-мир <world> не загружен: <state>.`
- `Could not resolve teleport target for <world>. Check console.` -> `Не удалось определить точку телепортации для <world>. Проверьте консоль.`
- `Lobby world <world> has no usable teleport target.` -> `У лобби-мира <world> нет рабочей точки телепортации.`
- `Teleporting to lobby world <world>...` -> `Телепортируем в лобби-мир <world>...`
- `Teleport to lobby world <world> could not be started. Check console.` -> `Не удалось начать телепорт в лобби-мир <world>. Проверьте консоль.`
- `Teleport to lobby world <world> failed. Check console.` -> `Телепорт в лобби-мир <world> не удался. Проверьте консоль.`
- `Teleported to lobby world <world>.` -> `Вы телепортированы в лобби-мир <world>.`
- `Teleport to lobby world <world> was not completed.` -> `Телепорт в лобби-мир <world> не был завершен.`
- `Lobby world load/drain ... for <world> (state ..., reason ...)` -> `Операция load/drain для лобби-мира <world>: ... (состояние ..., причина ...)`
- `unknown` -> `неизвестно`

Названия action `load`, `drain`, `tp` внутри команды оставить английскими. Можно русифицировать только текст вокруг них.

### `/hubcore status`

Файл:

```text
hub\hub-paper\src\main\java\com\yourserver\hub\command\HubCoreCommand.java
```

Заменить debug labels:

- `Hub Status Debug` -> `Диагностика статуса Hub`
- `Proxy mode` -> `Режим прокси`
- `adapter` -> `адаптер`
- `Channels: connect ..., status ...` -> `Каналы: подключение ..., статус ...`
- `Status polling` -> `Опрос статуса`
- `interval` -> `интервал`
- `timeout` -> `таймаут`
- `stale` -> `устарел`
- `Last successful status update` -> `Последнее успешное обновление статуса`
- `Pending requests: status ..., connect ...` -> `Ожидающие запросы: статус ..., подключение ...`
- `Menu server ids` -> `Server ids из меню`
- `Last decode error` -> `Последняя ошибка декодирования`
- `Last timeout` -> `Последний таймаут`
- `players` -> `игроки`
- `updated` -> `обновлено`
- `message` -> `сообщение`
- `none` -> `нет`
- `never` -> `никогда`
- `enabled` -> `включено`
- `disabled` -> `выключено`

### Admin assignment feedback при входе в mode lobby

Файл:

```text
hub\hub-paper\src\main\java\com\yourserver\hub\join\JoinService.java
```

Заменить admin-only сообщения:

- `Assigned to <world>.` -> `Назначен в <world>.`
- `Reason:` -> `Причина:`
- `Teleport: success` -> `Телепорт: успешно`
- `Teleport: <status>` -> `Телепорт: <status>`
- `No lobby world available: ...` -> `Нет доступного лобби-мира: ...`
- `Spawn invalid for <world>: ...` -> `Некорректный спавн для <world>: ...`
- `Assignment failed for <world>: ...` -> `Назначение в <world> не удалось: ...`
- `Assignment failed: ...` -> `Назначение не удалось: ...`
- `all full` -> `все заполнены`
- `no ready candidates` -> `нет готовых кандидатов`
- `<empty>` -> `<пусто>` или `пусто`

### Что НЕ относится к hardcoded command-текстам

- `HubCommand.java`: `/hub` использует `messages.yml`, русифицировать hardcode нечего.
- `SetHubCommand.java`: `/sethub` использует `messages.yml`; hardcoded `global` и `world` являются аргументами команды, их не переводить.
- `HubCoreSubcommand.java`: `info`, `debug`, `lobbyworld`, `lobby-debug`, `reload`, `status` не переводить.
- Логи `getLogger().warning/info/severe` можно оставить до отдельной фазы логов.
- Enum/status values вроде `SUCCESS`, `LOADED`, `MODE_LOBBY`, `OFFLINE` можно оставить техническими, если они нужны для диагностики и тестов.

После русификации command hardcode обновить тесты:

- `hub\hub-paper\src\test\java\com\yourserver\hub\command\HubCoreCommandLobbyDebugTest.java`
- `hub\hub-paper\src\test\java\com\yourserver\hub\join\JoinServiceLobbyDistributionTest.java`

Эта фаза нужна, потому что часть admin/debug сообщений сейчас зашита прямо в Java и не берется из `messages.yml`.

### `hub\hub-paper\src\main\java\com\yourserver\hub\proxy\ServerStatusFormatter.java`

Поменять статусы меню:

- `Online` -> `Онлайн`
- `Offline` -> `Оффлайн`
- `Unavailable` -> `Недоступен`
- `Checking...` -> `Проверка...`

После этого обновить тест `hub\hub-paper\src\test\java\com\yourserver\hub\proxy\ServerStatusFormatterTest.java`.

### `hub\hub-paper\src\main\java\com\yourserver\hub\command\HubCoreCommand.java`

Поменять admin-facing строки в `sendConfigured`:

- usage-сообщения: `Usage: ...` -> `Использование: ...`
- `Lobby world ... is not registered/loaded` -> русские сообщения
- teleport feedback: `Teleporting`, `Teleported`, `failed`, `was not completed`
- `/hubcore status` debug labels: `Hub Status Debug`, `Proxy mode`, `Channels`, `Status polling`, `Last successful status update`, `Pending requests`, `Menu server ids`, `Last decode error`, `Last timeout`
- helper values: `enabled`, `disabled`, `none`, `never`, `stale`, `players`, `updated`, `message`

Лучший вариант: вынести часто повторяющиеся строки в `messages.yml` + `MessageKey`. Быстрый вариант: перевести literals прямо в этом классе.

### `hub\hub-paper\src\main\java\com\yourserver\hub\command\LobbyDebugDiagnostics.java`

Поменять debug-экран `/hubcore debug lobby`:

- `Lobby Distribution Debug`
- `Server`, `Distribution`, `strategy`, `default`
- `Registry`, `candidates`, `states`
- `Reload`, `Worlds`, `Assignment`, `Assignment candidates`
- `state`, `players snapshot/live`, `soft`, `accepting`, `available`, `reason`, `per-world-spawn`, `spawn-source`
- значения `enabled`, `disabled`, `none`, `never`, `yes`, `no`, `<empty>`, `ready`, `full`, `not loaded`, `not accepting`, `folder missing`, `spawn invalid`

После правки обновить `HubCoreCommandLobbyDebugTest.java`.

### `hub\hub-paper\src\main\java\com\yourserver\hub\join\JoinService.java`

Поменять admin-only assignment feedback:

- `Assigned to ...`
- `No lobby world available: ...`
- `least live players`, `all full`, `no ready candidates`
- `<unknown>`, `<none>`

После правки обновить `JoinServiceLobbyDistributionTest.java`.

### Validation/admin errors

Если нужна полная русификация админских ошибок `/hubcore reload`, перевести сообщения в:

- `hub\hub-paper\src\main\java\com\yourserver\hub\config\ConfigService.java`
- `hub\hub-paper\src\main\java\com\yourserver\hub\config\ConfigValidator.java`
- `hub\hub-paper\src\main\java\com\yourserver\hub\action\ActionValueReader.java`

Сразу обновить тесты:

- `TypedConfigEnumParsingTest.java`
- `LobbyConfigValidationTest.java`
- `ConfigServiceReloadStateTest.java`

Логи `getLogger().info/warning/severe` можно оставить английскими до отдельной фазы, если они нужны только разработчику/консоли.

## Фаза 3. Runtime configs

Статус: выполнено 2026-04-28.

Перед обновлением сделан backup:

```text
E:\production_plugins\build_artifacts\hub_rus_deploy_backup_20260428_233355
```

Обновлено на сервере:

- `E:\server\hub\plugins\hub-paper-0.1.1-SNAPSHOT.jar`
- `E:\server\lobby-tntrun\plugins\Hub.jar`
- `E:\server\hub\plugins\Hub\messages.yml`
- `E:\server\lobby-tntrun\plugins\Hub\messages.yml`
- `E:\server\hub\plugins\Hub\items.yml`
- `E:\server\lobby-tntrun\plugins\Hub\items.yml`
- `E:\server\hub\plugins\Hub\menus\server_selector.yml`
- `E:\server\lobby-tntrun\plugins\Hub\menus\server_selector.yml`
- `E:\server\hub\plugins\Hub\config.yml`
- `E:\server\lobby-tntrun\plugins\Hub\config.yml`
- `E:\server\hub\plugins\Hub\data.yml`
- `E:\server\lobby-tntrun\plugins\Hub\data.yml`

Важно: `config.yml` обновлялся точечно, без затирания server-specific значений:

- `hub-main`: `server.role: MAIN_HUB`, `lobby-distribution.enabled: false`
- `lobby-tntrun`: `server.role: MODE_LOBBY`, `server.mode-id: tntrun`, `lobby-distribution.enabled: true`, worlds `tntrun-lobby-1/2`

Проверки:

- SHA256 source jar совпадает с обоими server jar.
- Активные runtime YAML больше не содержат старые строки `Server Selector`, `Click to join`, `Status:`, `Lobby is temporarily`, `You are already`, `Usage: /hubcore`, `Hub Status Debug`, `Lobby Distribution Debug`.
- Старые украинские комментарии в активных `config.yml` заменены на русские.
- Внутренние старые файлы `plugins\Hub\backups\...` не трогались.

После source-правок обязательно обновить уже развернутые конфиги:

- `E:\server\hub\plugins\Hub\messages.yml`
- `E:\server\hub\plugins\Hub\items.yml`
- `E:\server\hub\plugins\Hub\menus\server_selector.yml`
- `E:\server\hub\plugins\Hub\config.yml`
- `E:\server\lobby-tntrun\plugins\Hub\messages.yml`
- `E:\server\lobby-tntrun\plugins\Hub\items.yml`
- `E:\server\lobby-tntrun\plugins\Hub\menus\server_selector.yml`
- `E:\server\lobby-tntrun\plugins\Hub\config.yml`

Минимум, который сейчас точно есть в runtime на английском:

- `messages.yml`: `proxy.already-connected`, `lobby.unavailable`
- `menus\server_selector.yml`: `title`, `Status:`, `Click to join`

YAML-правки можно применить через `/hubcore reload`. Java-правки требуют сборки и замены jar.

## Фаза 4. Тесты и сборка

Перед сборкой Hub убедиться, что `network-shared` установлен локально:

```powershell
mvn -f network-core\pom.xml -pl network-shared install
```

Потом тесты и сборка Hub:

```powershell
mvn -f hub\pom.xml -pl hub-paper test
mvn -f hub\pom.xml -pl hub-paper package
```

Ожидаемый jar:

```text
E:\production_plugins\hub\hub-paper\target\hub-paper-0.1.1-SNAPSHOT.jar
```

Если переводились Java diagnostics, тесты с assert по английским строкам нужно обновить в той же фазе, иначе сборка закономерно упадет.

## Фаза 5. Деплой и проверка в игре

Что заменить:

- Hub Paper jar на `E:\server\hub\plugins\hub-paper-0.1.1-SNAPSHOT.jar`
- Hub Paper jar на `E:\server\lobby-tntrun\plugins\hub-paper-0.1.1-SNAPSHOT.jar`
- runtime YAML из фазы 3

Проверить в игре:

- при входе на hub: title, actionbar, hotbar items на русском;
- меню выбора сервера: заголовок, lore, статус, click-подсказка на русском;
- повторный клик по текущему серверу: `Вы уже на сервере ...`;
- недоступное lobby: `Лобби временно недоступно...`;
- `/hubcore`, `/hubcore status`, `/hubcore debug lobby`, `/hubcore lobbyworld status`;
- `/hubcore reload` с валидным и намеренно битым конфигом.

Финальная проверка остатков английского:

```powershell
rg -n "Server Selector|Click to join|Status:|Lobby is temporarily|You are already|Online|Offline|Unavailable|Checking|Usage:" hub\hub-paper\src\main E:\server\hub\plugins\Hub E:\server\lobby-tntrun\plugins\Hub
```

Если команда что-то находит, решить по месту: это visible text, technical key или допустимый бренд вроде `TNT Run`.
