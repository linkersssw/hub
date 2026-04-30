package com.yourserver.hub.spawn;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.SpawnData;
import com.yourserver.hub.config.model.SpawnLocation;
import com.yourserver.hub.scope.WorldScopeService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Logger;

public final class SpawnService {
    private final JavaPlugin plugin;
    private final Supplier<SpawnData> spawnDataSupplier;
    private final Consumer<SpawnData> spawnDataSaver;
    private final Predicate<Location> lobbyLocationScope;
    private final Function<String, World> worldResolver;
    private final Logger logger;

    public SpawnService(JavaPlugin plugin, ConfigService configService, WorldScopeService worldScopeService) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        Objects.requireNonNull(configService, "configService");
        this.spawnDataSupplier = () -> configService.current().spawnData();
        this.spawnDataSaver = configService::saveSpawnData;
        this.lobbyLocationScope = Objects.requireNonNull(worldScopeService, "worldScopeService")::isLobbyLocation;
        this.worldResolver = name -> plugin.getServer().getWorld(name);
        this.logger = plugin.getLogger();
    }

    SpawnService(Supplier<SpawnData> spawnDataSupplier, Consumer<SpawnData> spawnDataSaver,
                 Predicate<Location> lobbyLocationScope, Function<String, World> worldResolver, Logger logger) {
        this.plugin = null;
        this.spawnDataSupplier = Objects.requireNonNull(spawnDataSupplier, "spawnDataSupplier");
        this.spawnDataSaver = Objects.requireNonNull(spawnDataSaver, "spawnDataSaver");
        this.lobbyLocationScope = Objects.requireNonNull(lobbyLocationScope, "lobbyLocationScope");
        this.worldResolver = Objects.requireNonNull(worldResolver, "worldResolver");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public Optional<Location> getSpawn() {
        return spawnDataSupplier.get().global()
                .flatMap(this::toLocation)
                .filter(lobbyLocationScope);
    }

    public Optional<Location> getSpawn(String spawnIdOrWorldName) {
        if (spawnIdOrWorldName == null || spawnIdOrWorldName.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(spawnDataSupplier.get().worldSpawns().get(normalizeSpawnKey(spawnIdOrWorldName)))
                .flatMap(this::toLocation)
                .filter(lobbyLocationScope);
    }

    public boolean hasSpawn() {
        return getSpawn().isPresent();
    }

    public boolean hasValidPerWorldSpawn(String spawnIdOrWorldName, World expectedWorld) {
        if (spawnIdOrWorldName == null || spawnIdOrWorldName.isBlank() || expectedWorld == null) {
            return false;
        }
        Optional<Location> spawn = getSpawn(spawnIdOrWorldName);
        if (spawn.isEmpty() || spawn.get().getWorld() == null) {
            return false;
        }
        return expectedWorld.getName().equals(spawn.get().getWorld().getName());
    }

    /**
     * Main-thread only: resolves Bukkit World/Location state. Returns null when no usable spawn exists.
     */
    public Location getSpawnOrWorldSpawn(World world) {
        if (world == null) {
            return getSpawn().orElse(null);
        }

        Optional<Location> perWorldSpawn = getSpawn(world.getName());
        if (perWorldSpawn.isPresent()) {
            return perWorldSpawn.get();
        }

        try {
            Location worldSpawn = world.getSpawnLocation();
            if (worldSpawn != null && worldSpawn.getWorld() != null) {
                return worldSpawn;
            }
        } catch (RuntimeException exception) {
            logger.warning("Could not resolve Bukkit spawn for world '" + world.getName() + "': "
                    + exception.getMessage());
        }
        return getSpawn().orElse(null);
    }

    /**
     * Main-thread only: resolves the same spawn fallback chain as lobby assignment without teleporting or saving.
     */
    public SpawnDebugStatus debugSpawn(String spawnIdOrWorldName, World world) {
        boolean perWorldSpawnExists = getSpawn(spawnIdOrWorldName).isPresent();
        if (perWorldSpawnExists) {
            return new SpawnDebugStatus(true, SpawnDebugSource.PER_WORLD);
        }

        if (world != null) {
            try {
                Location worldSpawn = world.getSpawnLocation();
                if (worldSpawn != null && worldSpawn.getWorld() != null) {
                    return new SpawnDebugStatus(false, SpawnDebugSource.WORLD_SPAWN);
                }
            } catch (RuntimeException exception) {
                logger.warning("Could not resolve Bukkit spawn for world '" + world.getName() + "': "
                        + exception.getMessage());
            }
        }

        if (getSpawn().isPresent()) {
            return new SpawnDebugStatus(false, SpawnDebugSource.GLOBAL);
        }
        return new SpawnDebugStatus(false, SpawnDebugSource.UNAVAILABLE);
    }

    public void setSpawn(Location location) {
        Objects.requireNonNull(location, "location");
        validateSpawnLocation(location);

        SpawnLocation spawnLocation = new SpawnLocation(
                location.getWorld().getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch()
        );
        SpawnData current = spawnDataSupplier.get();
        spawnDataSaver.accept(new SpawnData(Optional.of(spawnLocation), current.worldSpawns()));
    }

    public void setSpawn(String worldName, Location location) {
        Objects.requireNonNull(location, "location");
        validateSpawnLocation(location);

        String resolvedWorldName = worldName == null || worldName.isBlank()
                ? location.getWorld().getName()
                : worldName.trim();
        SpawnLocation spawnLocation = new SpawnLocation(
                location.getWorld().getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch()
        );

        SpawnData current = spawnDataSupplier.get();
        Map<String, SpawnLocation> worldSpawns = new LinkedHashMap<>(current.worldSpawns());
        worldSpawns.put(normalizeSpawnKey(resolvedWorldName), spawnLocation);
        spawnDataSaver.accept(new SpawnData(current.global(), worldSpawns));
    }

    public CompletableFuture<Boolean> teleportToSpawn(Player player, SpawnTeleportReason reason) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(reason, "reason");

        if (plugin == null) {
            throw new IllegalStateException("teleportToSpawn requires a Bukkit plugin instance");
        }
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Optional<Location> spawn = getSpawn();
            if (spawn.isEmpty() || !player.isOnline()) {
                result.complete(false);
                return;
            }

            player.teleportAsync(spawn.get()).whenComplete((success, error) -> {
                if (error != null) {
                    result.complete(false);
                    return;
                }
                result.complete(Boolean.TRUE.equals(success));
            });
        });
        return result;
    }

    public CompletableFuture<Boolean> teleportToWorldSpawn(Player player, World world, SpawnTeleportReason reason) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(reason, "reason");

        if (plugin == null) {
            throw new IllegalStateException("teleportToWorldSpawn requires a Bukkit plugin instance");
        }
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Location spawn = getSpawnOrWorldSpawn(world);
            if (spawn == null || !player.isOnline()) {
                result.complete(false);
                return;
            }

            player.teleportAsync(spawn).whenComplete((success, error) -> {
                if (error != null) {
                    result.complete(false);
                    return;
                }
                result.complete(Boolean.TRUE.equals(success));
            });
        });
        return result;
    }

    private Optional<Location> toLocation(SpawnLocation spawnLocation) {
        World world = worldResolver.apply(spawnLocation.world());
        if (world == null || !isFinite(spawnLocation)) {
            return Optional.empty();
        }
        return Optional.of(new Location(
                world,
                spawnLocation.x(),
                spawnLocation.y(),
                spawnLocation.z(),
                spawnLocation.yaw(),
                spawnLocation.pitch()
        ));
    }

    private void validateSpawnLocation(Location location) {
        if (location.getWorld() == null) {
            throw new IllegalArgumentException("spawn world is not loaded");
        }
        if (!lobbyLocationScope.test(location)) {
            throw new IllegalArgumentException("spawn is outside lobby scope");
        }
        if (!Double.isFinite(location.getX()) || !Double.isFinite(location.getY()) || !Double.isFinite(location.getZ())
                || !Float.isFinite(location.getYaw()) || !Float.isFinite(location.getPitch())) {
            throw new IllegalArgumentException("spawn location must be finite");
        }
    }

    private boolean isFinite(SpawnLocation spawnLocation) {
        return Double.isFinite(spawnLocation.x())
                && Double.isFinite(spawnLocation.y())
                && Double.isFinite(spawnLocation.z())
                && Float.isFinite(spawnLocation.yaw())
                && Float.isFinite(spawnLocation.pitch());
    }

    private String normalizeSpawnKey(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }
}
