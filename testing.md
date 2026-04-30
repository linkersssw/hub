# Hub/Lobby production testing guide

Цей файл - практичний чеклист для адміна сервера після реалізації lobby management phase 8.

Scope цього guide:

- multi-world lobby на одному Paper/Purpur backend `lobby-tntrun`;
- Hub Paper plugin розподіляє гравців між `tntrun-lobby-*` worlds;
- Velocity companion повертає нормальний result для repeated click / already connected;
- admin tools: `/hubcore debug lobby`, `/hubcore lobbyworld status|load|drain|tp`;
- assignment telemetry і admin-only assignment feedback.

Не включено як реалізоване:

- `/hubcore lobbyworld undrain <world>` - команди ще немає;
- `/hubcore debug lobby verbose` - verbose режиму ще немає;
- runtime template world creation - HubCore більше не має створювати lobby worlds сам.

## 1. Що оновити

Для повного тесту треба оновити два jar:

- Paper backend `lobby-tntrun`: `E:\production_plugins\hub\hub-paper\target\hub-paper-0.1.1-SNAPSHOT.jar`
- Velocity proxy: `E:\production_plugins\network-core\network-velocity\target\network-velocity-0.1.1-SNAPSHOT.jar`

Важливо: якщо оновити тільки Hub Paper без Velocity companion, repeated click / already connected може не працювати як очікується, бо новий статус `ALREADY_CONNECTED` приходить саме з Velocity plugin.

Перед live заміною зроби власний backup поточних jar і config файлів. Codex backup-директорії не створював.

## 2. Базова конфігурація `lobby-tntrun`

Файл:

```text
E:\server\lobby-tntrun\plugins\Hub\config.yml
```

Має бути:

```yaml
server:
  id: mode-lobby-tntrun
  role: MODE_LOBBY
  mode-id: tntrun

lobby-distribution:
  enabled: true
  mode-id: tntrun
  strategy: least-players
  auto-load-worlds-on-start: true
  preload-spawn-chunks-on-start: true
  preload-radius-chunks: 4
  default-world: tntrun-lobby-1
  worlds:
    - name: tntrun-lobby-1
      enabled: true
      accepting-new-players: true
      capacity: 50
      soft-capacity: 40
      spawn-id: tntrun-lobby-1

    - name: tntrun-lobby-2
      enabled: true
      accepting-new-players: true
      capacity: 50
      soft-capacity: 40
      spawn-id: tntrun-lobby-2
```

Для `hub-main` навпаки:

```yaml
server:
  role: MAIN_HUB
  mode-id: ""

lobby-distribution:
  enabled: false
```

`server-status.click.unknown-policy` для production краще тримати:

```yaml
server-status:
  click:
    unknown-policy: BLOCK
```

## 3. World folders

HubCore не створює lobby worlds. До старту `lobby-tntrun` повинні існувати папки:

```text
E:\server\lobby-tntrun\tntrun-lobby-1
E:\server\lobby-tntrun\tntrun-lobby-2
```

Якщо `tntrun-lobby-3` у config `enabled: false`, його можна не мати. Якщо ввімкнеш його, папка має існувати.

Default `world` може існувати через `server.properties`, але він не повинен бути нормальним lobby destination. Успішний join у MODE_LOBBY має завершуватись у `tntrun-lobby-*`, а не у `world`.

## 4. Перший старт після оновлення

1. Зупини Velocity і `lobby-tntrun`.
2. Замінити jar на Velocity.
3. Замінити jar на Paper `lobby-tntrun`.
4. Перевірити config і world folders.
5. Запустити Velocity.
6. Запустити `lobby-tntrun`.

У логах `lobby-tntrun` шукай:

```text
Lobby bootstrap: role=MODE_LOBBY, mode-id=tntrun, distribution=enabled
Lobby worlds:
- tntrun-lobby-1: LOADED
- tntrun-lobby-2: LOADED
```

Погані ознаки:

- `role=MAIN_HUB`;
- `distribution=disabled`;
- `FOLDER_MISSING`;
- `UNLOADED`, якщо `auto-load-worlds-on-start: true`;
- `LOAD_FAILED`;
- `SPAWN_INVALID`.

## 5. Налаштування per-world spawns

Для кожного lobby world:

1. Увійди на `lobby-tntrun` з permission `hub.admin`.
2. Перейди у потрібний world:

```text
/hubcore lobbyworld tp tntrun-lobby-1
```

