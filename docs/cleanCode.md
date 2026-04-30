1. Базова філософія

Purpur є drop-in replacement для Paper, тому базову архітектуру краще будувати як Paper/Bukkit-first, а Purpur-specific можливості використовувати тільки там, де вони реально потрібні. Це зменшує vendor lock-in і робить плагін легшим для підтримки.

Головне правило:

Плагін має бути config-driven, thread-safe, мінімально інвазивний, легко тестований і не повинен створювати зайве навантаження на tick loop.

Іншими словами:
код не має “магічно” знати slot, material, world name, messages, cooldowns, permissions, commands, regions або GUI layout. Це має приходити з конфігу або з чітко описаної runtime-моделі.

2. Архітектура плагіну
Як треба

Головний клас плагіну має бути тільки bootstrap-класом:

public final class MyPlugin extends JavaPlugin {

    private PluginContainer container;

    @Override
    public void onEnable() {
        this.container = PluginContainer.create(this);
        this.container.enable();
    }

    @Override
    public void onDisable() {
        if (container != null) {
            container.disable();
        }
    }
}

У JavaPlugin не треба писати бізнес-логіку. Він має тільки:

завантажити конфіги;
створити сервіси;
зареєструвати listeners;
зареєструвати commands;
запустити scheduler tasks;
закрити ресурси на disable.
Як краще ділити код

Типова структура:

plugin/
  MyPlugin.java

config/
  ConfigService.java
  RuntimeConfig.java
  MessagesConfig.java

service/
  CooldownService.java
  PlayerDataService.java
  EconomyService.java
  TeleportService.java

listener/
  PlayerJoinListener.java
  InventoryClickListener.java
  EntityDamageListener.java

command/
  MainCommand.java
  ReloadCommand.java

gui/
  GuiService.java
  GuiDefinition.java
  GuiRenderer.java

item/
  ItemFactory.java
  ItemDefinition.java

storage/
  PlayerRepository.java
  SqlPlayerRepository.java

util/
  SchedulerFacade.java
  TextFormatter.java
Чого уникати

Погано:

public class Main extends JavaPlugin implements Listener {
    public static Main instance;

    private HashMap<Player, Integer> cooldowns = new HashMap<>();

    @EventHandler
    public void onClick(PlayerInteractEvent event) {
        // 200 lines logic here
    }
}

Чому погано:

static instance створює global state;
HashMap<Player, ...> може тримати Player object у пам’яті після виходу;
listener містить бізнес-логіку;
складно тестувати;
складно перевикористати;
складно зрозуміти, хто за що відповідає.

Краще:

public final class PlayerInteractListener implements Listener {

    private final AbilityService abilityService;

    public PlayerInteractListener(AbilityService abilityService) {
        this.abilityService = abilityService;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        abilityService.handleInteract(event.getPlayer(), event.getItem(), event.getAction());
    }
}

Listener має бути тонким. Логіка має бути в service.

3. Конфіги замість хардкоду

Paper стандартно працює з YAML-конфігами для плагінів; YAML є нативним форматом у Paper guide для plugin configuration.

Заборонено хардкодити

Не хардкодь:

назви світів;
slots у GUI;
materials;
item names;
lore;
cooldowns;
permissions;
messages;
sounds;
particles;
locations;
commands;
database credentials;
region names;
teleport delays;
feature flags;
limits;
prices;
rewards.

Погано:

if (player.getWorld().getName().equals("spawn")) {
    player.getInventory().setItem(8, new ItemStack(Material.LIME_DYE));
}

Краще:

worlds:
  lobby:
    - "spawn"
    - "hub"

hotbar:
  visibility:
    slot: 8
    enabled-material: LIME_DYE
    disabled-material: GRAY_DYE

І в коді:

if (config.worlds().isLobbyWorld(player.getWorld().getName())) {
    hotbarService.give(player);
}
Але не треба робити “конфіг заради конфігу”

Не кожна константа має бути в YAML. Наприклад, internal key для PersistentDataContainer, package name, enum value або технічна назва таблиці можуть бути константами в коді.

Правило просте:

Якщо це хоче змінювати власник сервера — це конфіг.
Якщо це технічна частина реалізації — це код.

4. Typed config, а не getString() по всьому коду

Погано:

