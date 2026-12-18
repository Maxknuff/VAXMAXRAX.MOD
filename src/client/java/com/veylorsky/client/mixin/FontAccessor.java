package com.veylorsky.client.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Font.class)
public interface FontAccessor {
	@Invoker("getGlyph")
	BakedGlyph veylorsky$getGlyph(int codepoint, Style style);
}
