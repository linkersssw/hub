package com.yourserver.hub.config;

import com.yourserver.hub.config.model.SpawnData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigServiceSpawnDataTest {
    @Test
    void legacyGlobalSpawnIsReadAsGlobalSpawn() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("spawn.world", "world");
        yaml.set("spawn.x", 0.5D);
        yaml.set("spawn.y", 80.0D);
        yaml.set("spawn.z", 0.5D);
        yaml.set("spawn.yaw", 180.0D);
        yaml.set("spawn.pitch", 0.0D);

        SpawnData spawnData = parse(yaml);

        assertTrue(spawnData.global().isPresent());
        assertEquals("world", spawnData.global().get().world());
        assertTrue(spawnData.worldSpawns().isEmpty());
    }

    @Test
    void newGlobalSpawnAndWorldSpawnsAreRead() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("spawns.global.world", "hub");
        yaml.set("spawns.global.x", 1.0D);
        yaml.set("spawns.global.y", 80.0D);
        yaml.set("spawns.global.z", 1.0D);
        yaml.set("spawns.global.yaw", 180.0D);
        yaml.set("spawns.global.pitch", 0.0D);
        yaml.set("spawns.worlds.TNTRun-Lobby-1.world", "TNTRun-Lobby-1");
        yaml.set("spawns.worlds.TNTRun-Lobby-1.x", 2.0D);
        yaml.set("spawns.worlds.TNTRun-Lobby-1.y", 81.0D);
        yaml.set("spawns.worlds.TNTRun-Lobby-1.z", 3.0D);
        yaml.set("spawns.worlds.TNTRun-Lobby-1.yaw", 90.0D);
        yaml.set("spawns.worlds.TNTRun-Lobby-1.pitch", 5.0D);

        SpawnData spawnData = parse(yaml);

        assertTrue(spawnData.global().isPresent());
        assertTrue(spawnData.worldSpawns().containsKey("tntrun-lobby-1"));
        assertEquals("TNTRun-Lobby-1", spawnData.worldSpawns().get("tntrun-lobby-1").world());
    }

    @Test
    void missingWorldSpawnsSectionReturnsEmptyMap() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("spawns.global.world", "hub");
        yaml.set("spawns.global.x", 1.0D);
        yaml.set("spawns.global.y", 80.0D);
        yaml.set("spawns.global.z", 1.0D);
        yaml.set("spawns.global.yaw", 180.0D);
        yaml.set("spawns.global.pitch", 0.0D);

        SpawnData spawnData = parse(yaml);

        assertTrue(spawnData.global().isPresent());
        assertTrue(spawnData.worldSpawns().isEmpty());
    }

    @Test
    void emptyDataReturnsEmptySpawnData() {
        SpawnData spawnData = parse(new YamlConfiguration());

        assertFalse(spawnData.global().isPresent());
        assertTrue(spawnData.worldSpawns().isEmpty());
    }

    @Test
    void pitchOutsideRangeIsValidationError() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("spawns.global.world", "hub");
        yaml.set("spawns.global.x", 1.0D);
        yaml.set("spawns.global.y", 80.0D);
        yaml.set("spawns.global.z", 1.0D);
        yaml.set("spawns.global.yaw", 180.0D);
        yaml.set("spawns.global.pitch", 120.0D);
        ConfigValidator validator = new ConfigValidator();

        new ConfigService(null).parseSpawnData(yaml, validator);

        assertEquals(List.of("spawns.global.pitch"),
                validator.result().errors().stream().map(ConfigValidationError::path).toList());
    }

    @Test
    void worldSpawnMapIsImmutable() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("spawns.worlds.arena.world", "arena");
        yaml.set("spawns.worlds.arena.x", 1.0D);
        yaml.set("spawns.worlds.arena.y", 80.0D);
        yaml.set("spawns.worlds.arena.z", 1.0D);
        yaml.set("spawns.worlds.arena.yaw", 180.0D);
        yaml.set("spawns.worlds.arena.pitch", 0.0D);

        SpawnData spawnData = parse(yaml);

        assertThrows(UnsupportedOperationException.class, () -> spawnData.worldSpawns().clear());
    }

    private SpawnData parse(YamlConfiguration yaml) {
        ConfigValidator validator = new ConfigValidator();
        SpawnData spawnData = new ConfigService(null).parseSpawnData(yaml, validator);
        assertTrue(validator.result().valid());
        return spawnData;
    }
}
