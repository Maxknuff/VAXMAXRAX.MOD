package com.veylorsky.config;

/**
 * Speichert Position, Skalierung und Sichtbarkeit eines einzelnen HUD-Widgets.
 * Positionen werden relativ zur Bildschirmgröße (0.0 bis 1.0) gespeichert,
 * sodass Layouts bei verschiedenen Auflösungen sauber erhalten bleiben.
 */
public final class HudWidgetConfig {
	public boolean enabled;
	public double xPercent;
	public double yPercent;
	public double scale;

	public HudWidgetConfig() {
		this(true, 0.02, 0.05, 1.0);
	}

	public HudWidgetConfig(boolean enabled, double xPercent, double yPercent, double scale) {
		this.enabled = enabled;
		this.xPercent = clamp(xPercent, 0.0, 0.95);
		this.yPercent = clamp(yPercent, 0.0, 0.95);
		this.scale = clamp(scale, 0.5, 2.0);
	}

	public HudWidgetConfig copy() {
		return new HudWidgetConfig(this.enabled, this.xPercent, this.yPercent, this.scale);
	}

	public void clampValues() {
		this.xPercent = clamp(this.xPercent, 0.0, 0.95);
		this.yPercent = clamp(this.yPercent, 0.0, 0.95);
		this.scale = clamp(this.scale, 0.5, 2.0);
	}

	private static double clamp(double val, double min, double max) {
		return Math.max(min, Math.min(max, val));
	}
}
