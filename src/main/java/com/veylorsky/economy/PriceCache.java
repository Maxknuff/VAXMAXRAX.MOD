package com.veylorsky.economy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.veylorsky.VeylorSkyMod;
import com.veylorsky.config.ConfigManager;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Persistenter Cache (v2 mit Varianten-Signatur) für ausschließlich real beobachtete Preise
 * aus Basar, Auktionshaus, Server-Markt und /itemwert.
 */
public final class PriceCache {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Type MAP_TYPE = new TypeToken<Map<String, PriceEntry>>() {}.getType();

	private static PriceCache instance;

	private final Path cacheFile;
	private final Map<String, PriceEntry> entries = new LinkedHashMap<>();
	private final Map<String, String> plainNameToKeyIndex = new LinkedHashMap<>();
	private boolean dirty = false;

	public PriceCache(Path modConfigDir) {
		this.cacheFile = modConfigDir.resolve("price_cache_v2.json");
	}

	public static synchronized PriceCache getInstance() {
		if (instance == null) {
			instance = new PriceCache(ConfigManager.getInstance().getModConfigDir());
			instance.load();
		}
		return instance;
	}

	public synchronized void load() {
		entries.clear();
		plainNameToKeyIndex.clear();
		if (!Files.exists(cacheFile)) {
			return;
		}
		try {
			String json = Files.readString(cacheFile, StandardCharsets.UTF_8);
			Map<String, PriceEntry> loaded = GSON.fromJson(json, MAP_TYPE);
			if (loaded != null) {
				for (Map.Entry<String, PriceEntry> e : loaded.entrySet()) {
					if (e.getValue() != null) {
						entries.put(e.getKey(), e.getValue());
						indexEntry(e.getValue());
					}
				}
			}
		} catch (Exception e) {
			VeylorSkyMod.LOGGER.warn("Preis-Cache konnte nicht geladen werden: {}", e.getMessage());
		}
	}

	public synchronized void saveIfDirty() {
		if (!dirty) {
			return;
		}
		save();
	}

	public synchronized void save() {
		try {
			Files.createDirectories(cacheFile.getParent());
			Files.writeString(cacheFile, GSON.toJson(entries), StandardCharsets.UTF_8);
			dirty = false;
		} catch (IOException e) {
			VeylorSkyMod.LOGGER.warn("Preis-Cache konnte nicht gespeichert werden: {}", e.getMessage());
		}
	}

	public synchronized void recordBazaarPrices(String itemId, String displayName, Double buyPrice, Double sellPrice) {
		recordBazaarPrices(itemId, displayName, "", buyPrice, sellPrice);
	}

	public synchronized void recordBazaarPrices(String itemId, String displayName, String variantSignature, Double buyPrice, Double sellPrice) {
		if ((buyPrice == null || buyPrice <= 0) && (sellPrice == null || sellPrice <= 0)) {
			return;
		}
		PriceEntry entry = getOrCreate(itemId, displayName, variantSignature);
		if (buyPrice != null && buyPrice > 0) {
			entry.bazaarBuyPrice = buyPrice;
		}
		if (sellPrice != null && sellPrice > 0) {
			entry.bazaarSellPrice = sellPrice;
		}
		entry.lastUpdatedMs = System.currentTimeMillis();
		entry.lastSource = "Basar";
		dirty = true;
	}

	public synchronized void recordAuctionPrice(String itemId, String displayName, double unitPrice) {
		recordAuctionPrice(itemId, displayName, "", unitPrice);
	}

	public synchronized void recordAuctionPrice(String itemId, String displayName, String variantSignature, double unitPrice) {
		if (unitPrice <= 0) {
			return;
		}
		PriceEntry entry = getOrCreate(itemId, displayName, variantSignature);
		if (entry.ahLowestBin == null || unitPrice < entry.ahLowestBin || entry.isExpired(System.currentTimeMillis(), 1)) {
			entry.ahLowestBin = unitPrice;
		}
		entry.lastUpdatedMs = System.currentTimeMillis();
		entry.lastSource = "Auktionshaus";
		dirty = true;
	}

	public synchronized void recordItemwert(String itemId, String displayName, double avgPrice) {
		recordItemwert(itemId, displayName, "", avgPrice);
	}

	public synchronized void recordItemwert(String itemId, String displayName, String variantSignature, double avgPrice) {
		if (avgPrice <= 0) {
			return;
		}
		PriceEntry entry = getOrCreate(itemId, displayName, variantSignature);
		entry.itemwertAvg = avgPrice;
		entry.lastUpdatedMs = System.currentTimeMillis();
		entry.lastSource = "/itemwert";
		dirty = true;
	}

