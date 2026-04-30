package com.yourserver.hub.reload;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ReloadReconciliationServiceTest {
    @Test
    void successfulReloadRefreshesLobbyRegistryAfterProxySyncAndReconcilesPlayers() {
        AtomicInteger order = new AtomicInteger();
        AtomicInteger proxyOrder = new AtomicInteger();
        AtomicInteger lobbyRefreshOrder = new AtomicInteger();
        AtomicInteger protectionReloads = new AtomicInteger();
        AtomicInteger visibilityReloads = new AtomicInteger();
        AtomicInteger visibilityApplications = new AtomicInteger();
        AtomicInteger hotbarResyncs = new AtomicInteger();
        Player lobbyPlayer = player("lobby");
        Player nonLobbyPlayer = player("world");

        ReloadReconciliationService service = service(
                () -> proxyOrder.set(order.incrementAndGet()),
                () -> lobbyRefreshOrder.set(order.incrementAndGet()),
                () -> List.of(lobbyPlayer, nonLobbyPlayer),
                player -> false,
                protectionReloads::incrementAndGet,
                visibilityReloads::incrementAndGet,
                player -> visibilityApplications.incrementAndGet(),
                player -> player == lobbyPlayer,
                player -> hotbarResyncs.incrementAndGet()
        );

        ReloadReconciliationSummary summary = service.handleSuccessfulReload(12L);

        assertEquals(1, proxyOrder.get());
        assertEquals(2, lobbyRefreshOrder.get());
        assertEquals(1, protectionReloads.get());
        assertEquals(1, visibilityReloads.get());
        assertEquals(2, visibilityApplications.get());
        assertEquals(1, hotbarResyncs.get());
        assertEquals(2, summary.onlinePlayers());
        assertEquals(1, summary.lobbyPlayersReconciled());
        assertEquals(1, service.successfulReloadCount());
    }

    @Test
    void failedReloadDoesNotRefreshLobbyRegistryOrReconcilePlayers() {
        AtomicInteger proxySyncs = new AtomicInteger();
        AtomicInteger lobbyRefreshes = new AtomicInteger();
        AtomicInteger onlineReads = new AtomicInteger();
        AtomicInteger hotbarResyncs = new AtomicInteger();

        ReloadReconciliationService service = service(
                proxySyncs::incrementAndGet,
                lobbyRefreshes::incrementAndGet,
                () -> {
                    onlineReads.incrementAndGet();
                    return List.of(player("lobby"));
                },
                player -> false,
                () -> {
                },
                () -> {
                },
                player -> {
                },
                player -> true,
                player -> hotbarResyncs.incrementAndGet()
        );

        service.handleFailedReload(5L, 3);

        assertEquals(0, proxySyncs.get());
        assertEquals(0, lobbyRefreshes.get());
        assertEquals(0, onlineReads.get());
        assertEquals(0, hotbarResyncs.get());
        assertEquals(1, service.failedReloadCount());
    }

    @Test
    void initializeCurrentRuntimeDoesNotRefreshLobbyRegistry() {
        AtomicInteger proxySyncs = new AtomicInteger();
        AtomicInteger lobbyRefreshes = new AtomicInteger();

        ReloadReconciliationService service = service(
                proxySyncs::incrementAndGet,
                lobbyRefreshes::incrementAndGet,
                List::of,
                player -> false,
                () -> {
                },
                () -> {
                },
                player -> {
                },
                player -> false,
                player -> {
                }
        );

        service.initializeCurrentRuntime();

        assertEquals(1, proxySyncs.get());
        assertEquals(0, lobbyRefreshes.get());
    }

    private ReloadReconciliationService service(Runnable proxySync, Runnable lobbyRefresh,
                                                Supplier<List<Player>> onlinePlayers,
                                                java.util.function.Function<Player, Boolean> closeMenuIfOpen,
                                                Runnable protectionReload,
                                                Runnable visibilityReload,
                                                java.util.function.Consumer<Player> applyVisibility,
                                                java.util.function.Predicate<Player> lobbyPlayer,
                                                java.util.function.Consumer<Player> resyncHotbar) {
        return new ReloadReconciliationService(
                proxySync,
                lobbyRefresh,
                onlinePlayers,
                closeMenuIfOpen,
                protectionReload,
                visibilityReload,
                applyVisibility,
                lobbyPlayer,
                resyncHotbar,
                ignored -> {
                }
        );
    }

    private Player player(String name) {
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName", "toString" -> name;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }
}
