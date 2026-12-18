package com.veylorsky.client.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Schnittstelle für alle verschieb- und skalierbaren HUD-Module.
 */
public interface HudWidget {
	String getId();

	String getDisplayName();

	int getBaseWidth();

	int getBaseHeight();

	/**
	 * Gibt true zurück, wenn aktuell reale Spieldaten zum Anzeigen vorliegen.
	 * Verhindert leere oder mit Fake-Daten gefüllte Boxen im normalen Gameplay.
	 */
	boolean hasLiveData();

	/**
	 * Rendert das Widget im lokalen Koordinatensystem (0, 0) bis (getBaseWidth(), getBaseHeight()).
	 * Wenn {@code previewMode} true ist (im HUD-Editor), wird die Layout-Vorschau klar markiert.
	 */
	void render(GuiGraphicsExtractor g, Font font, boolean previewMode);
}
