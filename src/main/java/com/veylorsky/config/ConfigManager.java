package com.veylorsky.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.veylorsky.VeylorSkyMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Verwaltet Laden, Speichern, Backup-Export und Wiederherstellung der Konfiguration.
 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final DateTimeFormatter BACKUP_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private static ConfigManager instance;

	private final Path modConfigDir;
	private final Path configFile;
	private final Path backupDir;
	private ModConfig config;

	public ConfigManager(Path baseConfigDir) {
		this.modConfigDir = baseConfigDir.resolve(VeylorSkyMod.MOD_ID);
		this.configFile = this.modConfigDir.resolve("config.json");
		this.backupDir = this.modConfigDir.resolve("backups");
		this.config = new ModConfig();
	}

	public static synchronized ConfigManager getInstance() {
		if (instance == null) {
			instance = new ConfigManager(FabricLoader.getInstance().getConfigDir());
			instance.load();
		}
		return instance;
	}

	public ModConfig getConfig() {
		return config;
	}

	public Path getModConfigDir() {
		return modConfigDir;
	}

	public Path getBackupDir() {
		return backupDir;
	}

	public synchronized void load() {
		try {
			Files.createDirectories(modConfigDir);
			Files.createDirectories(backupDir);
			if (!Files.exists(configFile)) {
				this.config = new ModConfig();
				this.config.ensureDefaults();
				save();
				return;
			}
			String json = Files.readString(configFile, StandardCharsets.UTF_8);
			ModConfig loaded = GSON.fromJson(json, ModConfig.class);
			if (loaded == null) {
				loaded = new ModConfig();
			}
			loaded.ensureDefaults();
			this.config = loaded;
		} catch (IOException | JsonSyntaxException e) {
			VeylorSkyMod.LOGGER.error("Fehler beim Laden der Konfiguration, verwende Standardwerte.", e);
			this.config = new ModConfig();
			this.config.ensureDefaults();
		}
	}

	public synchronized boolean save() {
		try {
			Files.createDirectories(modConfigDir);
			config.ensureDefaults();
			String json = GSON.toJson(config);
			Files.writeString(configFile, json, StandardCharsets.UTF_8);
			return true;
		} catch (IOException e) {
			VeylorSkyMod.LOGGER.error("Fehler beim Speichern der Konfiguration.", e);
			return false;
		}
	}

	public synchronized Path exportBackup(String customName) throws IOException {
		Files.createDirectories(backupDir);
		String safeName = (customName == null || customName.isBlank())
			? "veylorsky-backup-" + LocalDateTime.now().format(BACKUP_TS)
			: customName.replaceAll("[^a-zA-Z0-9._-]", "_");
		if (!safeName.endsWith(".json")) {
			safeName += ".json";
		}
		Path target = backupDir.resolve(safeName);
		config.ensureDefaults();
		Files.writeString(target, GSON.toJson(config), StandardCharsets.UTF_8);
		return target;
	}

	public synchronized boolean importBackup(Path backupFile) {
		if (backupFile == null || !Files.exists(backupFile)) {
			return false;
		}
		try {
			String json = Files.readString(backupFile, StandardCharsets.UTF_8);
			return importFromJson(json);
		} catch (IOException e) {
			VeylorSkyMod.LOGGER.error("Fehler beim Importieren des Backups: {}", backupFile, e);
			return false;
		}
	}

	public synchronized boolean importFromJson(String json) {
		if (json == null || json.isBlank()) {
			return false;
		}
		try {
			ModConfig imported = GSON.fromJson(json, ModConfig.class);
			if (imported == null) {
				return false;
			}
			imported.ensureDefaults();
			this.config = imported;
			return save();
		} catch (JsonSyntaxException e) {
			VeylorSkyMod.LOGGER.warn("Ungültiges Konfigurations-JSON beim Import.", e);
			return false;
		}
	}

	public synchronized String exportToJson() {
		config.ensureDefaults();
		return GSON.toJson(config);
	}

	public synchronized List<Path> listBackups() {
		if (!Files.exists(backupDir)) {
			return Collections.emptyList();
		}
		try (Stream<Path> stream = Files.list(backupDir)) {
			return stream
				.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".json"))
				.sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
				.toList();
		} catch (IOException e) {
			return Collections.emptyList();
		}
	}

	public synchronized void resetToDefaults() {
		this.config = new ModConfig();
		this.config.ensureDefaults();
		save();
	}

	public synchronized void resetHudLayout() {
		this.config.widgets = ModConfig.defaultWidgets();
		save();
	}
}
