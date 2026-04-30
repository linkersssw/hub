package com.yourserver.hub.lobby.provisioning;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

public final class BukkitWorldLoadService implements WorldLoadService {
    private final BooleanSupplier mainThread;
    private final Consumer<Runnable> mainThreadScheduler;
    private final Function<String, World> worldLoader;

    public BukkitWorldLoadService(JavaPlugin plugin) {
        this(
                Bukkit::isPrimaryThread,
                task -> Objects.requireNonNull(plugin, "plugin").getServer().getScheduler().runTask(plugin, task),
                worldName -> WorldCreator.name(worldName).createWorld()
        );
    }

    BukkitWorldLoadService(BooleanSupplier mainThread, Consumer<Runnable> mainThreadScheduler,
                           Function<String, World> worldLoader) {
        this.mainThread = Objects.requireNonNull(mainThread, "mainThread");
        this.mainThreadScheduler = Objects.requireNonNull(mainThreadScheduler, "mainThreadScheduler");
        this.worldLoader = Objects.requireNonNull(worldLoader, "worldLoader");
    }

    @Override
    public CompletableFuture<ProvisioningResult> loadWorld(String worldName) {
        if (worldName == null || worldName.isBlank()) {
            return CompletableFuture.completedFuture(
                    ProvisioningResult.failedLoad("<unknown>", "world name must not be blank"));
        }

        CompletableFuture<ProvisioningResult> result = new CompletableFuture<>();
        Runnable loadTask = () -> loadOnMainThread(worldName.trim(), result);
        if (mainThread.getAsBoolean()) {
            loadTask.run();
            return result;
        }

        try {
            mainThreadScheduler.accept(loadTask);
        } catch (RuntimeException exception) {
            result.complete(ProvisioningResult.failedLoad(worldName.trim(),
                    "world load could not be scheduled: " + exception.getMessage()));
        }
        return result;
    }

    private void loadOnMainThread(String worldName, CompletableFuture<ProvisioningResult> result) {
        try {
            World world = worldLoader.apply(worldName);
            if (world == null) {
                result.complete(ProvisioningResult.failedLoad(worldName,
                        "WorldCreator returned null for " + worldName));
                return;
            }
            result.complete(ProvisioningResult.loaded(worldName,
                    "world loaded: " + world.getName()));
        } catch (RuntimeException exception) {
            result.complete(ProvisioningResult.failedLoad(worldName,
                    "world load failed: " + exception.getMessage()));
        }
    }
}
