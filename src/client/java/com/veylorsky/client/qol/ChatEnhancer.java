package com.veylorsky.client.qol;

import com.veylorsky.client.core.LiveGameDataTracker;
import com.veylorsky.client.core.VeylorServerDetector;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.config.ModConfig;
import com.veylorsky.util.GermanNumberParser;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Verbessert den Chat (Zeitstempel, Spam-/Duplikat-Schutz, Leerzeilen-Filter),
 * erkennt gesendete Befehle (z. B. {@code /mines}) und leitet System-/Title-Nachrichten
 * getrennt vom globalen Spieler-Chat an den Live-Tracker weiter.
 */
public final class ChatEnhancer {
	private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

	private String lastMessageClean = "";
	private long lastMessageTimeMs = 0L;
	private int repeatCount = 1;

	public void register() {
		ClientSendMessageEvents.COMMAND.register(command -> {
			MinesAutoDepositManager.getInstance().onCommandSent(command);
			HomePetAutoEquipManager.getInstance().onCommandSent(command, Minecraft.getInstance());
		});

		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay) {
				return true;
			}
			LiveGameDataTracker.getInstance().onSystemGameMessage(message);
			if (message != null) {
				HomePetAutoEquipManager.getInstance().onSystemMessage(message.getString());
			}
			return shouldAllowMessage(message);
		});

		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
			if (overlay) {
				return message;
			}
			return decorateMessage(message);
		});

		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, timestamp) -> {
			LiveGameDataTracker.getInstance().onPlayerChatMessage(message);
		});

		ClientReceiveMessageEvents.TITLE.register(title -> {
			LiveGameDataTracker.getInstance().onTitleReceived(title);
		});
		ClientReceiveMessageEvents.SUBTITLE.register(subtitle -> {
			if (subtitle != null) {
				VeylorServerDetector.getInstance().updateHint(subtitle.getString());
			}
		});
	}

	private boolean shouldAllowMessage(Component message) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || message == null) {
			return true;
		}
		String clean = GermanNumberParser.stripFormatting(message.getString());
		if (cfg.chatHideEmptyLines && clean.isBlank()) {
			return false;
		}
		if (cfg.chatHideSpamAds && VeylorServerDetector.getInstance().isOnVeylor()) {
			String lower = clean.toLowerCase(Locale.ROOT);
			if ((lower.contains("[werbung]") || lower.contains("[ad]") || lower.contains("vote für uns"))
				&& !lower.contains("bazaar") && !lower.contains("auktion")) {
				return false;
			}
		}
		return true;
	}

	private Component decorateMessage(Component message) {
		ModConfig cfg = ConfigManager.getInstance().getConfig();
		if (!cfg.modEnabled || message == null) {
			return message;
		}
		String clean = GermanNumberParser.stripFormatting(message.getString());
		long now = System.currentTimeMillis();

		MutableComponent result = Component.empty();
		if (cfg.chatTimestamps && !clean.isBlank()) {
			String ts = "[" + LocalTime.now().format(TIME_FMT) + "] ";
			result.append(Component.literal(ts).withStyle(ChatFormatting.DARK_GRAY));
		}
		result.append(message.copy());

		if (cfg.chatCompactDuplicates && !clean.isBlank()) {
			if (clean.equals(lastMessageClean) && (now - lastMessageTimeMs) < 12_000L) {
				repeatCount++;
				result.append(Component.literal(" [x" + repeatCount + "]").withStyle(ChatFormatting.AQUA));
			} else {
				lastMessageClean = clean;
				repeatCount = 1;
			}
			lastMessageTimeMs = now;
		}

		return result;
	}
}