String name = plugin.getConfig().getString("items.visibility.name");
int slot = plugin.getConfig().getInt("items.visibility.slot");

Так код швидко перетворюється на хаос. Будь-яка typo в path зламає функцію в runtime.

Краще:

public record HotbarItemConfig(
    String id,
    int slot,
    Material material,
    Component name,
    List<Component> lore,
    Optional<String> permission
) {}

І один раз при reload:

RuntimeConfig runtimeConfig = configLoader.load();
configService.replace(runtimeConfig);

Після цього весь плагін працює з typed model:

HotbarItemConfig item = configService.current().hotbar().visibilityItem();
Правило

Конфіг читається в одному місці.
Сервіси не мають знати YAML paths.

Погано:

plugin.getConfig().getString("some.deep.path")

у 30 різних класах.

Краще:

configService.current().feature().cooldown()
5. Валідація конфігів

Плагін має не “мовчки ламатися”, а нормально пояснювати, що не так.

Погано:

Material material = Material.valueOf(config.getString("material"));

Якщо там typo — буде exception без нормального пояснення.

Краще:

String rawMaterial = section.getString("material");

Material material = Material.matchMaterial(rawMaterial);
if (material == null) {
    throw new ConfigException("Invalid material '" + rawMaterial + "' at hotbar.visibility.material");
}
Треба перевіряти
чи існує material;
чи slot у межах inventory;
чи cooldown не від’ємний;
чи permission не порожній;
чи world list не порожній, якщо feature увімкнена;
чи action type відомий;
чи message існує;
чи GUI size кратний 9;
чи database config повний;
чи enum value валідний.
6. Main thread discipline

Це одне з найважливіших правил.

Paper docs прямо зазначають, що synchronous tasks виконуються на main server thread, який обробляє game logic, і все, що виконується на цьому потоці, впливає на performance сервера. Для web requests, файлів, баз даних або іншої важкої роботи треба розглядати async task.

На main thread можна
змінювати inventory;
телепортувати player;
спавнити entity;
змінювати block;
працювати з world state;
відкривати GUI;
відправляти більшість ігрових дій;
читати/міняти Bukkit/Paper об’єкти, пов’язані зі світом.
На main thread не треба
SQL-запити;
HTTP-запити;
Discord API calls;
читання великих файлів;
запис великих файлів;
serialization великих структур;
генерація великих схем;
важкий pathfinding;
масова обробка всіх chunks/entities/players;
Thread.sleep;
CompletableFuture#join;
очікування lock.
Async не означає “можна все”

Bukkit/Paper API здебільшого не thread-safe. Paper docs попереджають, що великі частини Bukkit API небезпечно використовувати з async tasks, особливо якщо метод читає або змінює world state. У BukkitScheduler Javadocs також прямо сказано, що asynchronous tasks should never access any API in Bukkit.

Правильний патерн:

CompletableFuture
    .supplyAsync(() -> repository.loadProfile(playerId), databaseExecutor)
    .thenAccept(profile -> scheduler.runTask(plugin, () -> {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) {
            return;
        }

        profileService.apply(player, profile);
    }));

Тобто:

async: база, файл, HTTP;
sync: Bukkit/Paper API;
не тримати Player у async;
перед sync apply перевірити, що player ще online.
7. Не тримати Player там, де потрібен UUID

Погано:

private final Map<Player, PlayerData> data = new HashMap<>();

Краще:

private final Map<UUID, PlayerData> data = new HashMap<>();

Player object не треба довго зберігати в maps, cooldowns, sessions, кешах. Гравець може вийти, а ти все ще тримаєш посилання.

Правило:

Для довгоживучого state використовуй UUID.
Player отримуй тільки в момент виконання дії.

Player player = Bukkit.getPlayer(uuid);
if (player == null || !player.isOnline()) {
    return;
}
8. Events: listeners мають бути легкими

Paper має окрему документацію про listeners; ignoreCancelled = true дозволяє не викликати handler, якщо event уже cancelled. Це важливо, коли твоя логіка не має працювати після cancellation іншим плагіном.

Правила для events

Добре:

@EventHandler(ignoreCancelled = true)
public void onDamage(EntityDamageByEntityEvent event) {
    combatService.handleDamage(event);
}

Погано:

@EventHandler
public void onMove(PlayerMoveEvent event) {
    // SQL query
    // scan all players
    // update scoreboard
    // save config
}

