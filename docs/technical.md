# Technical Overview: Hub

## 1. Загальний Огляд Системи

`Hub` - production-ready lobby plugin для Paper/Purpur 1.20.1 з Java 17 та Velocity companion plugin для proxy-connect сценаріїв.

Проект розділений на три Maven-модулі:

- `hub-paper` - основний Paper/Purpur plugin для hub/lobby сервера.
- `hub-velocity` - companion plugin для Velocity, який приймає proxy-connect запити від Paper.
- `hub-shared` - спільний transport-код для request/response повідомлень між Paper і Velocity.

Основні підсистеми:

- typed config loading і validation;
- action system;
- join/spawn pipeline;
- hotbar item management;
- inventory menu system;
- proxy connect integration;
- lobby protection;
- visibility toggle;
- reload reconciliation;
- diagnostics через `/hubcore`.

Ключові принципи реалізації:

- **Service-based architecture**: доменна логіка винесена в сервіси, listeners і commands тонкі.
- **Typed config**: YAML читається і валідується в `ConfigService`, далі перетворюється в records/runtime-модель.
- **No runtime YAML parsing**: runtime-сервіси не читають YAML напряму, а працюють з `RuntimeConfig`.
- **Action-driven behavior**: меню, hotbar і join behavior виконують typed actions, а не raw strings.

## 2. Архітектура На Високому Рівні

`HubPlugin` є composition root. Він створює сервіси, реєструє commands/listeners і синхронізує plugin messaging channels.

Основний wiring на enable:

- `ActionService`
- `ConfigService`
- `MessageService`
- `VelocityProxyService`
- `BungeeCompatProxyService`
- `ConfiguredProxyService`
- `WorldScopeService`
- `SpawnService`
- `DebugLogger`
- `VisibilityService`
- `MenuService`
- `HotbarService`
- `ProtectionService`
- `ReloadReconciliationService`
- `JoinService`

Ролі ключових сервісів:

| Сервіс | Роль |
| --- | --- |
| `ConfigService` | Завантажує default resources, читає YAML, валідовує, створює `RuntimeConfig`, атомарно замінює активний runtime config. |
| `ActionService` | Парсить action maps у typed `Action` objects і виконує список actions через `executeAll`. |
| `MenuService` | Відкриває/закриває меню, обробляє кліки/drag, виконує menu item actions. |
| `HotbarService` | Видає managed hotbar items, маркує їх через PDC, блокує переміщення/дроп, виконує hotbar actions або internal behavior. |
| `ProtectionService` | Приймає рішення, чи cancel-ити lobby events, керує bypass permissions, message cooldown і void rescue. |
| `VisibilityService` | Зберігає per-session visibility mode, застосовує hide/show між гравцями, керує cooldown toggle. |
| `ProxyService` | Абстракція переходу гравця на інший сервер. Реалізована через Velocity або Bungee-compatible fallback. |
| `SpawnService` | Читає/зберігає spawn у `data.yml`, валідовує world scope, телепортує на spawn. |
| `WorldScopeService` | Єдина точка визначення, чи світ/локація/гравець належать до lobby scope. |
| `ReloadReconciliationService` | Координує післяуспішний reload: proxy channel sync, menu close, hotbar resync, visibility apply, protection reset. |

Взаємодія:

- `ConfigService` є джерелом runtime settings для всіх сервісів.
- `WorldScopeService` використовується spawn/join/hotbar/protection/visibility logic.
- `MenuService` і `HotbarService` виконують actions через `ActionService`.
- `ProxyConnectAction` делегує перехід у `ProxyService`.
- `ReloadReconciliationService` не reload-ить config сам; він приводить онлайн-стан сервера у відповідність до вже успішно завантаженого config.

## 3. Runtime Модель

Головна runtime-модель - `RuntimeConfig`.

Вона містить:

- `ConfigMetadata`
- `ServerSettings`
- `CommandSettings`
- `DebugSettings`
- `WorldSettings`
- `SpawnSettings`
- `JoinSettings`
- `ProxySettings`
- `ProtectionSettings`
- `VisibilitySettings`
- `PlaceholderSettings`
- `HotbarSettings`
- `MenuDiscovery`
- `MessageRegistry`
- `SpawnData`

Config flow:

1. `ConfigService.loadInitial()` створює default files, якщо їх немає.
2. `ConfigService.reload()` читає `config.yml`, `messages.yml`, `items.yml`, `data.yml`.
3. Меню відкриваються з усіх `.yml` / `.yaml` файлів у `menus`.
4. `ConfigValidator` збирає validation errors.
5. `parseRuntime(...)` будує candidate `RuntimeConfig`.
6. Якщо validation має errors, active runtime config не змінюється.
7. Якщо validation успішний, `AtomicReference<RuntimeConfig>` замінюється новою моделлю.

Важливі records:

- `MenuDefinition`: `id`, `fileName`, `title`, `size`, optional filler, map menu items.
- `MenuItemDefinition`: `id`, `slot`, optional permission, `ItemDefinition`, list of typed actions.
- `HotbarItemDefinition`: `id`, `slot`, optional permission, optional internal behavior, renderable item/state items, list of typed actions.
- `ItemDefinition`: material, amount, name, lore, custom model data, glow, item flags.
- `SpawnData`: optional `SpawnLocation`, записується через `/sethub`.

У коді немає класу з назвою `ActionDefinition`. Фактична runtime action hierarchy:

- `Action` interface;
- `ActionType` enum;
- typed action implementations у `action/type`, переважно Java records;
- `ActionFactory` створює typed actions з YAML action maps.

Чому немає raw YAML у runtime:

- validation робиться до застосування config;
- duplicate slots, invalid material, invalid MiniMessage, unknown menu references і unsupported schema ловляться під час reload;
- runtime сервіси не перевіряють YAML-структуру повторно;
- execution path працює з готовими об'єктами, а не з рядками/sections.

## 4. Lifecycle

### Plugin Enable

`HubPlugin.onEnable()`:

1. Створює `ActionService`.
2. Створює `ConfigService`.
3. Викликає `configService.loadInitial()`.
4. Якщо config invalid, логить errors і вимикає plugin.
5. Створює `MessageService`.
6. Створює proxy services.
7. Створює domain services.
8. Реєструє `/hub`, `/sethub`, `/hubcore`.
9. Реєструє listeners.
10. Викликає `reloadReconciliationService.initializeCurrentRuntime()`.
11. Реєструє Paper plugin messaging channel через `syncProxyChannel()`.

Commands/listeners не створюють сервіси самі; вони отримують готові dependencies.

### Config Load

`ConfigService` працює synchronized для load/reload/save spawn.

Default resources:

- `config.yml`
- `messages.yml`
- `items.yml`
- `data.yml`
- `menus/server_selector.yml`

Є migration helper для legacy `menus/default.yml` у `menus/server_selector.yml`.

Schema version зараз `1`. Непідтримана schema блокує reload.

### Join Pipeline

Join flow не є одним центральним orchestrator-класом. Він складається з listeners:

- `JoinListener` викликає `JoinService.handleJoin`.
- `VisibilityListener` викликає `VisibilityService.handleJoin`.
- `HotbarListener` реагує на world change / respawn для resync/purge.

`JoinService.handleJoin(player)`:

1. Перевіряє `WorldScopeService.isLobbyPlayer(player)`.
2. Бере `RuntimeConfig`.
3. Застосовує base state: heal, feed, extinguish, reset fall distance.
4. Застосовує cleanup: clear cursor, optional reset exp, optional clear potion effects.
5. Очищає inventory, якщо `join.clearInventory`.
6. Виставляє configured `GameMode`.
7. Якщо `spawn.teleportOnJoin` і spawn існує, викликає `SpawnService.teleportToSpawn`.
8. Після teleport або без нього через delayed sync task запускає post-join.
9. Post-join виконує join actions і видає hotbar через `JoinHotbarHook`.

Visibility на join:

- `VisibilityService.handleJoin` робить refresh для joined player;
- оновлює, кого бачить joined player;
- оновлює, як інші viewers бачать joined player.

Respawn flow:

- `JoinService.handleRespawn` після delay застосовує base state, gamemode і optional spawn teleport.
- `HotbarService.handleRespawn` окремо робить delayed resync hotbar, якщо respawn location у lobby scope.

### Reload Lifecycle

`/hubcore reload`:

1. `HubCoreCommand.reload` викликає `configService.reload()`.
2. `ConfigService` будує candidate runtime config.
3. Якщо validation failed:
   - active config не змінюється;
   - `ReloadReconciliationService.handleFailedReload(...)` збільшує failed counter;
   - sender отримує список validation errors.
4. Якщо validation success:
   - `RuntimeConfig` атомарно замінюється;
   - `ReloadReconciliationService.handleSuccessfulReload(...)` виконує reconciliation;
   - sender отримує success message.

