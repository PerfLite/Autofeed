package com.autofeed.client;

import com.autofeed.AutoFeed;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class FoodSlotConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(AutoFeed.MODID);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("autofeed-client.json");

    public enum Side {
        TOP,
        BOTTOM,
        LEFT,
        RIGHT
    }

    public Side side = Side.TOP;
    public int offset = 140;

    private static FoodSlotConfig instance;

    private FoodSlotConfig() {
    }

    public static FoodSlotConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static FoodSlotConfig load() {
        if (Files.exists(CONFIG_PATH)) {
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                FoodSlotConfig loaded = GSON.fromJson(reader, FoodSlotConfig.class);
                if (loaded != null && loaded.side != null) {
                    return loaded;
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to load {}, using defaults", CONFIG_PATH, e);
            }
        }
        FoodSlotConfig defaults = new FoodSlotConfig();
        defaults.save();
        return defaults;
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to save {}", CONFIG_PATH, e);
        }
    }
}