Особливо небезпечні events:

PlayerMoveEvent;
InventoryClickEvent;
EntityDamageEvent;
BlockPhysicsEvent;
ChunkLoadEvent;
EntitySpawnEvent;
PlayerInteractEvent, якщо в ньому багато перевірок.
PlayerMoveEvent

Погано:

@EventHandler
public void onMove(PlayerMoveEvent event) {
    updateRegion(event.getPlayer());
}

Це може викликатися дуже часто.

Краще:

@EventHandler(ignoreCancelled = true)
public void onMove(PlayerMoveEvent event) {
    if (event.getFrom().getBlockX() == event.getTo().getBlockX()
        && event.getFrom().getBlockY() == event.getTo().getBlockY()
        && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
        return;
    }

    regionService.handleBlockMove(event.getPlayer(), event.getTo());
}

Ще краще — debounce/throttle:

if (!moveThrottle.tryAcquire(player.getUniqueId())) {
    return;
}
9. Event priority використовувати свідомо

Не став HIGHEST всюди.

Орієнтовно:

LOWEST   - рання валідація, базове блокування
LOW      - логіка, яка має спрацювати раніше за більшість
NORMAL   - стандартна бізнес-логіка
HIGH     - реакція після базових змін
HIGHEST  - фінальне рішення перед MONITOR
MONITOR  - тільки спостереження, логування, analytics; не змінювати event

Правило:

На MONITOR не треба cancel, mutate або запускати бізнес-логіку.

10. Команди і permissions

plugin.yml містить інформацію про plugin name, version, main class, dependencies, permissions і commands; Paper docs також зазначають, що без api-version plugin може завантажуватися як legacy plugin із warning.

Для Paper-specific plugins можна використовувати paper-plugin.yml; Paper docs уточнюють, що paper-plugin.yml не є drop-in replacement для plugin.yml, хоча можна мати обидва файли в JAR.

Правила

Permissions мають бути системні й передбачувані:

permissions:
  myplugin.admin:
    default: op
  myplugin.reload:
    default: op
  myplugin.feature.fly:
    default: false

Погано:

if (player.isOp()) {
    // allow
}

Краще:

if (!sender.hasPermission("myplugin.reload")) {
    messages.noPermission(sender);
    return;
}
Команди мають перевіряти sender type

Погано:

Player player = (Player) sender;

Краще:

if (!(sender instanceof Player player)) {
    sender.sendMessage("Only players can use this command.");
    return;
}
Команди мають мати
permission check;
usage message;
tab completion;
validation аргументів;
нормальні помилки;
cooldown, якщо команда може спамитись;
async для database/web operations;
sync callback для Bukkit API.
11. Items: не порівнювати name/lore

Для custom items не треба визначати item по display name або lore.

Погано:

if (item.getItemMeta().displayName().equals(Component.text("Magic Wand"))) {
    // custom item
}

Чому погано:

гравець або інший plugin може змінити name;
локалізація зламає перевірку;
lore може змінитися;
MiniMessage/Component equality може бути неочевидним.

Краще використовувати PersistentDataContainer. Paper docs описують PDC як спосіб зберігати custom data на items, entities, block entities та інших об’єктах.

NamespacedKey key = new NamespacedKey(plugin, "item_id");

ItemMeta meta = item.getItemMeta();
meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, "visibility_toggle");
item.setItemMeta(meta);

Перевірка:

String id = item.getItemMeta()
    .getPersistentDataContainer()
    .get(key, PersistentDataType.STRING);

if (!"visibility_toggle".equals(id)) {
    return;
}

Правило:

Display name і lore — для гравця.
PersistentDataContainer — для коду.

12. GUI / Inventory правила

GUI — часте джерело багів і dupes.

Як треба
кожне GUI має мати session/context;
click перевіряє, що це саме твій inventory;
item визначається через PDC/action id;
shift-click, number keys, drag event, double click — обробляються;
pagination не перерендерює все без потреби;
async data loading не чіпає inventory напряму;
при close cleanup session.
Чого уникати

Погано:

if (event.getView().getTitle().equals("Shop")) {
    event.setCancelled(true);
}

Краще мати власний InventoryHolder або session id через service.

if (!(event.getInventory().getHolder() instanceof PluginGuiHolder holder)) {
    return;
}