Reconciliation після success:

- синхронізує proxy plugin channel;
- закриває відкриті typed menus цього plugin;
- очищає protection message cooldown;
- очищає visibility toggle cooldown;
- застосовує visibility для всіх online players;
- resync hotbar для online players у lobby scope;
- зберігає `ReloadReconciliationSummary`.

Safe-close menus потрібний, бо menu inventory вже прив'язаний до старих `MenuItemDefinition` і slot map.

## 5. Action System

Фактичні типи actions:

- `MESSAGE`
- `TITLE`
- `ACTIONBAR`
- `SOUND`
- `PLAYER_COMMAND`
- `CONSOLE_COMMAND`
- `OPEN_MENU`
- `CLOSE_MENU`
- `PROXY_CONNECT`
- `POTION_EFFECT`

Окремого класу `ActionExecutor` у проекті немає. Роль executor виконує:

- `ActionService.executeAll(List<Action>, ActionContext)`;
- кожен `Action` сам реалізує `execute(ActionContext)`.

`ActionContext` містить:

- `Player`
- `MessageService`
- `ProxyService`
- `MenuActionHandler`
- `ConsoleCommandHandler`

Parsing:

- `ActionParser` читає raw action map з config;
- `ActionFactory` створює typed action;
- `ActionValueReader` валідовує fields, типи, MiniMessage, sounds, effects, ids;
- невідомі fields відхиляються через validation errors.

Виконання з menu:

- `MenuService` на click знаходить `MenuItemDefinition`;
- створює `ActionContext` з реальним `MenuActionHandler` і console dispatcher;
- викликає `ActionService.executeAll`.

Виконання з hotbar:

- `HotbarService` на right-click знаходить managed item id через PDC;
- якщо item має internal behavior, виконує behavior;
- інакше створює `ActionContext` і виконує configured actions.

Join actions:

- дозволені тільки `MESSAGE`, `TITLE`, `ACTIONBAR`, `SOUND`, `POTION_EFFECT`;
- `OPEN_MENU`, `PROXY_CONNECT`, `PLAYER_COMMAND`, `CONSOLE_COMMAND`, `CLOSE_MENU` для join validation не проходять.

Поведінка основних actions:

- `MESSAGE`: надсилає configured MiniMessage через `MessageService`.
- `TITLE`: показує Adventure title/subtitle з tick-based timings.
- `ACTIONBAR`: надсилає actionbar.
- `SOUND`: програє Bukkit `Sound` на позиції player.
- `PLAYER_COMMAND`: виконує команду від імені player; початковий `/` прибирається.
- `CONSOLE_COMMAND`: резолвить placeholders і dispatch-ить команду від console через handler.
- `PROXY_CONNECT`: викликає `ProxyService.connect(player, serverId)`.
- `OPEN_MENU`: делегує `MenuActionHandler.open`.
- `CLOSE_MENU`: закриває поточний inventory player.
- `POTION_EFFECT`: додає Bukkit `PotionEffect`.

## 6. Menu System

Menu config source:

- усі `.yml` / `.yaml` файли в `menus`;
- кожен файл парситься в `MenuDefinition`;
- duplicate menu id блокує reload.

`MenuService`:

- відкриває menu за id;
- закриває typed open menu;
- виконує click actions;
- блокує drag/click, які змінюють top inventory;
- блокує shift-click / move-to-other-inventory / collect-to-cursor для відкритих menu inventories.

`MenuRenderer`:

- працює тільки на primary server thread;
- створює Bukkit `Inventory`;
- рендерить title через `MessageService`;
- фільтрує items за permission;
- застосовує filler;
- створює item stacks через `ConfiguredItemStackFactory`;
- створює `RenderedMenuHolder`.

`RenderedMenuHolder`:

- є `InventoryHolder`;
- зберігає `menuId`;
- зберігає map `slot -> MenuItemDefinition` тільки для visible items;
- використовується click handler для визначення actions.

Permission-gated items:

- item з `permission` не рендериться, якщо player не має permission;
- слот такого item все одно може лишатися reserved для filler, бо renderer резервує слоти всіх configured menu items.

Inventory lifecycle:

- menu renderиться при кожному open;
- reload не намагається оновлювати вже відкриті inventories;
- reload закриває typed menus через `MenuService.closeIfOpen`.

## 7. Hotbar System

Hotbar config source:

- `items.yml`;
- root: `hotbar`;
- `hotbar.lock-managed-items`;
- `hotbar.items.*`.

