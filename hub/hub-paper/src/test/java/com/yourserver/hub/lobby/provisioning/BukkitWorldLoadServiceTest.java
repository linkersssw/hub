package com.yourserver.hub.lobby.provisioning;

import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BukkitWorldLoadServiceTest {
    @Test
    void loadsWorldImmediatelyWhenAlreadyOnMainThread() {
        AtomicInteger scheduled = new AtomicInteger();
        AtomicInteger loaded = new AtomicInteger();
        BukkitWorldLoadService service = new BukkitWorldLoadService(
                () -> true,
                task -> scheduled.incrementAndGet(),
                worldName -> {
                    loaded.incrementAndGet();
                    return world(worldName);
                }
        );

        ProvisioningResult result = service.loadWorld("tntrun-lobby-1").join();

        assertEquals(ProvisioningStatus.LOADED, result.status());
        assertEquals(0, scheduled.get());
        assertEquals(1, loaded.get());
    }

    @Test
    void schedulesWorldLoadWhenCalledOffMainThread() {
        AtomicInteger scheduled = new AtomicInteger();
        AtomicReference<Runnable> scheduledTask = new AtomicReference<>();
        AtomicInteger loaded = new AtomicInteger();
        BukkitWorldLoadService service = new BukkitWorldLoadService(
                () -> false,
                task -> {
                    scheduled.incrementAndGet();
                    scheduledTask.set(task);
                },
                worldName -> {
                    loaded.incrementAndGet();
                    return world(worldName);
                }
        );

        CompletableFuture<ProvisioningResult> result = service.loadWorld("tntrun-lobby-1");

        assertEquals(1, scheduled.get());
        assertEquals(0, loaded.get());
        assertFalse(result.isDone());

        scheduledTask.get().run();

        assertEquals(ProvisioningStatus.LOADED, result.join().status());
        assertEquals(1, loaded.get());
    }

    @Test
    void nullWorldLoadResultFails() {
        BukkitWorldLoadService service = new BukkitWorldLoadService(
                () -> true,
                Runnable::run,
                worldName -> null
        );

        ProvisioningResult result = service.loadWorld("tntrun-lobby-1").join();

        assertEquals(ProvisioningStatus.FAILED_LOAD, result.status());
    }

    @Test
    void thrownWorldLoadExceptionFailsWithoutLeakingFutureException() {
        BukkitWorldLoadService service = new BukkitWorldLoadService(
                () -> true,
                Runnable::run,
                worldName -> {
                    throw new IllegalStateException("boom");
                }
        );

        ProvisioningResult result = service.loadWorld("tntrun-lobby-1").join();

        assertEquals(ProvisioningStatus.FAILED_LOAD, result.status());
        assertTrue(result.message().contains("boom"));
    }

    @Test
    void schedulerFailureCompletesAsFailedLoad() {
        BukkitWorldLoadService service = new BukkitWorldLoadService(
                () -> false,
                task -> {
                    throw new IllegalStateException("scheduler down");
                },
                this::world
        );

        ProvisioningResult result = service.loadWorld("tntrun-lobby-1").join();

        assertEquals(ProvisioningStatus.FAILED_LOAD, result.status());
        assertTrue(result.message().contains("scheduler down"));
    }

    @Test
    void blankWorldNameFailsWithoutScheduling() {
        AtomicInteger scheduled = new AtomicInteger();
        BukkitWorldLoadService service = new BukkitWorldLoadService(
                () -> false,
                task -> scheduled.incrementAndGet(),
                this::world
        );

        ProvisioningResult result = service.loadWorld(" ").join();

        assertEquals(ProvisioningStatus.FAILED_LOAD, result.status());
        assertEquals(0, scheduled.get());
    }

    private World world(String name) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName", "toString" -> name;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }
}