Або через active sessions:

GuiSession session = guiService.session(player.getUniqueId());
if (session == null) {
    return;
}
Важливо

Обробляй:

InventoryClickEvent;
InventoryDragEvent;
InventoryCloseEvent;
shift click;
hotbar swap;
offhand swap;
number key;
double click;
drop item;
player quit while GUI open.
13. Scheduler правила
Не створюй task без ownership

Погано:

Bukkit.getScheduler().runTaskTimer(plugin, () -> {
    // something
}, 0L, 20L);

і потім забути його cancel.

Краще:

private BukkitTask task;

public void start() {
    this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
}

public void stop() {
    if (task != null) {
        task.cancel();
        task = null;
    }
}
Не запускай repeating task, якщо можна event-driven

Погано:

// every tick scan all players and check if they are in region

Краще:

слухати move event з throttle;
кешувати region state;
оновлювати тільки при зміні block position;
робити periodic validation рідко, наприклад раз на 5–30 секунд.
Не використовуй async як “магічну оптимізацію”

Async корисний для I/O.
Async небезпечний для Bukkit API.

Правильна модель:

async: load/save/query/calculate
sync: apply to player/world/inventory/entity
14. База даних і файли
Заборонено на main thread
connection.prepareStatement(...).executeQuery();
repository.save(...), якщо всередині SQL;
Files.readString(...) для великих файлів;
YamlConfiguration#save(...) під час gameplay;
HTTP request;
Discord webhook.
Правильний підхід
окремий ExecutorService для storage;
connection pool;
repository layer;
DTO/snapshot перед async save;
sync apply після async load.

Приклад:

public void save(Player player) {
    UUID uuid = player.getUniqueId();
    PlayerSnapshot snapshot = snapshotService.create(player);

    CompletableFuture.runAsync(() -> repository.save(uuid, snapshot), storageExecutor)
        .exceptionally(error -> {
            logger.log(Level.SEVERE, "Failed to save player " + uuid, error);
            return null;
        });
}

Не передавай Player в async save. Передавай snapshot.

15. State management
Добре
private final Map<UUID, PlayerSession> sessions = new ConcurrentHashMap<>();

Але ConcurrentHashMap не означає, що вся логіка автоматично thread-safe. Якщо весь доступ тільки з main thread — звичайний HashMap може бути нормальним, але треба це явно тримати як invariant.

Правило

Для кожного service має бути зрозуміло:

Thread model:
- accessed only on main thread
- accessed from async storage thread
- accessed from both, protected by ...

Можна навіть писати comment:

// Main-thread only.
private final Map<UUID, CombatState> combatStates = new HashMap<>();
16. Lifecycle: enable, disable, reload
onEnable

Має:

завантажити config;
провалідувати config;
створити services;
зареєструвати listeners;
зареєструвати commands;
запустити tasks;
підключитися до storage;
вивести короткий startup log.
onDisable

Має:

cancel tasks;
unregister listeners/channels, якщо потрібно;
save online player data;
close database pool;
shutdown executors;
clear sessions;
не залишати async tasks, які потім чіпають disabled plugin.

Погано:

@Override
public void onDisable() {
    // empty
}
Reload

Не покладайся на /reload. Краще мати власний:

/myplugin reload

Reload має:

завантажити новий config;
провалідувати його;
якщо валідний — atomically replace runtime config;
якщо невалідний — залишити старий config активним;
перерендерити тільки те, що потрібно.

Погано:

reloadConfig();

і все.

Краще:

ReloadResult result = configService.reload();
if (!result.success()) {
    messages.reloadFailed(sender, result.errors());
    return;
}

runtimeRefreshService.refreshOnlinePlayers();
17. Messages і MiniMessage

Не тримай тексти в коді.

Погано:

player.sendMessage(ChatColor.RED + "No permission!");

Краще:

messages:
  no-permission: "<red>You don't have permission."
  reload-success: "<green>Plugin reloaded successfully."

І в коді:

messages.send(player, "no-permission");

MiniMessage — нормальний сучасний формат для Adventure components; Paper має документацію по MiniMessage API.

Правила
messages у config;
placeholders централізовано;
не змішувати ChatColor і Adventure;
не парсити MiniMessage у hot path, якщо можна закешувати;
user input не вставляти в MiniMessage без escaping, якщо користувач не trusted.
18. Permissions і feature gates

