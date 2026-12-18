package com.veylorsky.economy;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Verfolgt reale Einnahmen, Ausgaben, Netto-Gewinn/Verlust und Coins/Stunde innerhalb der aktuellen Session.
 */
public final class ProfitTracker {
	public record Transaction(long timestampMs, double delta, String source, String detail) {
	}

	private static final int MAX_HISTORY = 100;
	private static final ProfitTracker INSTANCE = new ProfitTracker();

	private long sessionStartMs = System.currentTimeMillis();
	private double totalIncome = 0.0;
	private double totalExpense = 0.0;
	private final Deque<Transaction> recentTransactions = new ArrayDeque<>();

	public static ProfitTracker getInstance() {
		return INSTANCE;
	}

	public synchronized void resetSession() {
		this.sessionStartMs = System.currentTimeMillis();
		this.totalIncome = 0.0;
		this.totalExpense = 0.0;
		this.recentTransactions.clear();
	}

	public synchronized void recordIncome(double amount, String source, String detail) {
		if (amount <= 0) {
			return;
		}
		totalIncome += amount;
		pushTransaction(amount, source, detail);
	}

	public synchronized void recordExpense(double amount, String source, String detail) {
		if (amount <= 0) {
			return;
		}
		totalExpense += amount;
		pushTransaction(-amount, source, detail);
	}

	private void pushTransaction(double delta, String source, String detail) {
		recentTransactions.addFirst(new Transaction(System.currentTimeMillis(), delta, source, detail));
		while (recentTransactions.size() > MAX_HISTORY) {
			recentTransactions.removeLast();
		}
	}

	public synchronized double getTotalIncome() {
		return totalIncome;
	}

	public synchronized double getTotalExpense() {
		return totalExpense;
	}

	public synchronized double getNetProfit() {
		return totalIncome - totalExpense;
	}

	public synchronized double getCoinsPerHour() {
		long elapsedMs = Math.max(10_000L, System.currentTimeMillis() - sessionStartMs);
		double hours = elapsedMs / 3_600_000.0;
		return getNetProfit() / hours;
	}

	public synchronized boolean hasRecordedActivity() {
		return !recentTransactions.isEmpty();
	}

	public synchronized List<Transaction> getRecentTransactions(int limit) {
		List<Transaction> list = new ArrayList<>(Math.min(limit, recentTransactions.size()));
		int i = 0;
		for (Transaction t : recentTransactions) {
			if (i++ >= limit) {
				break;
			}
			list.add(t);
		}
		return list;
	}
}