Кожен hotbar item має:

- `id`;
- fixed slot `0-8`;
- optional permission;
- або configured `item + actions`;
- або internal `behavior + state items`.

PDC identification:

- `ManagedItemKeys.ITEM_OWNER`: `hub:managed_item_owner`
- owner value: `hub-paper`
- `ManagedItemKeys.ITEM_ID`: `hub:item_id`

`HotbarItemStackFactory` створює item stack і додає PDC tags. Це дозволяє відрізняти plugin-managed item від схожого звичайного предмета.

Sync algorithm:

1. `HotbarService.syncManagedHotbar` видаляє всі старі managed items з inventory і cursor.
2. Якщо player не у lobby scope, нічого не видає.
3. Для кожного eligible `HotbarItemDefinition` ставить item у configured slot.

Item lock:

- якщо `lockManagedItems: true`, cancel-яться inventory click/drag/drop/swap, які зачіпають managed item або configured managed slot;
- drop managed item блокується;
- offhand swap managed item блокується.

Interact handling:

- тільки right-click;
- тільки main hand;
- тільки lobby player;
- item визначається через PDC;
- якщо definition зникла або permission більше немає, hotbar resync;
- якщо є `behavior`, виконується internal behavior;
- інакше виконуються configured actions.

Internal behavior:

- зараз є тільки `PLAYER_VISIBILITY_TOGGLE`;
- behavior item не може мати public actions, це валідовується;
- item render залежить від `VisibilityService.getMode(player)`.

## 8. Protection System

Protection побудований як listener model:

- `ProtectionListener` слухає Bukkit events;
- `ProtectionService` вирішує, чи треба cancel;
- `ProtectionRule` описує mapping rule -> config setting -> bypass permission.

World-scope-first:

- player rules застосовуються тільки якщо `WorldScopeService.isLobbyPlayer(player)`;
- world/location rules застосовуються тільки якщо world у lobby scope.

Rules:

- `BLOCK_BREAK`
- `BLOCK_PLACE`
- `BLOCK_INTERACT`
- `ITEM_DROP`
- `ITEM_PICKUP`
- `PVP`
- `DAMAGE`
- `HUNGER`
- `OFFHAND_SWAP`
- `WEATHER`
- `MOB_SPAWN`
- `DEATH_MESSAGE`

Bypass:

- global: `hub.bypass.protection`;
- per-rule: `hub.bypass.<suffix>`;
- bypass працює тільки для rules, у яких `bypassable = true`.

Фактично bypassable rules:

- block break;
- block place;
- block interact;
- item drop;
- item pickup;
- pvp;
- hunger;
- offhand swap.

Не bypassable у поточному коді:

- damage;
- weather;
- mob spawn;
- death message.

Message cooldown:

- `ProtectionMessageCooldown` тримає per-player/per-rule timestamps;
- cooldown задається `protection.message-cooldown-ms`;
- reload очищає cooldown-и.

Block interact nuance:

- physical action дозволений;
- right-click managed hotbar item дозволений пройти повз block-interact protection, щоб hotbar actions працювали;
- інші protected interactions cancel-яться.

Void rescue:

- обробляється в damage listener для `DamageCause.VOID`;
- працює тільки в lobby scope;
- потребує `spawn.voidRescue = true`;
- потребує встановлений spawn;
- має `pendingVoidRescues`, щоб не запускати дубльовані teleport-и для одного player.

## 9. Proxy Integration

Proxy abstraction:

- `ProxyService` має один метод: connect player to server id.
- `ConfiguredProxyService` вибирає active adapter:
  - fallback enabled -> `BungeeCompatProxyService`;
  - fallback disabled -> `VelocityProxyService`.

Поточні enum-можливості:

- `ProxyMode`: тільки `VELOCITY`;
- `ProxyFallbackMode`: тільки `BUNGEE_COMPAT`.

### VelocityProxyService на Paper

Відповідальність:

- cooldown між connect requests;
- pending request tracking;
- timeout task;
- plugin message encode/send;
- response decode;
- мапінг proxy status у user-facing messages.

Request model:

- `requestId`
- `playerId`
- `targetServer`

Pending state:

- `pendingRequests`: request id -> request metadata;
- `pendingRequestByPlayer`: player id -> request id;
- `nextConnectAllowedAt`: player id -> cooldown timestamp.

Timeout:

- `proxy.request-timeout-ms` конвертується у ticks;
- якщо response не прийшов, pending request прибирається і player отримує timeout message.

Response handling:

- `SUCCESS` не надсилає додаткове повідомлення;
- failure status логиться і мапиться у `messages.yml`.

### Velocity Companion

`hub-velocity`:

- реєструє channel `hub:connect`;
- слухає `PluginMessageEvent`;
- приймає тільки messages з `ServerConnection`;
- decode-ить `ProxyConnectRequest`;
- перевіряє, що request player id відповідає source player;
- шукає target server у Velocity;
- викликає `player.createConnectionRequest(targetServer).connect()`;
- повертає `ProxyConnectResponse`.

Status mapping:

- unknown registered server -> `UNKNOWN_SERVER`;
- connection success або already connected -> `SUCCESS`;
- server disconnected/error -> `SERVER_OFFLINE`;
- connection in progress/cancelled -> `PROXY_UNAVAILABLE`;
- player id mismatch -> `PLAYER_NOT_FOUND`.

### Shared Transport

`hub-shared` містить:

- `ProxyChannels`;
- `ProxyConnectRequest`;
- `ProxyConnectResponse`;
- `ProxyConnectStatus`;
- `ProxyTransportCodec`.

Protocol version зараз `1`. Payload пишеться через `DataOutputStream` і читається через `DataInputStream`.

### Fallback Logic

`BungeeCompatProxyService`:

- відправляє `Connect` subchannel через fallback channel;
- не має request/response tracking;
- не має timeout/ack;
- не використовує pending request map і connect cooldown з `VelocityProxyService`;
- статус у `/hubcore info` для fallback буде `STATELESS`.

Fallback за замовчуванням вимкнений.

## 10. Visibility System

`VisibilityService` тримає session-only state:

- `sessionModes`: player uuid -> `VisibilityMode`;
- `nextToggleAllowedAt`: player uuid -> timestamp.

Modes:

- `SHOWN`
- `HIDDEN`

Toggle:

1. Якщо visibility disabled, сервіс просто застосовує visible state.
2. Перевіряє cooldown.
3. Перемикає mode.
4. Якщо mode дорівнює default mode, explicit state видаляється з map.
5. Викликає `applyFor(player)`.
6. Надсилає configured message.

Visibility application:

- viewer бачить/не бачить target залежно від viewer mode;
- hide застосовується тільки якщо viewer і target у lobby scope;
- player сам себе не приховує;
- quit очищає state і показує quitting player всім online viewers.

Hotbar integration:

- `PLAYER_VISIBILITY_TOGGLE` у `HotbarService` викликає `visibilityService.toggle(player)`;
- після toggle hotbar resync оновлює item state;
- `HotbarItemStackFactory` вибирає item definition за `VisibilityMode`.

## 11. Observability

Debug logging:

- `DebugLogger` читає `debug.enabled` з active runtime config;
- log prefix: `[hub-debug]`;
- використовується для reload/runtime reconciliation і proxy channel selection.

Reload counters:

- `ReloadReconciliationService` тримає `successfulReloadCount`;
- тримає `failedReloadCount`;
- тримає `lastSummary`.

`ReloadReconciliationSummary` містить:

- online players;
- lobby players reconciled;
- visibility players applied;
- closed menus.

`ProxyStatusSnapshot` містить:

- configured mode;
- active adapter;
- channel;
- fallback enabled;
- transport state;
- pending requests.

`/hubcore info` показує:

- plugin version;
- config status;
- reload counters;
- spawn status;
- proxy mode/channel/status;
- hotbar item count;
- last hotbar reconciliation count;
- loaded menus count;
- last closed menus count.

Команд для metrics endpoint, tracing або structured JSON diagnostics у проекті немає.

## 12. Threading І Безпека

Bukkit/Paper inventory, player state і UI операції мають виконуватися на primary server thread.

Явні гарантії в коді:

- `MenuRenderer.requirePrimaryThread()` кидає exception, якщо render не на main thread.
- `MenuService.open/close` reschedule-ить на main thread, якщо викликаний не з main thread.
- `HotbarService.issue/resync` через `runSync` переносить операцію на main thread, якщо потрібно.
- `JoinService` запускає post-join через delayed sync task.
- `SpawnService.teleportToSpawn` спочатку заходить у Bukkit scheduler, потім використовує `teleportAsync`.

Async місця:

- `Player.teleportAsync(...)` повертає future;
- callback після teleport може прийти не як звичайний sync event, тому join post-step додатково scheduler-иться;
- proxy connect uses `CompletableFuture.whenComplete` на Velocity companion side;
- Paper proxy pending state використовує `ConcurrentHashMap`.

