package fishdelivery.mixin;

import fishdelivery.DeliveryHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the deliveries list on top of the normal HUD. */
@Mixin(Gui.class)
public class GuiMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void fdh$renderHud(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
		DeliveryHud.render(graphics);
	}
}
