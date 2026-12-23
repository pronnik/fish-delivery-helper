package fishdelivery;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class Messages {
	private Messages() {}

	public static Component prefixed(Component msg) {
		return Component.literal("[FDH] ").withStyle(ChatFormatting.AQUA).append(msg.copy().withStyle(ChatFormatting.WHITE));
	}

	public static void chat(Component msg) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui != null) mc.gui.hud.getChat().addClientSystemMessage(prefixed(msg));
	}
}
