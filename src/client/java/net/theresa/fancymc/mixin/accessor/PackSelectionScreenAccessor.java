package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.nio.file.Path;
import java.util.List;

/** 只读访问原版 PackSelectionScreen 的模型、包目录与拖拽拷贝方法。 */
@Mixin(PackSelectionScreen.class)
public interface PackSelectionScreenAccessor {
	@Accessor("model")
	PackSelectionModel fancymc$getModel();

	@Accessor("packDir")
	Path fancymc$getPackDir();

	@Invoker("closeWatcher")
	void fancymc$invokeCloseWatcher();

	@Invoker("copyPacks")
	static void fancymc$invokeCopyPacks(Minecraft minecraft, List<Path> files, Path packDir) {
		throw new AssertionError();
	}
}