Config safety:

- `ConfigService.reload()` synchronized;
- `ConfigService.saveSpawnData(...)` synchronized;
- active runtime config зберігається в `AtomicReference`;
- failed reload не замінює active runtime config.

Cooldown/pending state:

- protection/visibility/proxy maps реалізовані через concurrent collections;
- це зменшує ризик race conditions, але не означає, що Bukkit API можна довільно викликати з async thread.

## 13. Design Decisions

### Typed Actions

Причини:

- validation до runtime;
- менше stringly-typed логіки під час виконання;
- кожна action має локальну відповідальність;
- actions можна використовувати з menu/hotbar/join з різними context handlers.

### Service Separation

Причини:

- commands/listeners залишаються тонкими;
- кожна підсистема має власний state і правила;
- простіше робити reload reconciliation;
- менше неявних залежностей між menu/hotbar/protection/proxy.

### No Runtime YAML Parsing

Причини:

- runtime path швидший і передбачуваніший;
- config errors ловляться на reload;
- failed reload не ламає вже активний сервер;
- сервіси працюють з immutable-ish records/maps/lists.

### Reload Coordinator

`ReloadReconciliationService` існує, бо після заміни config потрібно узгодити live state:

- відкриті menus можуть посилатися на старі definitions;
- hotbar slots/items могли змінитися;
- proxy channel міг змінитися;
- visibility/protection cooldown state може бути неактуальним.

### Safe-Close Меню

Menus не оновлюються in-place. Вони закриваються. Це простіше і безпечніше, бо Bukkit inventory вже містить item stacks і holder зі старою slot map.

## 14. Обмеження Системи

Свідомо не реалізовано:

- GUI editor для конфігів;
- runtime створення/редагування menus через commands;
- команда `/menu` або `/server`;
- database persistence;
- persistent visibility mode між сесіями;
- region-based lobby scope;
- керування NPC, portals, economy, queues, matchmaking;
- health-check target servers поза відповіддю Velocity connect;
- hot-reload jar файлів;
- автоматичне створення Velocity server entries;
- web/metrics endpoint.

За scope винесено:

- permissions backend, наприклад LuckPerms;
- реєстрація/існування target servers у Velocity config;
- фактичний transfer гравця між серверами, який виконує Velocity;
- gameplay-логіка target servers.

Неочевидні моменти:

- `plugin.yml` не містить окремої секції `permissions`; права перевіряються runtime через рядки з `config.yml` і bypass constants.
- `ProxyMode` зараз має лише `VELOCITY`, попри наявність fallback service.
- Bungee-compatible fallback stateless і не підтверджує success/failure.

## 15. Розширення

### Додати Новий Action

Потрібно змінити код:

1. Додати значення в `ActionType`.
2. Додати implementation `Action`.
3. Додати constructor у `ActionFactory`.
4. Додати читання/validation полів через `ActionValueReader`.
5. Якщо action дозволена в join actions, оновити allowed set у `ConfigService`.
6. Оновити default configs/docs за потреби.

Окремий `ActionExecutor` додавати не потрібно, якщо достатньо існуючого `ActionService.executeAll`.

### Додати Нове Menu

Без зміни коду:

1. Створити новий `.yml` або `.yaml` у `menus`.
2. Задати унікальний `id`.
3. Додати items/actions.
4. Послатися на menu через `OPEN_MENU` з hotbar або іншого menu.

Код треба міняти тільки якщо потрібен новий action type або новий render behavior.

### Додати Новий Hotbar Item

Без зміни коду, якщо item використовує існуючі actions:

1. Додати entry у `items.yml`.
2. Вибрати slot `0-8`.
3. Додати item definition.
4. Додати actions.

Код треба міняти, якщо потрібен новий internal `HotbarItemBehavior`.

### Додати Нове Protection Rule

Потрібні зміни коду:

- додати поле в `ProtectionSettings`;
- додати key у `ConfigKeys`;
- додати parsing у `ConfigService`;
- додати enum value у `ProtectionRule`;
- додати listener або підключити existing event;
- додати default config і messages за потреби.

### Де Не Треба Міняти Код

Для більшості content-змін достатньо YAML:

- тексти повідомлень: `messages.yml`;
- hotbar items: `items.yml`;
- menus: `menus/*.yml`;
- target server ids у menu actions;
- spawn через `/sethub`;
- lobby world scope/protection/proxy settings через `config.yml`.
