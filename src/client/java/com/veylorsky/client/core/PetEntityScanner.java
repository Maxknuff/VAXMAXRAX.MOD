package com.veylorsky.client.core;

import com.veylorsky.skyblock.PetTracker;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Sucht sicher nach dem eigenen aktiven Pet in den sichtbaren Client-Entities, Passagieren
 * und Hologrammen rund um den Spieler (inkl. hinter dem Spieler fliegender Pets wie Iron Golem / Enderdrache).
 *
 * Sicherheitsregeln gegen Verwechslungen:
 * - Lehnt Kampf-Mobs (HP-Anzeigen wie 100/100 ❤ oder feindliche Monster ohne Pet-Marker) strikt ab.
 * - Lehnt Entities mit fremden Spielernamen strikt ab.
 * - Extrahiert Typ, Name, Level und Seltenheit (aus Text oder Minecraft-Component-Farbe).
 */
public final class PetEntityScanner {
	private static final double OTHER_PLAYER_SAFE_RADIUS_SQR = 14.0 * 14.0;
	private static final double OWNER_PET_RADIUS_SQR = 10.0 * 10.0;
	private static final double UNTAGGED_PET_RADIUS_SQR = 6.5 * 6.5;

	private String lastCandidateDisplay = "";
	private int candidateConfirmCount = 0;

	public void reset() {
		lastCandidateDisplay = "";
		candidateConfirmCount = 0;
	}

	public boolean scan(Minecraft mc, boolean immediateManual) {
		if (mc == null || mc.level == null || mc.player == null) {
			return false;
		}
		String selfName = mc.player.getName().getString();
		String selfLower = selfName.toLowerCase(Locale.ROOT);
		UUID selfUuid = mc.player.getUUID();

		List<String> otherPlayerNamesLower = new ArrayList<>();
		boolean otherPlayerVeryClose = false;
		for (Player p : mc.level.players()) {
			if (!p.getUUID().equals(selfUuid)) {
				otherPlayerNamesLower.add(p.getName().getString().toLowerCase(Locale.ROOT));
				if (p.distanceToSqr(mc.player) <= OTHER_PLAYER_SAFE_RADIUS_SQR) {
					otherPlayerVeryClose = true;
				}
			}
		}

		PetTracker.PetInfo bestVerified = null;
		int bestScore = -1;
		PetTracker.PetInfo bestIsolatedCandidate = null;
		int bestIsoScore = -1;

		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity == null || entity == mc.player || entity instanceof Player) {
				continue;
			}
			double distSqr = entity.distanceToSqr(mc.player);
			if (distSqr > OWNER_PET_RADIUS_SQR) {
				continue;
			}

			Component labelComp = extractEntityLabelComponent(entity);
			String rawLabel = labelComp != null ? labelComp.getString() : "";
			if (rawLabel.isBlank()) {
				continue;
			}
			String norm = GermanNumberParser.normalizeStyledUnicode(rawLabel);
			String lower = norm.toLowerCase(Locale.ROOT);

			if (containsOtherPlayerName(lower, selfLower, otherPlayerNamesLower)) {
				continue;
			}

			boolean ownedByUuid = false;
			if (entity instanceof OwnableEntity ownable) {
				LivingEntity owner = ownable.getOwner();
				if (owner != null) {
					if (!owner.getUUID().equals(selfUuid)) {
						continue;
					}
					ownedByUuid = true;
				}
			}

			boolean mentionsSelf = !selfLower.isBlank()
				&& Pattern.compile("\\b" + Pattern.quote(selfLower) + "\\b").matcher(lower).find();
			boolean looksLikePetText = lower.contains("pet") || lower.contains("begleiter") || lower.contains("haustier")
				|| lower.contains("lv") || lower.contains("level") || lower.contains("stufe")
				|| !PetTracker.detectKnownType(norm).isBlank();

			if (entity instanceof Enemy && !ownedByUuid && !mentionsSelf && !(lower.contains("pet") || lower.contains("begleiter"))) {
				continue;
			}
			if (!looksLikePetText && !ownedByUuid && !mentionsSelf) {
				continue;
			}

			String colorRarity = extractRarityHintFromComponent(labelComp);
			PetTracker.PetInfo parsed = PetTracker.parsePetText(rawLabel, selfName, "Entity-Scan", colorRarity);
			if (parsed == null || parsed.effectiveDisplayName().isBlank()) {
				continue;
			}

