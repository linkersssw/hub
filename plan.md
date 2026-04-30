# Актуальний план після реалізації Hub/Lobby plugin

Цей файл більше не є планом MVP.

Тут залишено тільки те, що **не знайдено в поточній реалізації** або є окремим future/backlog напрямком.

Для опису готової системи дивись:

- `readme.md`
- `docs/server-owner-guide.md`
- `docs/technical.md`
- `docs/permission-matrix.md`

## 1. Поточний стан

MVP і всі 11 фаз старого плану вважаються закритими та не дублюються в цьому файлі.

Подальші пункти нижче є лише backlog/future scope.

## 2. Backlog: Visual UX

Статус: не реалізовано.

Можливі задачі:

- простий tablist header/footer;
- простий scoreboard;
- низька частота оновлення;
- обмежене використання PlaceholderAPI;
- diff-based оновлення, якщо воно реально потрібне;
- вимкнення всієї візуальної підсистеми через config.

Умови перед стартом:

- має бути підтверджена потреба для конкретного сервера;
- не дублювати функціонал стороннього scoreboard/tablist plugin;
- не робити refresh кожен tick;
- не додавати heavy PlaceholderAPI spam.

Acceptance criteria:

- працює тільки в lobby scope;
- не ламає reload;
- має typed config;
- graceful fallback, якщо PlaceholderAPI відсутній;
- не впливає на proxy connect, protection і hotbar.

## 3. Backlog: Movement UX

Статус: не реалізовано.

Можливі задачі:

- launchpad;
- double jump;
- cooldown;
- world-scope checks;
- config для сили/напрямку/звуку/ефекту;
- сумісність з protection rules.

Умови перед стартом:

- не вішати важку логіку на кожен `PlayerMoveEvent` без перевірки зміни block coordinate;
- не конфліктувати з anti-cheat;
- не зачіпати non-lobby worlds;
- не додавати це в action system, якщо фіча має власний стан або physics.

Acceptance criteria:

- працює тільки в lobby scope;
- має cooldown;
- не дозволяє abuse;
- безпечний reload;
- легко вимикається через config.

## 4. Backlog: Proxy Routing Hardening

Статус: не реалізовано.

Поточна реалізація вже має `ProxyService`, `VelocityProxyService`, request/response transport, timeout і Velocity companion. Цей backlog не переписує hub plugin, а розширює proxy-side policy.

Можливі задачі:

- server groups;
- server aliases;
- maintenance state;
- capacity/full checks;
- fallback target server;
- richer response codes;
- request tracing;
- rank-aware або permission-aware routing, якщо це реально потрібно;
- централізована proxy-side конфігурація routing policy.

Умови перед стартом:

- `PROXY_CONNECT` action не має змінюватися без потреби;
- `ProxyService.connect(player, serverId)` має залишатися основною абстракцією;
- hub menu configs мають продовжити працювати з server ids або aliases;
- Bungee-compatible fallback не стає production default.

Acceptance criteria:

- unknown/offline/maintenance/full стани дають зрозумілий response;
- pending requests гарантовано очищаються;
- `/hubcore info` або майбутня diagnostics команда може показати корисний proxy status;
- зміни ізольовані переважно у `hub-velocity` і shared transport.

## 5. Backlog: Admin Diagnostics

Статус: не реалізовано.

Зараз у коді підтверджені тільки:

- `/hubcore`
- `/hubcore info`
- `/hubcore reload`

Можливі future-команди:

- `/hubcore validate`;
- `/hubcore menus`;
- `/hubcore actions`;
- `/hubcore debug player <name>`;
- `/hubcore proxy`;
- `/hubcore hotbar <player>`.

Це має бути diagnostics, а не staff/admin toolkit.

Не додавати в scope:

- `/fly`;
- `/gamemode`;
- `/vanish`;
- moderation commands;
- chat lock;
- generic command blocker.

Acceptance criteria:

- усі команди під `hub.admin` або окремими configurable permissions;
- output короткий і практичний;
- не відкриває приватні дані гравців без потреби;
- не дублює консольні stack traces;
- не змінює runtime state, якщо команда заявлена як read-only.

## 6. Optional Refactor: ServiceRegistry

Статус: не реалізовано і не є обов'язковим.

Поточний `HubPlugin` працює як composition root і вручну збирає сервіси. Це нормально для поточного розміру проекту.

Розглядати `ServiceRegistry` тільки якщо:

- wiring у `HubPlugin` стане важко підтримувати;
- з'являться нові великі підсистеми;
- потрібно централізовано керувати lifecycle/shutdown hooks;
- з'явиться потреба в інтеграційних тестах з підміною сервісів.

Не робити refactor заради самого refactor.

## 7. Optional Refactor: Action Execution Split

Статус: окремого `ActionExecutor`, `ActionDefinition`, `ActionSource` у коді немає.

Поточна модель:

- `Action` interface;
- typed action classes/records;
- `ActionService.executeAll`;
- `ActionContext`.

Цього достатньо для поточного scope.

Розглядати split на окремий executor/context-source тільки якщо:

- з'явиться потреба в audit/debug по джерелу action;
- треба буде різна permission policy для join/menu/hotbar actions;
- action execution стане складним для тестування;
- потрібно буде логувати source id/menu id/item id для diagnostics.

Не міняти поточну модель без конкретного болю.

## 8. Optional Feature: Menu/Action Diagnostics View

Статус: не реалізовано.

Можлива форма:

- `/hubcore menus` показує список завантажених menu ids, file names, item counts;
- `/hubcore actions` показує короткий summary action types по menus/hotbar/join;
- `/hubcore validate` запускає dry-run reload без застосування config.

Важливе уточнення: зараз `ConfigService.reload()` застосовує config при успіху. Для dry-run validate потрібен окремий API, який парсить і валідовує candidate без заміни active `RuntimeConfig`.

## 9. Optional Feature: Safer Proxy Diagnostics

Статус: не реалізовано.

Можливі задачі:

- показати pending proxy requests;
- показати active adapter;
- показати channel;
- показати fallback state;
- показати останні proxy failures без spam;
- додати request id у debug logs.

Поточний мінімум уже є в `/hubcore info` через `ProxyStatusSnapshot`, тому це не MVP-блокер.

## 10. Guardrails Для Майбутніх Змін

Не повертати в план уже закриті MVP-задачі.

Не розширювати scope до all-in-one plugin.

Не додавати:

- matchmaking;
- queue system;
- party system;
- game mode rules;
- BedWars/TNT Run/Survival logic;
- chat moderation;
- staff toolkit;
- economy;
- holograms у базовий scope;
- anti-cheat;
- legacy version compatibility.

Технічні правила залишаються:

- Bukkit inventory/player/world API тільки на main thread;
- no runtime YAML parsing у сервісах;
- failed reload не замінює active config;
- item detection тільки через PDC, не через name/lore;
- world-scope-first для lobby logic;
- hardcoded server names у Java не додавати;
- public action system не перетворювати на контейнер для stateful mechanics.

## 11. Пріоритет

Поточний рекомендований порядок, якщо потрібен подальший розвиток:

1. Admin diagnostics, бо це допоможе підтримці production.
2. Proxy routing hardening, якщо мережа росте і з'являються maintenance/full/alias сценарії.
3. Visual UX, якщо немає окремого scoreboard/tablist plugin.
4. Movement UX, тільки якщо це справді потрібно для lobby gameplay.
5. Refactors лише після появи реального maintenance pain.