	/**
	 * Speichert ausschließlich den verifizierten Spieler-Verkaufspreis aus dem Veylor-Market.
	 * Verwendet niemals Ankauf- oder Auktionshauspreise; markiert explizit unverkäufliche Items als null.
	 */
	public synchronized void recordMarketSellPrice(
		String itemId,
		String displayName,
		String variantSignature,
		Double marketSellPrice,
		boolean markedUnsellable
	) {
		if (markedUnsellable) {
			String cleanVar = variantSignature == null ? "" : variantSignature.trim().toLowerCase();
			String key = ItemKeyNormalizer.buildCompositeKey(itemId, displayName, cleanVar);
			PriceEntry existing = entries.get(key);
			if (existing != null && existing.marketSellPrice != null) {
				existing.marketSellPrice = null;
				existing.lastUpdatedMs = System.currentTimeMillis();
				dirty = true;
			}
			return;
		}
		if (marketSellPrice == null || marketSellPrice <= 0) {
			return;
		}
		PriceEntry entry = getOrCreate(itemId, displayName, variantSignature);
		entry.marketSellPrice = marketSellPrice;
		entry.lastUpdatedMs = System.currentTimeMillis();
		entry.lastSource = "Veylor Market";
		dirty = true;
	}

	public synchronized PriceEntry find(String itemId, String displayName, int maxAgeHours) {
		return find(itemId, displayName, "", maxAgeHours);
	}

	public synchronized PriceEntry find(String itemId, String displayName, String variantSignature, int maxAgeHours) {
		long now = System.currentTimeMillis();
		String cleanVar = variantSignature == null ? "" : variantSignature.trim().toLowerCase();
		String composite = ItemKeyNormalizer.buildCompositeKey(itemId, displayName, cleanVar);
		PriceEntry direct = entries.get(composite);
		if (direct != null && !direct.isExpired(now, maxAgeHours)) {
			return direct;
		}

		// Nur für Standard-Items ohne spezielle Varianten-Signatur per normalisiertem Namen suchen (z. B. /itemwert)
		if (cleanVar.isEmpty()) {
			String normName = ItemKeyNormalizer.normalizeDisplayName(displayName);
			if (!normName.isEmpty()) {
				String mappedKey = plainNameToKeyIndex.get(normName);
				if (mappedKey != null) {
					PriceEntry byName = entries.get(mappedKey);
					if (byName != null && !byName.isExpired(now, maxAgeHours)) {
						return byName;
					}
				}
			}
		}
		return null;
	}

	public synchronized List<PriceEntry> getAllSorted(String filterQuery) {
		String q = filterQuery == null ? "" : filterQuery.trim().toLowerCase();
		List<PriceEntry> list = new ArrayList<>();
		for (PriceEntry entry : entries.values()) {
			if (q.isEmpty() || (entry.displayName != null && entry.displayName.toLowerCase().contains(q))
				|| (entry.itemId != null && entry.itemId.toLowerCase().contains(q))) {
				list.add(entry);
			}
		}
		list.sort(Comparator.comparingLong((PriceEntry e) -> e.lastUpdatedMs).reversed());
		return list;
	}

	public synchronized int size() {
		return entries.size();
	}

	public synchronized void clear() {
		entries.clear();
		plainNameToKeyIndex.clear();
		dirty = true;
		save();
	}

	private PriceEntry getOrCreate(String itemId, String displayName, String variantSignature) {
		String cleanVar = variantSignature == null ? "" : variantSignature.trim().toLowerCase();
		String key = ItemKeyNormalizer.buildCompositeKey(itemId, displayName, cleanVar);
		PriceEntry entry = entries.get(key);
		if (entry == null && cleanVar.isEmpty()) {
			String normName = ItemKeyNormalizer.normalizeDisplayName(displayName);
			String existingKey = normName.isEmpty() ? null : plainNameToKeyIndex.get(normName);
			if (existingKey != null && (itemId == null || itemId.isBlank())) {
				entry = entries.get(existingKey);
			}
		}
		if (entry == null) {
			String cleanDisplay = displayName != null && !displayName.isBlank() ? displayName : itemId;
			entry = new PriceEntry(key, itemId == null ? "" : itemId, cleanDisplay);
			entries.put(key, entry);
		} else {
			if ((entry.itemId == null || entry.itemId.isBlank()) && itemId != null && !itemId.isBlank()) {
				entry.itemId = itemId;
			}
			if (displayName != null && !displayName.isBlank()) {
				entry.displayName = displayName;
			}
		}
		indexEntry(entry);
		return entry;
	}

	private void indexEntry(PriceEntry entry) {
		// Nur Basis-Einträge (ohne #variant) im plainName-Index ablegen, damit Custom-/Verzauberte Items nicht verwechselt werden
		if (entry.key != null && !entry.key.contains("#")) {
			String normName = ItemKeyNormalizer.normalizeDisplayName(entry.displayName);
			if (!normName.isEmpty()) {
				plainNameToKeyIndex.put(normName, entry.key);
			}
		}
	}
}