			if (ownedByUuid || mentionsSelf) {
				int score = 100 + (parsed.level() != null ? 20 : 0)
					+ (!parsed.rarity().isBlank() ? 5 : 0)
					+ (distSqr <= UNTAGGED_PET_RADIUS_SQR ? 10 : 0);
				if (score > bestScore) {
					bestScore = score;
					bestVerified = parsed;
				}
			} else if (!otherPlayerVeryClose && distSqr <= UNTAGGED_PET_RADIUS_SQR
				&& isCompanionOrHologramEntity(entity) && (parsed.level() != null || !PetTracker.detectKnownType(parsed.name()).isBlank())) {
				int score = 50 + (parsed.level() != null ? 15 : 0) + (lower.contains("pet") || lower.contains("begleiter") ? 15 : 0);
				if (score > bestIsoScore) {
					bestIsoScore = score;
					bestIsolatedCandidate = parsed;
				}
			}
		}

		if (bestVerified != null) {
			candidateConfirmCount = 0;
			lastCandidateDisplay = "";
			PetTracker.getInstance().updatePet(
				bestVerified.type(), bestVerified.name(), bestVerified.level(),
				bestVerified.rarity(), true, bestVerified.source()
			);
			return true;
		}

		if (bestIsolatedCandidate != null) {
			String key = bestIsolatedCandidate.formatDetailedDisplay();
			if (key.equalsIgnoreCase(lastCandidateDisplay)) {
				candidateConfirmCount++;
			} else {
				lastCandidateDisplay = key;
				candidateConfirmCount = 1;
			}
			if (immediateManual || candidateConfirmCount >= 2) {
				PetTracker.getInstance().updatePet(
					bestIsolatedCandidate.type(), bestIsolatedCandidate.name(), bestIsolatedCandidate.level(),
					bestIsolatedCandidate.rarity(), true, "Begleiter-Scan"
				);
				return true;
			}
		} else {
			candidateConfirmCount = 0;
			lastCandidateDisplay = "";
		}
		return false;
	}

	private static Component extractEntityLabelComponent(Entity entity) {
		if (entity instanceof Display.TextDisplay td && td.getText() != null && !td.getText().getString().isBlank()) {
			return td.getText();
		}
		if (entity.hasCustomName() && entity.getCustomName() != null && !entity.getCustomName().getString().isBlank()) {
			return entity.getCustomName();
		}
		for (Entity passenger : entity.getPassengers()) {
			Component pLabel = extractEntityLabelComponent(passenger);
			if (pLabel != null && !pLabel.getString().isBlank()) {
				return pLabel;
			}
		}
		if ((entity instanceof ArmorStand || entity instanceof Allay || entity instanceof IronGolem) && entity.getDisplayName() != null) {
			String disp = entity.getDisplayName().getString();
			if (!disp.equalsIgnoreCase("Armor Stand") && !disp.equalsIgnoreCase("Rüstungsständer")
				&& !disp.equalsIgnoreCase("Allay") && !disp.equalsIgnoreCase("Hilfsgeist")
				&& !disp.equalsIgnoreCase("Iron Golem") && !disp.equalsIgnoreCase("Eisengolem")) {
				return entity.getDisplayName();
			}
		}
		return null;
	}

	private static String extractRarityHintFromComponent(Component comp) {
		if (comp == null) {
			return "";
		}
		final String[] found = {""};
		comp.visit((Style style, String text) -> {
			if (found[0].isEmpty() && style != null && style.getColor() != null) {
				TextColor tc = style.getColor();
				String r = PetTracker.rarityFromMinecraftColorRgb(tc.getValue());
				if (!r.isEmpty() && text != null && !text.trim().isEmpty()) {
					found[0] = r;
				}
			}
			return Optional.empty();
		}, Style.EMPTY);
		return found[0];
	}

	private static boolean isCompanionOrHologramEntity(Entity entity) {
		return entity instanceof ArmorStand
			|| entity instanceof Display.TextDisplay
			|| entity instanceof Display.ItemDisplay
			|| entity instanceof Allay
			|| entity instanceof IronGolem
			|| entity instanceof AmbientCreature
			|| entity.isNoGravity();
	}

	private static boolean containsOtherPlayerName(String lowerLabel, String selfLower, List<String> otherPlayersLower) {
		for (String other : otherPlayersLower) {
			if (other.isBlank() || other.equals(selfLower)) {
				continue;
			}
			if (Pattern.compile("\\b" + Pattern.quote(other) + "\\b").matcher(lowerLabel).find()) {
				return true;
			}
		}
		return false;
	}
}