Кожна функція, яка може давати перевагу або адмін-доступ, має мати permission.

Погано:

if (command.equals("fly")) {
    player.setAllowFlight(true);
}

Краще:

if (!player.hasPermission("myplugin.fly")) {
    messages.noPermission(player);
    return;
}
Permission naming

Добре:

myplugin.admin
myplugin.reload
myplugin.fly
myplugin.gui.shop
myplugin.bypass.cooldown
myplugin.bypass.region

Погано:

admin
reload
vip
use

Permission nodes мають бути namespaced.

19. Не використовувати NMS без крайньої потреби

Для Purpur/Paper-плагіну правило таке:

Спочатку Bukkit API.
Якщо не вистачає — Paper API.
Якщо не вистачає — Purpur API.
NMS/reflection — тільки як останній варіант.

NMS:

ламається між версіями;
ускладнює підтримку;
вимагає version adapters;
погано тестується;
часто має API-аналог у Paper/Purpur.

Якщо все ж треба NMS:

nms/
  VersionAdapter.java
  v1_20_R1/
    VersionAdapter_1_20_R1.java

І решта коду не має знати про NMS.

20. Purpur-specific API

Оскільки ти працюєш на Purpur, можна використовувати Purpur API, але не треба розмазувати його по всьому проекту.

Погано:

// Purpur-specific calls in listeners, services, commands, GUI, storage everywhere

Краще:

public interface PlatformFeatures {
    boolean isAfk(Player player);
}
public final class PurpurPlatformFeatures implements PlatformFeatures {
    @Override
    public boolean isAfk(Player player) {
        return player.isAfk(); // умовний Purpur-specific приклад
    }
}

Тоді, якщо API зміниться, ти міняєш один adapter, а не 50 класів.

21. Performance rules
Не роби повний rebuild, якщо можна point update

Погано:

refreshAllPlayers();

після зміни одного значення.

Краще:

refreshPlayer(player);

Ще краще:

refreshPlayerSlot(player, slot);
Не скануй усе без потреби

Погано:

for (World world : Bukkit.getWorlds()) {
    for (Entity entity : world.getEntities()) {
        // every tick
    }
}

Краще:

кешуй потрібні entity UUID;
працюй event-driven;
роби batch processing;
розбивай роботу по ticks;
використовуй spatial filtering;
не запускай heavy loop кожен tick.
Не алокуй зайве в hot path

Hot path — це код, який виконується дуже часто:

move event;
damage event;
interact event;
inventory click;
repeating tasks;
scoreboard updates;
actionbar/bossbar updates.

У hot path не треба:

парсити config;
створювати багато Component;
робити regex;
читати YAML;
створювати нові великі списки;
робити stream chain, якщо це дуже частий код;
логувати кожну дію.
22. Cooldowns і anti-spam

Будь-яка дія, яку гравець може спамити, має мати cooldown або debounce.

Це стосується:

GUI clicks;
hotbar items;
commands;
teleports;
particles;
sounds;
visibility toggle;
server selector;
database-trigger actions;
chat-trigger actions.

Приклад:

public final class CooldownService {

    private final Map<UUID, Long> cooldowns = new HashMap<>();

    public boolean tryAcquire(UUID uuid, Duration cooldown) {
        long now = System.currentTimeMillis();
        long nextAllowed = cooldowns.getOrDefault(uuid, 0L);

        if (now < nextAllowed) {
            return false;
        }

        cooldowns.put(uuid, now + cooldown.toMillis());
        return true;
    }

    public void clear(UUID uuid) {
        cooldowns.remove(uuid);
    }
}

На PlayerQuitEvent:

cooldownService.clear(player.getUniqueId());
23. Error handling

Не ковтай exceptions.

Погано:

try {
    doSomething();
} catch (Exception ignored) {
}

Краще:

try {
    doSomething();
} catch (Exception exception) {
    logger.log(Level.SEVERE, "Failed to execute shop action for " + player.getUniqueId(), exception);
    messages.send(player, "error.generic");
}
Логи мають бути корисні

Погано:

Error!

Краще:

Failed to load menu 'shop': invalid material 'DIAMONDD' at menus.shop.items.buy-button.material
24. Безпека

Не довіряй:

