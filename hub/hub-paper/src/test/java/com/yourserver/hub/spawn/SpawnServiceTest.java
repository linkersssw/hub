package com.yourserver.hub.spawn;

import com.yourserver.hub.config.model.SpawnData;
import com.yourserver.hub.config.model.SpawnLocation;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SpawnServiceTest {
    @Test
    void globalSpawnStillPowersOldHubFlow() {
        World world = world("hub", null);
        SpawnService service = service(new SpawnData(Optional.of(spawn("hub", 1.0D))), Map.of("hub", world));

        Optional<Location> spawn = service.getSpawn();

        assertTrue(spawn.isPresent());
        assertTrue(service.hasSpawn());
        assertEquals("hub", spawn.get().getWorld().getName());
        assertEquals(1.0D, spawn.get().getX());
    }

    @Test
    void perWorldSpawnIsResolvedByWorldName() {
        World world = world("tntrun-lobby-1", null);
        SpawnService service = service(
                new SpawnData(Optional.empty(), Map.of("tntrun-lobby-1", spawn("tntrun-lobby-1", 5.0D))),
                Map.of("tntrun-lobby-1", world)
        );

        Optional<Location> spawn = service.getSpawn("TNTRUN-LOBBY-1");

        assertTrue(spawn.isPresent());
        assertEquals("tntrun-lobby-1", spawn.get().getWorld().getName());
        assertEquals(5.0D, spawn.get().getX());
    }

    @Test
    void unknownWorldSpawnReturnsEmpty() {
        SpawnService service = service(new SpawnData(Optional.empty()), Map.of());

        assertFalse(service.getSpawn("missing").isPresent());
    }

    @Test
    void getSpawnOrWorldSpawnPrefersPerWorldSpawn() {
        World world = world("arena", new Location(null, 99.0D, 80.0D, 99.0D));
        SpawnService service = service(
                new SpawnData(Optional.empty(), Map.of("arena", spawn("arena", 7.0D))),
                Map.of("arena", world)
        );

        Location resolved = service.getSpawnOrWorldSpawn(world);

        assertNotNull(resolved);
        assertEquals(7.0D, resolved.getX());
    }

    @Test
    void getSpawnOrWorldSpawnFallsBackToBukkitWorldSpawn() {
        World world = world("arena", null);
        Location worldSpawn = new Location(world, 20.0D, 70.0D, 20.0D);
        world = world("arena", worldSpawn);
        SpawnService service = service(new SpawnData(Optional.empty()), Map.of("arena", world));

        Location resolved = service.getSpawnOrWorldSpawn(world);

        assertSame(worldSpawn, resolved);
    }

    @Test
    void getSpawnOrWorldSpawnFallsBackToGlobalWhenWorldSpawnFails() {
        World world = worldThrowingSpawn("arena");
        World hub = world("hub", null);
        SpawnService service = service(new SpawnData(Optional.of(spawn("hub", 3.0D))),
                Map.of("arena", world, "hub", hub));

        Location resolved = service.getSpawnOrWorldSpawn(world);

        assertNotNull(resolved);
        assertEquals("hub", resolved.getWorld().getName());
        assertEquals(3.0D, resolved.getX());
    }

    @Test
    void getSpawnOrWorldSpawnDoesNotUseGlobalWhenPerWorldSpawnExists() {
        World arena = world("arena", null);
        World hub = world("hub", null);
        SpawnService service = service(
                new SpawnData(Optional.of(spawn("hub", 3.0D)), Map.of("arena", spawn("arena", 9.0D))),
                Map.of("arena", arena, "hub", hub)
        );

        Location resolved = service.getSpawnOrWorldSpawn(arena);

        assertNotNull(resolved);
        assertEquals("arena", resolved.getWorld().getName());
        assertEquals(9.0D, resolved.getX());
    }

    @Test
    void getSpawnOrWorldSpawnReturnsNullWhenNothingIsAvailable() {
        World world = worldThrowingSpawn("arena");
        SpawnService service = service(new SpawnData(Optional.empty()), Map.of("arena", world));

        assertNull(service.getSpawnOrWorldSpawn(world));
    }

    @Test
    void debugSpawnReportsPerWorldSource() {
        World world = world("arena", null);
        SpawnService service = service(
                new SpawnData(Optional.empty(), Map.of("arena", spawn("arena", 7.0D))),
                Map.of("arena", world)
        );

        SpawnDebugStatus status = service.debugSpawn("arena", world);

        assertTrue(status.perWorldSpawnExists());
        assertEquals(SpawnDebugSource.PER_WORLD, status.resolvedSource());
    }

    @Test
    void debugSpawnReportsWorldSpawnSource() {
        World world = world("arena", null);
        SpawnService service = service(new SpawnData(Optional.empty()), Map.of("arena", world));

        SpawnDebugStatus status = service.debugSpawn("arena", world);

        assertFalse(status.perWorldSpawnExists());
        assertEquals(SpawnDebugSource.WORLD_SPAWN, status.resolvedSource());
    }

    @Test
    void debugSpawnReportsGlobalFallbackSource() {
        World world = worldThrowingSpawn("arena");
        World hub = world("hub", null);
        SpawnService service = service(new SpawnData(Optional.of(spawn("hub", 3.0D))),
                Map.of("arena", world, "hub", hub));

        SpawnDebugStatus status = service.debugSpawn("arena", world);

        assertFalse(status.perWorldSpawnExists());
        assertEquals(SpawnDebugSource.GLOBAL, status.resolvedSource());
    }

    @Test
    void debugSpawnReportsUnavailableSource() {
        World world = worldThrowingSpawn("arena");
        SpawnService service = service(new SpawnData(Optional.empty()), Map.of("arena", world));

        SpawnDebugStatus status = service.debugSpawn("arena", world);

        assertFalse(status.perWorldSpawnExists());
        assertEquals(SpawnDebugSource.UNAVAILABLE, status.resolvedSource());
    }

    @Test
    void validPerWorldSpawnRequiresConfiguredSpawnInExpectedWorld() {
        World arena = world("arena", null);
        SpawnService service = service(
                new SpawnData(Optional.empty(), Map.of("arena", spawn("arena", 7.0D))),
                Map.of("arena", arena)
        );

        assertTrue(service.hasValidPerWorldSpawn("arena", arena));
    }

    @Test
    void validPerWorldSpawnRejectsSpawnPointingAtDifferentWorld() {
        World arena = world("arena", null);
        World other = world("other", null);
        SpawnService service = service(
                new SpawnData(Optional.empty(), Map.of("arena", spawn("other", 7.0D))),
                Map.of("arena", arena, "other", other)
        );

        assertFalse(service.hasValidPerWorldSpawn("arena", arena));
    }

    @Test
    void setSpawnWritesPerWorldSpawnAndKeepsGlobalSpawn() {
        World world = world("arena", null);
        SpawnData initial = new SpawnData(Optional.of(spawn("hub", 1.0D)));
        AtomicReference<SpawnData> saved = new AtomicReference<>(initial);
        SpawnService service = service(saved, Map.of("arena", world, "hub", world));

        service.setSpawn("Arena", new Location(world, 4.0D, 80.0D, 4.0D, 90.0F, 0.0F));

        assertTrue(saved.get().global().isPresent());
        assertTrue(saved.get().worldSpawns().containsKey("arena"));
        assertEquals(4.0D, saved.get().worldSpawns().get("arena").x());
    }

    @Test
    void setGlobalSpawnKeepsWorldSpawns() {
        World world = world("hub", null);
        AtomicReference<SpawnData> saved = new AtomicReference<>(
                new SpawnData(Optional.empty(), Map.of("arena", spawn("arena", 2.0D))));
        SpawnService service = service(saved, Map.of("hub", world));

        service.setSpawn(new Location(world, 8.0D, 80.0D, 8.0D));

        assertTrue(saved.get().global().isPresent());
        assertTrue(saved.get().worldSpawns().containsKey("arena"));
        assertEquals(8.0D, saved.get().global().get().x());
    }

    private SpawnService service(SpawnData spawnData, Map<String, World> worlds) {
        return service(new AtomicReference<>(spawnData), worlds);
    }

    private SpawnService service(AtomicReference<SpawnData> spawnData, Map<String, World> worlds) {
        Logger logger = Logger.getLogger("SpawnServiceTest-" + System.nanoTime());
        logger.setUseParentHandlers(false);
        return new SpawnService(
                spawnData::get,
                spawnData::set,
                ignored -> true,
                worlds::get,
                logger
        );
    }

    private SpawnLocation spawn(String world, double x) {
        return new SpawnLocation(world, x, 80.0D, 0.5D, 180.0F, 0.0F);
    }

    private World world(String name, Location spawn) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName", "toString" -> name;
                    case "getSpawnLocation" -> spawn == null ? new Location((World) proxy, 0.0D, 64.0D, 0.0D) : spawn;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private World worldThrowingSpawn(String name) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName", "toString" -> name;
                    case "getSpawnLocation" -> throw new IllegalStateException("spawn unavailable");
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }
}
