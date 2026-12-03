package net.theresa.fancymc.mixin.accessor;

import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.function.Consumer;

/** 只读访问 PackSelectionModel 底层仓库与应用回调，供安全重绑刷新回调。 */
@Mixin(PackSelectionModel.class)
public interface PackSelectionModelAccessor {
	@Accessor("repository")
	PackRepository fancymc$getRepository();

	@Accessor("output")
	Consumer<PackRepository> fancymc$getOutput();
}
