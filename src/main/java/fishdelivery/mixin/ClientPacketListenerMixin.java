package fishdelivery.mixin;

import fishdelivery.FishingSounds;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drops fishing sounds of other players before they are played. */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
	private void fdh$muteFishing(ClientboundSoundPacket packet, CallbackInfo ci) {
		if (FishingSounds.shouldMute(packet.getSound(), packet.getX(), packet.getY(), packet.getZ())) ci.cancel();
	}

	@Inject(method = "handleSoundEntityEvent", at = @At("HEAD"), cancellable = true)
	private void fdh$muteFishingEntity(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		if (FishingSounds.shouldMuteEntity(packet.getSound(), packet.getId())) ci.cancel();
	}
}