command args;
chat input;
signs;
book text;
item names;
config commands, якщо config може редагувати не trusted людина;
placeholders;
database values;
permissions із зовнішніх джерел без перевірки.
Особливо небезпечно
Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commandFromConfig);

Це допустимо тільки якщо:

config trusted;
command явно allowlisted;
placeholders escaped;
є логування;
є permission/context check;
немає player-controlled raw input.

Краще мати typed actions:

actions:
  - type: TELEPORT
    world: spawn
    x: 0
    y: 80
    z: 0
  - type: MESSAGE
    message: "<green>Welcome!"

А не:

actions:
  - "op %player%"
25. Storage і player data
Не зберігай player name як primary key

Погано:

SELECT * FROM players WHERE name = ?

Краще:

SELECT * FROM players WHERE uuid = ?

Name може змінюватися. UUID — стабільний ідентифікатор.

Не зберігай усе в одному YAML, якщо даних багато

YAML нормальний для config.
YAML поганий як database для великої кількості player data.

Для production:

SQLite — маленький сервер;
MySQL/MariaDB/PostgreSQL — network/multi-server;
Redis — cache/pubsub, але не основне сховище без persistence strategy.
26. ItemStack і mutation

ItemStack краще не перевикористовувати як mutable shared object.

Погано:

private final ItemStack menuItem = createItem();

public ItemStack getMenuItem() {
    return menuItem;
}

Хтось може змінити meta, amount, lore.

Краще:

public ItemStack createMenuItem(Player player) {
    ItemStack item = template.clone();
    // apply player-specific data
    return item;
}

Правило:

Якщо віддаєш ItemStack назовні — подумай, чи потрібен clone.

27. Dependency management

Для Paper/Purpur API зазвичай використовують compileOnly, бо API вже є на сервері.

Для сторонніх бібліотек:

shade у plugin jar;
relocate package, якщо бібліотека популярна;
не тягни зайві heavy dependencies;
не використовуй snapshot dependencies без причини;
lock versions;
перевіряй license.

Погано:

plugin A shades guava
plugin B shades іншу guava
classloader conflict

Relocate допомагає уникати конфліктів.

28. Version compatibility

Не намагайся “підтримати все від 1.8 до 1.21” одним неохайним кодом.

Краще:

чітко вказати supported versions;
використовувати Paper API target version;
мати adapters для version-specific логіки;
не використовувати reflection хаотично;
не ловити помилки тільки в runtime.

У plugin.yml треба вказувати api-version, щоб сервер не вважав plugin legacy. Paper docs зазначають, що без цього буде warning.

29. Testing checklist

Перед release перевіряй:

Lifecycle
server start;
plugin enable;
plugin disable;
restart;
plugin reload;
invalid config;
missing config section;
database unavailable.
Player flow
join;
quit;
reconnect;
death;
respawn;
world change;
teleport;
vanish/spectator, якщо актуально;
permission change.
GUI/items
click;
shift-click;
drag;
hotbar swap;
number key;
drop;
close;
spam click;
click with lag;
reload while GUI open.
Async
player quits while database load is running;
plugin disables while async task is running;
database error;
timeout;
duplicate requests;
race condition on reconnect.
Performance
1 player;
10 players;
50 players;
spam commands;
spam events;
timings/profiler check;
memory after 30–60 minutes.
30. Code style rules
Варто використовувати
final fields;
constructor injection;
small classes;
records для immutable config/data;
enums для action types;
UUID замість Player у storage/state;
Duration замість raw milliseconds;
NamespacedKey constants;
Optional для return value, але не фанатично;
clear package structure;
meaningful names.
Уникати
god classes;
static mutable state;
public fields;
magic numbers;
magic strings;
business logic у listeners;
business logic у commands;
NMS без adapter;
SQL у event handler;
YAML read/write у gameplay;
Thread.sleep;
join() на main thread;
catch (Exception ignored);
Bukkit.getOnlinePlayers() кожен tick без причини;
PlayerMoveEvent без фільтрації;
порівняння item по name/lore;
isOp() замість permissions;
rebuild all замість point update.
31. Хороший стандарт для service

Приклад нормального service:

public final class VisibilityService {

    private final Map<UUID, VisibilityMode> modes = new HashMap<>();
    private final VisibilityConfig config;

