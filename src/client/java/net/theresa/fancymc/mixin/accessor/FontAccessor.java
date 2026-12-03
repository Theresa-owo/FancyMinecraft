package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 字体提供器只读访问器：允许渲染器实时查询当前有效的 [Font.Provider]，
 * 彻底避免在资源包重载后持有已关闭旧 [net.minecraft.client.gui.font.FontSet] 的过期引用。
 */
@Mixin(Font.class)
public interface FontAccessor {
	@Accessor("provider")
	Font.Provider fancymc$getProvider();
}
