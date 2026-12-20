package com.veylorsky.miner;

/**
 * Shortest yaw path, eased at both ends, with a shallow arc on wide turns.
 * Übernommen aus GrubenMiner 1.3.1 (für Minecraft 26.3).
 */
public final class Aim {
	public float yaw;
	public float pitch;
	private float fromYaw;
	private float fromPitch;
	private float dx;
	private float dy;
	private int frame;
	private int duration;

	public void reset() {
		duration = 0;
	}

	private static float wrap(float angle) {
		return angle - 360f * (float) Math.floor((angle + 180f) / 360f);
	}

	public boolean step(float currentYaw, float currentPitch, float toYaw, float toPitch) {
		if (duration == 0 || Math.abs(wrap(currentYaw - yaw)) > 1 || Math.abs(currentPitch - pitch) > 1
			|| Math.abs(wrap(toYaw - fromYaw - dx)) > 1 || Math.abs(toPitch - fromPitch - dy) > 1) {
			fromYaw = currentYaw;
			fromPitch = currentPitch;
			dx = wrap(toYaw - currentYaw);
			dy = toPitch - currentPitch;
			duration = Math.max(1, (int) Math.ceil(Math.hypot(dx, dy) / 11));
			frame = 0;
		}
		double t = (double) Math.min(++frame, duration) / duration;
		double u = t * t * (3 - 2 * t);
		double arc = Math.min(6, Math.abs(dx) * .05) * 4 * u * (1 - u);
		yaw = (float) (fromYaw + dx * u);
		pitch = (float) (fromPitch + dy * u + (fromPitch + toPitch > 0 ? -arc : arc));
		if (frame < duration) {
			return false;
		}
		yaw = currentYaw + wrap(toYaw - currentYaw);
		pitch = toPitch;
		return true;
	}
}