    public VisibilityService(VisibilityConfig config) {
        this.config = config;
    }

    public VisibilityMode mode(UUID playerId) {
        return modes.getOrDefault(playerId, config.defaultMode());
    }

    public VisibilityMode toggle(UUID playerId) {
        VisibilityMode next = mode(playerId).toggle();
        modes.put(playerId, next);
        return next;
    }

    public void clear(UUID playerId) {
        modes.remove(playerId);
    }
}

Що тут добре:

немає JavaPlugin;
немає Bukkit API;
можна тестувати unit tests;
state по UUID;
config typed;
відповідальність вузька.
32. Хороший стандарт для listener
public final class VisibilityListener implements Listener {

    private final VisibilityHotbarService hotbarService;

    public VisibilityListener(VisibilityHotbarService hotbarService) {
        this.hotbarService = hotbarService;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();

        if (!hotbarService.isVisibilityItem(event.getItem())) {
            return;
        }

        event.setCancelled(true);
        hotbarService.toggle(player);
    }
}

Що добре:

listener тільки маршрутизує;
немає config parsing;
немає SQL;
немає великої логіки;
є early returns;
є ignoreCancelled.
33. Хороший стандарт для config-driven item
items:
  visibility:
    slot: 8
    permission: ""
    states:
      visible:
        material: LIME_DYE
        name: "<green>Players Visible"
        lore:
          - "<gray>Right-click to hide players"
      hidden:
        material: GRAY_DYE
        name: "<red>Players Hidden"
        lore:
          - "<gray>Right-click to show players"

У коді:

public ItemStack createVisibilityItem(Player player, VisibilityMode mode) {
    ItemDefinition definition = config.items().visibility().state(mode);

    ItemStack item = new ItemStack(definition.material());
    ItemMeta meta = item.getItemMeta();

    meta.displayName(definition.name());
    meta.lore(definition.lore());
    meta.getPersistentDataContainer().set(itemIdKey, PersistentDataType.STRING, "visibility");

    item.setItemMeta(meta);
    return item;
}
34. Code review checklist

Це можна прямо використовувати як checklist.

Architecture
Чи немає god class?
Чи listener тонкий?
Чи command тонкий?
Чи business logic у service?
Чи залежності передаються через constructor?
Чи немає зайвого static state?
Config
Чи немає magic strings/numbers?
Чи configurable те, що має змінювати admin?
Чи config validated?
Чи є зрозумілі errors?
Чи runtime config immutable?
Чи reload atomic?
Threading
Чи немає SQL/HTTP/file I/O на main thread?
Чи async не чіпає Bukkit API?
Чи після async перевіряється player != null && player.isOnline()?
Чи немає join()/get() на main thread?
Чи tasks cancel on disable?
Events
Чи є ignoreCancelled = true, де потрібно?
Чи priority виправданий?
Чи немає heavy logic у hot events?
Чи PlayerMoveEvent фільтрує block movement?
Чи event не робить full scan без причини?
Items/GUI
Чи custom items мають PDC marker?
Чи немає порівняння по name/lore?
Чи оброблено shift-click/drag/number key?
Чи GUI має session/holder?
Чи немає full rerender без потреби?
Storage
Чи player data по UUID?
Чи save/load async?
Чи є error handling?
Чи є shutdown executor/pool?
Чи не передається Player в async?
Performance
Чи немає loops по всіх players/entities/chunks кожен tick?
Чи немає зайвих allocations у hot path?
Чи є cooldown/debounce?
Чи використано point update замість full rebuild?
Чи є profiling/timings для важких features?
35. Короткий “закон” для твого стилю розробки

Я б сформулював стандарт так:

1. Main class only bootstraps.
2. Listener only listens.
3. Command only parses and delegates.
4. Service owns business logic.
5. Config is typed, validated, immutable at runtime.
6. No hardcoded gameplay values.
7. No Bukkit API from async threads.
8. No database/file/network work on main thread.
9. No Player references in long-lived state; use UUID.
10. No item identification by name/lore; use PersistentDataContainer.
11. No full rebuild if point update is enough.
12. No silent catch.
13. No NMS unless isolated behind adapter.
14. No reload without validation and rollback.
15. No feature without permission, cooldown, and edge-case handling.

Definition of Done для нової фічі
Коли ти додаєш нову фічу, вона не готова, поки не має всього необхідного:

config — налаштування в config.yml, щоб адмін міг змінити поведінку
validation — перевірка вводу (чи правильні аргументи команди, чи валідні дані)
permissions — права доступу (хто може використовувати цю фічу)
messages — всі повідомлення винесені в messages.yml, а не захардкоджені
cooldown/debounce — якщо фіча може спамитись, додай затримку між викликами
reload behavior — що станеться, якщо адмін зробить /reload? Фіча має коректно перезавантажитись
edge cases — що буде, якщо гравець офлайн? Якщо сервер порожній? Якщо дані пошкоджені?
logs — логування важливих подій (помилки, старт/стоп, критичні операції)
tests/checklist — хоча б мануальний чеклист, що ти перевірив перед релізом
Plugin messaging / Velocity contract
Коли твій плагін спілкується через Velocity (proxy), треба чітко домовитись про протокол:

channel names — які канали використовуєш (наприклад, myplugin:main)
protocol version — щоб старий плагін на одному сервері не зламав новий на іншому
request id — кожен запит має унікальний ID, щоб знати, яка відповідь до якого запиту
timeout — скільки чекати на відповідь (наприклад, 5 секунд), щоб не зависнути назавжди
stale response handling — що робити, якщо відповідь прийшла через 10 хвилин (ігнорувати)
validation payload — перевіряти, що дані в повідомленні валідні, а не просто десеріалізувати сліпо
fallback — якщо proxy не відповів, що робити? (локальний кеш, помилка, дефолтне значення)
Config schema versioning і migrations
Коли ти змінюєш структуру config.yml, старі конфіги можуть зламатись:

config-version: 2 — в конфігу пиши версію, щоб знати, чи він старий
backup старого config — перед міграцією зроби backup (config.yml.backup)
migration notes — в консолі напиши, що саме змінилось
deprecation старих полів — якщо поле застаріло, попереди в логах, але поки що підтримуй
зрозуміла помилка — якщо конфіг занадто старий і міграція неможлива, скажи адміну, що робити
External integrations
Коли інтегруєшся з іншими плагінами (Vault, PlaceholderAPI, WorldGuard, LuckPerms, Velocity):

через adapter/service — не викликай їх API напряму по всьому коду, зроби один клас-адаптер
optional dependency — плагін має працювати, навіть якщо Vault немає
graceful fallback — якщо PlaceholderAPI відсутній, просто не розширюй плейсхолдери, а не крашся
не розмазувати API — всі виклики Vault тільки через VaultService, а не в 20 різних класах
Observability / diagnostics
Щоб легко дебажити проблеми:

debug mode — в конфігу debug: true, щоб бачити детальні логи
startup summary — при старті виведи коротко: що завантажилось, які інтеграції активні, скільки даних
/plugin diagnostics — команда, яка показує стан плагіна (кеш, з'єднання, статистику)
логи з context — не просто "Error loading data", а "Error loading data for player Steve from database"
counters — лічильники: скільки запитів до proxy, скільки кеш-хітів, скільки помилок
без log spam — не логуй кожен тік, тільки важливі події
Nullability і immutable contracts
Щоб уникнути NullPointerException і багів:

не повертати null — замість return null краще return Optional.empty() або return Collections.emptyList()
не віддавати mutable колекції — якщо повертаєш List, зроби Collections.unmodifiableList(), щоб ззовні не змінили
@NotNull/@Nullable — анотації, щоб IDE підказувала, чи може бути null
Time / cooldown correctness
Для вимірювання часу:

System.currentTimeMillis() — це реальний час, який може змінитись (адмін перевів годинник назад)
System.nanoTime() — монотонний час, який завжди йде вперед, краще для cooldown/elapsed time
Clock/Ticker — абстракція, щоб можна було мокати час в тестах
Build/release gates
Перед тим, як випустити новий реліз:

mvn test — запусти тести, щоб нічого не зламалось
clean package — зроби чистий білд, щоб не було старих артефактів
перевірка shaded/relocated deps — якщо ти shade бібліотеки, перевір, що вони relocate (щоб не конфліктували з іншими плагінами)
jar smoke test — закинь jar на чистий тестовий сервер і перевір, що він стартує
version bump — збільш версію в pom.xml і plugin.yml
changelog — напиши, що змінилось в цій версії