3. Стань у правильну точку spawn.
4. Запиши spawn саме для цього world id:

```text
/sethub world tntrun-lobby-1
```

5. Повтори для `tntrun-lobby-2`:

```text
/hubcore lobbyworld tp tntrun-lobby-2
/sethub world tntrun-lobby-2
```

6. Перезавантаж config:

```text
/hubcore reload
```

7. Перевір:

```text
/hubcore debug lobby
```

Очікування для кожного world:

- `state LOADED`;
- `available true`;
- `reason ready`;
- `per-world-spawn yes`;
- `spawn-source PER_WORLD`.

Якщо бачиш `SPAWN_INVALID`, найчастіше spawn-id вказує на location в іншому world. Перейди через `/hubcore lobbyworld tp <world>` і повтори `/sethub world <same-world-name>`.

## 6. Admin commands для перевірки

Статус:

```text
/hubcore lobbyworld status
/hubcore debug lobby
```

Teleport:

```text
/hubcore lobbyworld tp tntrun-lobby-1
/hubcore lobbyworld tp tntrun-lobby-2
```

Load існуючого unloaded world:

```text
/hubcore lobbyworld load tntrun-lobby-1
```

Очікування:

- якщо folder існує і world unloaded: `SUCCESS`;
- якщо вже loaded: `ALREADY_LOADED`;
- якщо folder missing: `FOLDER_MISSING`;
- команда не створює world folder.

Drain:

```text
/hubcore lobbyworld drain tntrun-lobby-1
```

Очікування:

- world переходить у `DRAINING`;
- `accepting false`;
- нові joins не мають потрапляти у drained world;
- гравців, які вже там, не кікає і не переносить.

Зворотної `/undrain` команди ще немає. Щоб повернути world у прийом нових гравців, зараз найпростіший шлях - restart/reload runtime без runtime drain override, або тимчасово використати інший world для тесту.

## 7. Join distribution test

Підготуй 2-3 тестових акаунти або попроси гравців зайти по черзі.

Сценарій A: нормальний join

1. Переконайся, що `tntrun-lobby-1` і `tntrun-lobby-2` `LOADED` і `ready`.
2. Зайди на сервер через menu item TNT Run або proxy connect.
3. Admin з `hub.admin` має побачити debug feedback:

```text
[LobbyDebug] Assigned to tntrun-lobby-1
[LobbyDebug] Reason: least live players..., 0/50
[LobbyDebug] Teleport: success
```

4. Звичайний гравець не має бачити noisy debug feedback.
5. `/hubcore debug lobby` має показати `Assignment: last SUCCESS`.

Сценарій B: least players

1. Залиш одного player у `tntrun-lobby-1`.
2. Другим player зайди на `lobby-tntrun`.
3. Очікування: новий player має піти у world з меншим live player count.
4. У `/hubcore debug lobby` перевір `players snapshot/live/capacity`.

Сценарій C: drain

1. Виконай:

```text
/hubcore lobbyworld drain tntrun-lobby-1
```

2. Новий player має бути assigned у `tntrun-lobby-2`.
3. `/hubcore debug lobby` для `tntrun-lobby-1` має показати `state DRAINING`, `accepting false`, `available false`, `reason draining`.

Сценарій D: no available lobby

1. Тимчасово зроби всі enabled worlds unavailable: drain усі loaded worlds або вимкни/зламай test config на локальному тестовому сервері.
2. Новий player не має залишитись у default `world`.
3. MODE_LOBBY має редіректити на `hub`.
4. Admin має побачити failure feedback:

```text
[LobbyDebug] No lobby world available: ...
[LobbyDebug] Redirected to hub after assignment failure.
```

## 8. Repeated menu click / already connected test

Цей тест вимагає оновлений Velocity companion.

1. Зайди на `lobby-tntrun`.
2. Відкрий server selector.
3. Натисни TNT Run ще раз, коли ти вже на `lobby-tntrun`.

Очікування:

- не має бути misleading нового successful connect;
- має прийти повідомлення:

```text
You are already in lobby-tntrun.
```

або переклад з `messages.yml` за ключем:

```yaml
proxy:
  already-connected: "<prefix> <gray>You are already in <yellow><server></yellow>."
```

У console не має бути warning як для real failure.

## 9. Protection test у lobby worlds

Для кожного `tntrun-lobby-*`:

