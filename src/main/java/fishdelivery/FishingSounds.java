package fishdelivery;

import fishdelivery.mixin.FishingHookAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Mutes other players' fishing sounds. "Mine or not" is decided by WHAT YOU DID, not by distance:
 *  - you used the rod with no bobber out  -> the next throw sound is yours;
 *  - you used the rod with a bobber out   -> the next retrieve sound (and plugin catch sounds right after) are yours;
 *  - your own bobber starts biting        -> the splash is yours.
 * Every other fishing sound is muted, wherever its owner stands.
 *
 * The splash packet arrives a moment BEFORE the "biting" state of the bobber, so a splash heard while your
 * bobber is in the water is held back for a few ticks and replayed if your bobber turns out to be biting.
 */
public final class FishingSounds {
	private FishingSounds() {}

	private static final String THROW = "minecraft:entity.fishing_bobber.throw";
	private static final String RETRIEVE = "minecraft:entity.fishing_bobber.retrieve";
	private static final String SPLASH = "minecraft:entity.fishing_bobber.splash";

	/** How long after your action its sound may arrive (covers ping), in ticks. */
	private static final int ACTION_WINDOW = 40;
	/** Plugin catch sounds allowed this long after your own retrieve, in ticks. */
	private static final int CATCH_WINDOW = 40;
	/** How long a held-back splash waits for your bobber to show "biting", in ticks. */
	private static final int SPLASH_HOLD = 6;

	public static boolean soundLog = false;
	private static final Set<String> logged = Collections.synchronizedSet(new HashSet<>());

	private static long tick;
	private static long throwUntil = -1, retrieveUntil = -1, catchUntil = -1, ownBiteAt = -100;
	private static boolean wasBiting;
	private static ClientboundSoundPacket heldSplash;
	private static long heldUntil;

	// ------------------------------------------------------------------------------------------ own actions

	/** Fabric UseItemCallback (client side): you used a fishing rod. */
	public static InteractionResult onUseItem(Player player, net.minecraft.world.level.Level level,
											  net.minecraft.world.InteractionHand hand) {
		if (level.isClientSide() && player == Minecraft.getInstance().player
				&& player.getItemInHand(hand).getItem() instanceof FishingRodItem) {
			if (player.fishing == null) throwUntil = tick + ACTION_WINDOW;
			else {
				retrieveUntil = tick + ACTION_WINDOW;
				catchUntil = tick + ACTION_WINDOW + CATCH_WINDOW;
			}
		}
		return InteractionResult.PASS;
	}

	public static void tick(Minecraft mc) {
		tick++;
		Player me = mc.player;
		boolean biting = me != null && me.fishing != null && ((FishingHookAccessor) me.fishing).fdh$isBiting();
		if (biting && !wasBiting) {
			ownBiteAt = tick;
			if (heldSplash != null) { // the splash we held back was ours: play it now
				replay(mc, heldSplash);
				heldSplash = null;
				ownBiteAt = -100;   // consumed
			}
		}
		wasBiting = biting;
		if (heldSplash != null && tick > heldUntil) heldSplash = null; // not ours: stays muted
	}

	// ------------------------------------------------------------------------------------------ decisions

	/** Positional sound from the server. Return true to drop it. */
	public static boolean shouldMute(ClientboundSoundPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.isSameThread()) return false; // decide on the game thread
		ModConfig cfg = FishDeliveryClient.config();
		String id = id(packet.getSound());
		if (cfg == null || !cfg.muteOthersFishing || !cfg.fishingSounds.contains(id) || mc.player == null) {
			if (cfg != null && cfg.muteOthersFishing) log(id, "не звук рыбалки");
			return false;
		}
		boolean mine;
		switch (id) {
			case THROW -> mine = consume(() -> throwUntil, v -> throwUntil = v);
			case RETRIEVE -> mine = consume(() -> retrieveUntil, v -> retrieveUntil = v);
			case SPLASH -> {
				if (tick - ownBiteAt <= 3) { // the biting state came first this time
					ownBiteAt = -100;
					mine = true;
				} else {
					if (mc.player.fishing != null && heldSplash == null) { // maybe ours: wait for "biting"
						heldSplash = packet;
						heldUntil = tick + SPLASH_HOLD;
						log(id, "ждём поклёвку своего поплавка");
						return true;
					}
					mine = false;
				}
			}
			default -> mine = tick <= catchUntil; // plugin sounds added via /fdh mutefishing add
		}
		log(id, mine ? "ваш" : "заглушен");
		return !mine;
	}

	/** Sound attached to an entity: yours if the entity is you or your bobber. */
	public static boolean shouldMuteEntity(Holder<SoundEvent> sound, int entityId) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.isSameThread()) return false;
		ModConfig cfg = FishDeliveryClient.config();
		String id = id(sound);
		Player me = mc.player;
		if (cfg == null || !cfg.muteOthersFishing || !cfg.fishingSounds.contains(id) || me == null || mc.level == null) return false;
		Entity e = mc.level.getEntity(entityId);
		boolean mine = entityId == me.getId() || (e instanceof FishingHook h && h.getPlayerOwner() == me);
		log(id, mine ? "ваш" : "заглушен");
		return !mine;
	}

	// ------------------------------------------------------------------------------------------ helpers

	private interface Getter { long get(); }
	private interface Setter { void set(long v); }

	/** True (and closes the window) if we are inside the expected window for this sound. */
	private static boolean consume(Getter until, Setter set) {
		if (tick <= until.get()) {
			set.set(-1);
			return true;
		}
		return false;
	}

	private static void replay(Minecraft mc, ClientboundSoundPacket p) {
		if (mc.level == null) return;
		mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(), p.getSound().value(), p.getSource(),
				p.getVolume(), p.getPitch(), false);
		log(id(p.getSound()), "ваш (поклёвка)");
	}

	public static String id(Holder<SoundEvent> sound) {
		try {
			return String.valueOf(sound.value().location());
		} catch (Exception e) {
			return "?";
		}
	}

	private static void log(String id, String verdict) {
		if (!soundLog || !logged.add(id + "|" + verdict)) return;
		Messages.chat(Component.literal("звук: " + id + " — " + verdict));
	}

	public static void resetLog() {
		logged.clear();
	}
}
