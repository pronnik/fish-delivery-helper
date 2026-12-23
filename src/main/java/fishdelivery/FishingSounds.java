package fishdelivery;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Decides whether a sound sent by the server should be muted. Called from ClientPacketListenerMixin. */
public final class FishingSounds {
	private FishingSounds() {}

	public static boolean soundLog = false;
	private static final Set<String> logged = Collections.synchronizedSet(new HashSet<>());

	public static String id(Holder<SoundEvent> sound) {
		try {
			return String.valueOf(sound.value().location());
		} catch (Exception e) {
			return "?";
		}
	}

	/** Sound at a position (bobber throw / splash / retrieve). */
	public static boolean shouldMute(Holder<SoundEvent> sound, double x, double y, double z) {
		String id = id(sound);
		log(id);
		ModConfig cfg = FishDeliveryClient.config();
		if (cfg == null || !cfg.muteOthersFishing || !cfg.fishingSounds.contains(id)) return false;
		return !isMine(x, y, z, cfg.ownSoundRadius);
	}

	/** Sound attached to an entity. */
	public static boolean shouldMuteEntity(Holder<SoundEvent> sound, int entityId) {
		String id = id(sound);
		log(id);
		ModConfig cfg = FishDeliveryClient.config();
		if (cfg == null || !cfg.muteOthersFishing || !cfg.fishingSounds.contains(id)) return false;
		Minecraft mc = Minecraft.getInstance();
		Player me = mc.player;
		if (me == null || mc.level == null) return false;
		if (entityId == me.getId()) return false;
		FishingHook myHook = me.fishing;
		if (myHook != null && entityId == myHook.getId()) return false;
		Entity e = mc.level.getEntity(entityId);
		if (e instanceof FishingHook hook && hook.getPlayerOwner() == me) return false;
		return true;
	}

	private static boolean isMine(double x, double y, double z, double radius) {
		Player me = Minecraft.getInstance().player;
		if (me == null) return true;
		double r2 = radius * radius;
		if (me.distanceToSqr(x, y, z) <= r2) return true;
		FishingHook hook = me.fishing;
		return hook != null && hook.distanceToSqr(x, y, z) <= r2;
	}

	private static void log(String id) {
		if (!soundLog || !logged.add(id)) return;
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> Messages.chat(Component.literal("звук: " + id)));
	}

	public static void resetLog() {
		logged.clear();
	}
}
