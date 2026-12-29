package fishdelivery.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
	@Accessor("leftPos")
	int fdh$getLeftPos();

	@Accessor("topPos")
	int fdh$getTopPos();

	@Accessor("imageWidth")
	int fdh$getImageWidth();
}
