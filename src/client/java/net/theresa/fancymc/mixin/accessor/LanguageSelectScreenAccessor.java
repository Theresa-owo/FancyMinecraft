package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.resources.language.LanguageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 只读访问原版 LanguageSelectScreen 语言管理器。 */
@Mixin(LanguageSelectScreen.class)
public interface LanguageSelectScreenAccessor {
	@Accessor("languageManager")
	LanguageManager fancymc$getLanguageManager();
}