1. Спробуй ламати/ставити блоки без bypass permission.
2. Спробуй drop/pickup items, interact, offhand swap.
3. Спробуй отримати damage/hunger/pvp.
4. Перевір, що mobs не спавняться або очищаються.
5. Перевір, що explosion/fire/entity block change не псують lobby.

Очікування:

- protection працює у всіх registered lobby worlds;
- не тільки у main `world`;
- після `/hubcore lobbyworld load <world>` protections застосовуються runtime.

## 10. Tab-complete test

Перевір як admin:

```text
/hubcore lobbyworld <TAB>
```

Очікування:

```text
status, load, drain, tp
```

`create` не має пропонуватись.

Для world args:

- `load` пропонує тільки `UNLOADED` або `LOAD_FAILED`;
- `drain` пропонує тільки loaded worlds, які `acceptingNewPlayers=true`;
- `tp` пропонує loaded/admin-inspection worlds: `LOADED`, `DRAINING`, `SPAWN_INVALID`;
- prefix matching має працювати незалежно від регістру.

## 11. Що дивитись у `/hubcore debug lobby`

Глобально:

- `Server: role MODE_LOBBY`;
- `mode-id tntrun`;
- `Distribution: enabled`;
- `Registry: candidates <кількість>`;
- `Reload: last ...`;
- `Assignment: last ...`.

По кожному world:

- `state`;
- `players snapshot/live/capacity`;
- `soft`;
- `accepting`;
- `spawn-id`;
- `available`;
- `reason`;
- `per-world-spawn`;
- `spawn-source`.

Корисні reason:

- `ready` - world приймає нових гравців;
- `draining` - admin drain або accepting false;
- `full` - live player count >= capacity;
- `spawn invalid` - spawn-id не валідний для цього world;
- `folder missing` - немає world folder;
- `not loaded` - folder є, але world не loaded;
- `load failed` - Bukkit не зміг завантажити world.

## 12. Мінімальний production acceptance

Перед тим як пускати реальних гравців:

- `lobby-tntrun` стартує як `MODE_LOBBY`;
- distribution enabled;
- всі enabled lobby worlds мають folders;
- required worlds `LOADED`;
- per-world spawn valid для кожного enabled world;
- `/hubcore debug lobby` не показує `SPAWN_INVALID`, `FOLDER_MISSING`, `LOAD_FAILED`;
- admin tp працює у кожен lobby world;
- join двох тестових players розподіляє по live player count;
- drain одного world прибирає його з нових assignments;
- repeated click показує already-connected message;
- звичайний player не бачить admin assignment debug;
- default `world` не стає кінцевим lobby destination.

## 13. Якщо щось не працює

Player лишається у `world`:

- перевір `server.role`;
- перевір `lobby-distribution.enabled`;
- перевір, що player проходить lobby scope;
- дивись `/hubcore debug lobby`;
- шукай `NO_AVAILABLE_LOBBY`, `SPAWN_WORLD_MISMATCH`, `SPAWN_INVALID`.

`NO_AVAILABLE_LOBBY`:

- всі worlds full/draining/unloaded/missing/spawn invalid;
- перевір `capacity`;
- перевір live player count;
- перевір `accepting-new-players`;
- перевір drain state.

`SPAWN_INVALID`:

- `/hubcore lobbyworld tp <world>`;
- стати на правильний spawn;
- `/sethub world <same-world-name>`;
- `/hubcore reload`;
- `/hubcore debug lobby`.

Repeated click все ще виглядає як success:

- переконайся, що оновлений Velocity jar;
- переконайся, що оновлений Hub Paper jar;
- перевір, що Velocity plugin channel активний;
- перевір `proxy.channel: hub:connect` з обох сторін.

Menu показує wrong capacity:

- server selector показує backend server ping max players, не world-level capacity;
- для multi-world на одному Paper server `server.properties max-players` має відповідати реальному backend limit;
- world `capacity` використовується для assignment, а не як обов'язково menu display.

## 14. Команди для швидкої перевірки

```text
/hubcore
/hubcore info
/hubcore status
/hubcore debug lobby
/hubcore lobbyworld status
/hubcore lobbyworld tp tntrun-lobby-1
/hubcore lobbyworld tp tntrun-lobby-2
/hubcore lobbyworld drain tntrun-lobby-1
/hubcore lobbyworld load tntrun-lobby-1
/hubcore reload
```

Не використовуй у цьому build:

```text
/hubcore lobbyworld undrain <world>
/hubcore debug lobby verbose
```

Їх ще немає як реалізованих команд.
