package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.worldselection.CreateWorldCallback;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 安全桥接原版 CreateWorldScreen 的创建状态机、数据包与实验性入口。 */
@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenAccessor {
	@Accessor("uiState")
	WorldCreationUiState fancymc$getUiState();

	@Accessor("onClose")
	Runnable fancymc$getOnClose();

	@Accessor("createWorldCallback")
	CreateWorldCallback fancymc$getCreateWorldCallback();

	@Accessor("packValidator")
	DirectoryValidator fancymc$getPackValidator();

	@Accessor("recreated")
	boolean fancymc$isRecreated();

	@Invoker("onCreate")
	void fancymc$invokeOnCreate();

	@Invoker("openDataPackSelectionScreen")
	void fancymc$invokeOpenDataPackSelectionScreen(WorldDataConfiguration config);

	@Invoker("openExperimentsScreen")
	void fancymc$invokeOpenExperimentsScreen(WorldDataConfiguration config);

	@Invoker("removeTempDataPackDir")
	void fancymc$invokeRemoveTempDataPackDir();
}
