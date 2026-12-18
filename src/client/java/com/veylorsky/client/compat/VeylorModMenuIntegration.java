package com.veylorsky.client.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import com.veylorsky.client.ui.VeylorConfigScreen;

/**
 * Integration in das Fabric Mod Menu, sodass die Einstellungen direkt über das Mod-Menü geöffnet werden können.
 */
public final class VeylorModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return VeylorConfigScreen::new;
	}
}
