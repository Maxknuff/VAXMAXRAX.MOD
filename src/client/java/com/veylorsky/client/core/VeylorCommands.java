package com.veylorsky.client.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.veylorsky.client.VeylorSkyClient;
import com.veylorsky.client.miner.MinerMacroController;
import com.veylorsky.client.ui.HudEditorScreen;
import com.veylorsky.client.ui.QuickMenuScreen;
import com.veylorsky.client.ui.VeylorConfigScreen;
import com.veylorsky.config.ConfigManager;
import com.veylorsky.economy.FarmingSessionTracker;
import com.veylorsky.economy.PriceCache;
import com.veylorsky.economy.ProfitTracker;
import com.veylorsky.skyblock.DungeonTracker;
import com.veylorsky.skyblock.IslandLevelCalculator;
import com.veylorsky.skyblock.PetTracker;
import com.veylorsky.skyblock.SessionManager;
import com.veylorsky.skyblock.SkillTracker;
import com.veylorsky.util.NumberFormatter;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

/**
 * Registriert Client-Befehle (/veylor, /vs, /veylorsky) für direkten Zugriff auf Menüs, HUD-Editor und Status.
 */
public final class VeylorCommands {
	public void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			registerRoot(dispatcher, "veylor");
			registerRoot(dispatcher, "vs");
			registerRoot(dispatcher, "veylorsky");
		});
	}

	private void registerRoot(CommandDispatcher<FabricClientCommandSource> dispatcher, String name) {
		LiteralArgumentBuilder<FabricClientCommandSource> root = ClientCommands.literal(name)
			.executes(ctx -> {
				VeylorSkyClient.scheduleScreenOpen(() -> new VeylorConfigScreen(null));
				return 1;
			})
			.then(ClientCommands.literal("hud").executes(ctx -> {
				VeylorSkyClient.scheduleScreenOpen(() -> new HudEditorScreen(null));
				return 1;
			}))
			.then(ClientCommands.literal("quick").executes(ctx -> {
				VeylorSkyClient.scheduleScreenOpen(() -> new QuickMenuScreen(null));
				return 1;
			}))
			.then(ClientCommands.literal("status").executes(ctx -> {
				VeylorServerDetector det = VeylorServerDetector.getInstance();
				ProfitTracker profit = ProfitTracker.getInstance();
				var sb = LiveGameDataTracker.getInstance().getScoreboardData();
				String coins = sb.coins() != null ? NumberFormatter.formatExactCoins(sb.coins()) : "-";
				ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §fModus: §a" + det.getCurrentMode().getDisplayName()
					+ " §7| Coins: §6" + coins
					+ " §7| Features: " + (det.areServerFeaturesActive() ? "§aAktiv" : "§ePausiert")
					+ " §7| Preis-Cache: §b" + PriceCache.getInstance().size()
					+ " §7| Profit: §6" + NumberFormatter.formatSignedCoins(profit.getNetProfit())
					+ " §7| Skills: §b" + SkillTracker.getInstance().getAllSkills().size()));
				return 1;
			}))
			.then(ClientCommands.literal("debug")
				.then(ClientCommands.literal("scoreboard").executes(ctx -> {
					var live = LiveGameDataTracker.getInstance();
					live.logDiagnosticSnapshotNow("/vs debug scoreboard");
					var snap = live.getDiagnosticSnapshot();
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §fScoreboard-Diagnose: Quelle=§b" + snap.sourceSlot()
						+ " §f| Obj=§e" + snap.objectiveName()
						+ " §f| Zeilen=§b" + snap.lines().size()
						+ " §f| Coins=§6" + (snap.parsedCoins() != null ? NumberFormatter.formatExactCoins(snap.parsedCoins()) : "Keine")
						+ " §7(" + snap.coinReason() + ")"));
					for (var l : snap.lines()) {
						ctx.getSource().sendFeedback(Component.literal("§7#" + l.index() + " [" + l.teamName() + "/" + l.formatType() + "] §f"
							+ com.veylorsky.util.GermanNumberParser.stripFormatting(l.combinedLine())));
					}
					return 1;
				})))
			.then(ClientCommands.literal("backup").executes(ctx -> {
				try {
					Path p = ConfigManager.getInstance().exportBackup(null);
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §aBackup gespeichert: §f" + p.getFileName()));
				} catch (Exception e) {
					ctx.getSource().sendError(Component.literal("Backup fehlgeschlagen: " + e.getMessage()).withStyle(ChatFormatting.RED));
				}
				return 1;
			}))
			.then(ClientCommands.literal("session")
				.then(ClientCommands.literal("start").executes(ctx -> {
					LiveGameDataTracker.getInstance().startFullSession();
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §aSession gestartet! XP, Coins & Farming werden ab 00:00 sekundengenau erfasst."));
					return 1;
				}))
				.then(ClientCommands.literal("stop").executes(ctx -> {
					LiveGameDataTracker.getInstance().endFullSession();
					long now = System.currentTimeMillis();
					String dur = NumberFormatter.formatDurationMs(SessionManager.getInstance().getElapsedMs(now));
					double xp = SkillTracker.getInstance().getTotalSessionXpGained();
					double xpH = SkillTracker.getInstance().getSessionTotalXpPerHour(now);
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §eSession beendet (§f" + dur
						+ "§e) | XP: §a+" + NumberFormatter.formatCoins(xp) + " §7(" + NumberFormatter.formatCoins(xpH) + "/h)"
						+ " §7| Market-Ertrag: §6" + NumberFormatter.formatCoins(FarmingSessionTracker.getInstance().getMarketSellValueGained())));
					return 1;
				})))
			.then(ClientCommands.literal("pet").executes(ctx -> {
				LiveGameDataTracker.getInstance().refreshPetNow(Minecraft.getInstance());
				var pet = PetTracker.getInstance().getActivePet();
				if (pet != null) {
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §6Aktuelles Pet: §f" + pet.formatDisplay()
						+ " §7(" + pet.source() + ")"));
				} else {
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §7Aktuell kein eigenes Pet sicher erkannt."));
				}
				return 1;
			}))
			.then(ClientCommands.literal("island")
				.executes(ctx -> sendIslandReport(ctx.getSource()))
				.then(ClientCommands.argument("ziellevel", IntegerArgumentType.integer(0, 1000)).executes(ctx -> {
					int target = IntegerArgumentType.getInteger(ctx, "ziellevel");
					ConfigManager.getInstance().getConfig().islandTargetLevel = target;
					ConfigManager.getInstance().save();
					return sendIslandReport(ctx.getSource());
				})))
			.then(ClientCommands.literal("miner")
				.then(ClientCommands.literal("start").executes(ctx -> {
					MinerMacroController.getInstance().start(Minecraft.getInstance());
					return 1;
				}))
				.then(ClientCommands.literal("pause").executes(ctx -> {
					MinerMacroController.getInstance().pause(Minecraft.getInstance(), "Manuell pausiert (/vs miner pause)");
					return 1;
				}))
				.then(ClientCommands.literal("resume").executes(ctx -> {
					MinerMacroController.getInstance().resume(Minecraft.getInstance());
					return 1;
				}))
				.then(ClientCommands.literal("stop").executes(ctx -> {
					MinerMacroController.getInstance().emergencyStop(Minecraft.getInstance(), "Manuell beendet (/vs miner stop)");
					return 1;
				}))
				.then(ClientCommands.literal("defaults").executes(ctx -> {
					MinerMacroController.getInstance().resetToVeylorDefaults(Minecraft.getInstance());
					return 1;
				}))
				.then(ClientCommands.literal("startpos")
					.then(ClientCommands.argument("x", IntegerArgumentType.integer())
						.then(ClientCommands.argument("footY", IntegerArgumentType.integer())
							.then(ClientCommands.argument("z", IntegerArgumentType.integer())
								.then(ClientCommands.argument("miningY", IntegerArgumentType.integer()).executes(ctx -> {
									double sx = IntegerArgumentType.getInteger(ctx, "x") + 0.5;
									double sy = IntegerArgumentType.getInteger(ctx, "footY");
									double sz = IntegerArgumentType.getInteger(ctx, "z") + 0.5;
									int my = IntegerArgumentType.getInteger(ctx, "miningY");
									MinerMacroController.getInstance().setStartPositionManual(Minecraft.getInstance(), sx, sy, sz, my, null);
									return 1;
								}))))))
				.then(ClientCommands.literal("reset").executes(ctx -> {
					MinerMacroController.getInstance().resetProgress(Minecraft.getInstance());
					return 1;
				}))
				.then(ClientCommands.literal("status").executes(ctx -> {
					MinerMacroController ctrl = MinerMacroController.getInstance();
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky Miner] §fStatus: §e" + ctrl.getStatus().displayName
						+ " §7(" + ctrl.getPhase().displayName + ")"
						+ " §7| Ebene: §b" + ctrl.getCurrentLayer()
						+ " §7(Abbau Y=" + ctrl.getCurrentLayerY() + ", Fuß Y=" + (int) Math.rint(ctrl.getCurrentFootY()) + ")"
						+ " §7| Mitte: §f" + ctrl.getCurrentCenterLabel() + " → " + ctrl.getNextCenterLabel()
						+ " §7| Richtung: §f" + ctrl.getCurrentHeadingLabel()
						+ " §7| Bereiche: §a" + ctrl.getCompletedCellsCount() + " / " + ctrl.getTotalCellsPerLayer()
						+ " §7(" + String.format(java.util.Locale.GERMANY, "%.1f %%", ctrl.getProgressPercent()) + ")"));
					return 1;
				})))
			.then(ClientCommands.literal("dungeon")
				.then(ClientCommands.literal("start").executes(ctx -> {
					DungeonTracker.getInstance().startRun("Manueller Run");
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §aDungeon-Timer gestartet."));
					return 1;
				}))
				.then(ClientCommands.literal("stop").executes(ctx -> {
					DungeonTracker.getInstance().endRun(true);
					ctx.getSource().sendFeedback(Component.literal("§b[VeylorSky] §eDungeon-Timer beendet."));
					return 1;
				})));

		dispatcher.register(root);
	}

	private static int sendIslandReport(FabricClientCommandSource source) {
		int targetCfg = ConfigManager.getInstance().getConfig().islandTargetLevel;
		var r = IslandLevelCalculator.getInstance().computeReport(targetCfg);
		String cur = r.currentLevel() != null ? String.valueOf(r.currentLevel()) : "Unbekannt";
		if (r.hasExactValue()) {
			source.sendFeedback(Component.literal("§b[VeylorSky] §fIsland Level: §a" + cur
				+ " §7| Ziel: §b" + r.targetLevel()
				+ " §7| Wert: §6" + NumberFormatter.formatExactCoins(r.currentValue())
				+ " / " + NumberFormatter.formatExactCoins(r.targetRequiredValue())
				+ " §7| Fehlend: §e" + NumberFormatter.formatExactCoins(r.missingValue())
				+ " §7(§b" + NumberFormatter.formatExactCoins(r.requiredDiamondBlocks()) + " Diamantblöcke§7)"));
		} else {
			source.sendFeedback(Component.literal("§b[VeylorSky] §fIsland Level: §a" + cur
				+ " §7| Ziel: §b" + r.targetLevel()
				+ " §7(Benötigt: §6" + NumberFormatter.formatExactCoins(r.targetRequiredValue())
				+ "§7). Führe §b/is level §7für den exakten Inselwert aus."));
		}
		return 1;
	}
}
