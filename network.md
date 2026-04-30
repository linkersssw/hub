# Звіт по мережі Minecraft серверів

Дата оновлення: 2026-04-26  
Перевірені папки:

- `E:\production_plugins`
- `E:\server`

## Короткий висновок

Мережа після міграції працює правильно: є Velocity proxy, Hub сервер і backend `lobby-tntrun`. Плагіни `hub-paper` і `network-velocity` у версії `0.1.1-SNAPSHOT` зібрані та задеплоєні.

Після Phase 1 config cleanup:

- `survival` прибрано з Velocity config, runtime Hub menu і source default menu.
- TNT Run target всюди вирівняно на `lobby-tntrun`.
- Новий `hub-paper-0.1.1-SNAPSHOT.jar` задеплоєно в `E:\server\hub\plugins`.
- Embedded default menu всередині Hub jar теж має `server: lobby-tntrun`.

## 1. Архітектура мережі

Схема:

```text
Гравець
  -> Velocity proxy: 0.0.0.0:28000
      -> Hub: 127.0.0.1:26001
      -> lobby-tntrun: 127.0.0.1:26002
```

Сервери:

1. Velocity
   - Runtime path: `E:\server\velocity`
   - Jar: `velocity.jar`
   - Version from log: `Velocity 3.5.0-SNAPSHOT`
   - Public/listen port: `28000`

2. Hub
   - Runtime path: `E:\server\hub`
   - Jar: `server.jar`
   - Version from log: `Purpur 1.21.11-2568`
   - API: `1.21.11-R0.1-SNAPSHOT`
   - Backend port: `26001`
   - Plugin: `hub-paper-0.1.1-SNAPSHOT.jar`

3. lobby-tntrun
   - Runtime path: `E:\server\lobby-tntrun`
   - Jar: `server.jar`
   - Version from log: `Purpur 1.21.11-2568`
   - API: `1.21.11-R0.1-SNAPSHOT`
   - Backend port: `26002`
   - Gameplay plugin: not installed yet

## 2. Velocity config

File:

```text
E:\server\velocity\velocity.toml
```

Important values:

```text
bind = 0.0.0.0:28000
online-mode = false
player-info-forwarding-mode = modern
forwarding-secret-file = forwarding.secret
bungee-plugin-message-channel = true
```

Registered backend servers:

```text
hub = 127.0.0.1:26001
lobby-tntrun = 127.0.0.1:26002
```

First login target:

```text
try = hub
```

Current state:

- `survival` is no longer present in active Velocity config.
- `lobby-tntrun` is the only game target currently used by Hub menu.

## 3. Hub config

Runtime config folder:

```text
E:\server\hub\plugins\Hub
```

Important files:

- `config.yml`
- `items.yml`
- `messages.yml`
- `data.yml`
- `menus\server_selector.yml`

Proxy connect:

```text
proxy.mode = VELOCITY
proxy.channel = hub:connect
request-timeout-ms = 5000
connect-cooldown-ms = 2000
fallback.enabled = false
```

Hub menu after Phase 1:

```text
Menu: server_selector
Visible target: TNT Run
Server id: lobby-tntrun
Slot: 13
```

There is no active `survival` button anymore.

Hub hotbar:

- Slot `4`: opens server selector.
- Slot `8`: toggles player visibility.
- Managed hotbar items are locked.

Hub features enabled:

- teleport on join
- teleport on respawn
- void rescue
- heal/feed/extinguish on join
- clear inventory on join
- Adventure gamemode on join
- lobby protection
- player visibility toggle
- proxy connect through Velocity

## 4. Hub and Velocity integration

Source projects:

```text
E:\production_plugins\hub
E:\production_plugins\network-core
```

Modules:

- `hub-paper`
- `network-shared`
- `network-velocity`

Shared classes:

- `ProxyChannels`
- `ProxyConnectRequest`
- `ProxyConnectResponse`
- `ProxyConnectStatus`
- `ProxyTransportCodec`

Active plugin channel:

```text
hub:connect
```

How connect works:

1. Player clicks TNT Run in Hub menu.
2. Hub sends a `ProxyConnectRequest` over `hub:connect`.
3. `network-velocity` receives the request.
4. Velocity checks the target server id.
5. Velocity connects the player to `lobby-tntrun`.
6. Velocity sends a response back to Hub.

## 5. Runtime plugins

Velocity plugins:

```text
E:\server\velocity\plugins\network-velocity-0.1.1-SNAPSHOT.jar
```

Velocity plugin metadata:

```text
id = network-velocity
name = Network Velocity Core
version = 0.1.1-SNAPSHOT
main = com.yourserver.network.velocity.NetworkVelocityPlugin
```

Hub plugins:

```text
E:\server\hub\plugins\hub-paper-0.1.1-SNAPSHOT.jar
```

Hub plugin metadata:

```text
name = Hub
version = 0.1.1-SNAPSHOT
main = com.yourserver.hub.HubPlugin
api-version = 1.21
```

lobby-tntrun plugins:

```text
No custom gameplay plugin jar installed yet.
```

## 6. Current known issues

### 1. Server Status Display is still missing

This is the main remaining production UX improvement.

Current behavior:

- Hub menu shows TNT Run button.
- It does not show if `lobby-tntrun` is online or offline.
- If `lobby-tntrun` is stopped, player learns it only after clicking.

Planned fix is documented in:

```text
E:\production_plugins\networkProve.md
```

### 2. lobby-tntrun has no gameplay plugin yet

The backend server exists and is registered in Velocity, but it is currently a plain Purpur server.

If the goal is a real TNT Run mode, a TNT Run plugin or custom game mode still needs to be installed there.

### 3. Backend ports should be protected

Velocity and backend servers use offline/proxy mode.

Recommended:

- Players should join only through Velocity port `28000`.
- Backend ports `26001` and `26002` should not be directly reachable from the internet.

### 4. PlaceholderAPI is enabled in Hub config but not installed

Hub config has:

```text
placeholders.placeholderapi = true
```

But `PlaceholderAPI.jar` is not installed in Hub plugins.

This is not critical because Hub uses it as optional/soft dependency. Install PlaceholderAPI only if you plan to use placeholders in messages or menus.

### 5. Non-critical log warnings

Purpur logs contain Windows OSHI/performance counter warnings.

These are not plugin errors.

Velocity/Paper also warn about offline mode. This is expected for proxy networks, but backend ports must be protected.

## 7. Final notes

Current plugin/source/build state is good.

Resolved in Phase 1:

- `survival` removed from active configs.
- `tntrun-lobby` removed from active configs.
- `lobby-tntrun` is now the consistent target in Velocity, runtime Hub menu, source default menu, and embedded Hub jar default menu.

Next useful improvement:

- Implement server status display in Hub menu using Velocity as the source of truth.
