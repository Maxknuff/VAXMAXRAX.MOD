package com.veylorsky.client.core;

import com.veylorsky.skyblock.PetTracker;
import com.veylorsky.util.GermanNumberParser;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Sucht sicher nach dem eigenen aktiven Pet in den sichtbaren Client-Entities und Hologrammen
 * rund um den Spieler (inkl. hinter dem Spieler fliegender Begleiter auf Veylor).
 *
 * Sicherheitsregeln gegen Verwechslungen:
 * - Lehnt Kampf-Mobs (mit HP-Anzeigen wie 100/100 ❤) strikt ab.
 * - Lehnt Entities mit fremden Spielernamen strikt ab.
 * - Akzeptiert Pets ohne expliziten Besitzernamen nur dann, wenn kein fremder Spieler im 14-Block-Umkreis ist,
 *   es sich um eine Begleiter-/Hologramm-Entity nahe beim Spieler handelt und die Beobachtung stabil bestätigt wurde.
 */
public final class PetEntityScanner {
	private static final double OTHER_PLAYER_SAFE_RADIUS_SQR = 14.0 * 14.0;
	private static final double OWNER_PET_RADIUS_SQR = 9.0 * 9.0;
	private static final double UNTAGGED_PET_RADIUS_SQR = 6.0 * 6.0;

	private String lastCandidateDisplay = "";
	private int candidateConfirmCount = 0;

	public void reset() {
		lastCandidateDisplay = "";
		candidateConfirmCount = 0;
	}

	/**
	 * Führt einen Entity-Scan durch.
	 * @param immediateManual true beim manuellen Auslösen durch den Nutzer (erlaubt direkte Einzelbestätigung bei isoliertem Begleiter)
	 * @return true, wenn ein verifiziertes Pet erkannt und im {@link PetTracker} aktualisiert wurde
	 */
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

			String rawLabel = extractEntityLabel(entity);
			if (rawLabel.isBlank()) {
				continue;
			}
			String norm = GermanNumberParser.normalizeStyledUnicode(rawLabel);
			String lower = norm.toLowerCase(Locale.ROOT);

			// Fremde Spieler-Tags sofort ausschließen
			if (containsOtherPlayerName(lower, selfLower, otherPlayerNamesLower)) {
				continue;
			}

			boolean ownedByUuid = false;
			if (entity instanceof OwnableEntity ownable) {
				LivingEntity owner = ownable.getOwner();
				if (owner != null) {
					if (!owner.getUUID().equals(selfUuid)) {
						continue; // Gehört explizit einem anderen Spieler
					}
					ownedByUuid = true;
				}
			}

			boolean mentionsSelf = !selfLower.isBlank() && Pattern.compile("\\b" + Pattern.quote(selfLower) + "\\b").matcher(lower).find();
			boolean looksLikePetText = lower.contains("pet") || lower.contains("begleiter") || lower.contains("haustier")
				|| lower.contains("lv") || lower.contains("level") || lower.contains("stufe");

			if (!looksLikePetText && !ownedByUuid && !mentionsSelf) {
				continue;
			}

			PetTracker.PetInfo parsed = PetTracker.parsePetText(rawLabel, selfName, "Entity-Scan");
			if (parsed == null || parsed.name().isBlank()) {
				continue;
			}

			if (ownedByUuid || mentionsSelf) {
				int score = 100 + (parsed.level() != null ? 20 : 0) + (distSqr <= UNTAGGED_PET_RADIUS_SQR ? 10 : 0);
				if (score > bestScore) {
					bestScore = score;
					bestVerified = parsed;
				}
			} else if (!otherPlayerVeryClose && distSqr <= UNTAGGED_PET_RADIUS_SQR && isCompanionOrHologramEntity(entity) && parsed.level() != null) {
				// Kein expliziter Besitzername, aber kein anderer Spieler in 14 Blöcken und direkt am Spieler fliegend + klares Level
				int score = 50 + (lower.contains("pet") || lower.contains("begleiter") ? 15 : 0);
				if (score > bestIsoScore) {
					bestIsoScore = score;
					bestIsolatedCandidate = parsed;
				}
			}
		}

		if (bestVerified != null) {
			candidateConfirmCount = 0;
			lastCandidateDisplay = "";
			PetTracker.getInstance().updatePet(bestVerified.name(), bestVerified.level(), bestVerified.source());
			return true;
		}

		if (bestIsolatedCandidate != null) {
			String key = bestIsolatedCandidate.formatDisplay();
			if (key.equalsIgnoreCase(lastCandidateDisplay)) {
				candidateConfirmCount++;
			} else {
				lastCandidateDisplay = key;
				candidateConfirmCount = 1;
			}
			if (immediateManual || candidateConfirmCount >= 2) {
				PetTracker.getInstance().updatePet(bestIsolatedCandidate.name(), bestIsolatedCandidate.level(), "Begleiter-Scan");
				return true;
			}
		} else {
			candidateConfirmCount = 0;
			lastCandidateDisplay = "";
		}
		return false;
	}

	private static String extractEntityLabel(Entity entity) {
		if (entity instanceof Display.TextDisplay td && td.getText() != null) {
			String txt = td.getText().getString();
			if (!txt.isBlank()) {
				return txt;
			}
		}
		if (entity.hasCustomName() && entity.getCustomName() != null) {
			return entity.getCustomName().getString();
		}
		if ((entity instanceof ArmorStand || entity instanceof Allay) && entity.getDisplayName() != null) {
			String disp = entity.getDisplayName().getString();
			if (!disp.equalsIgnoreCase("Armor Stand") && !disp.equalsIgnoreCase("Rüstungsständer")
				&& !disp.equalsIgnoreCase("Allay") && !disp.equalsIgnoreCase("Hilfsgeist")) {
				return disp;
			}
		}
		return "";
	}

	private static boolean isCompanionOrHologramEntity(Entity entity) {
		return entity instanceof ArmorStand
			|| entity instanceof Display.TextDisplay
			|| entity instanceof Allay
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
