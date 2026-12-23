package fishdelivery;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** Turns item names and lore text into comparable keys. */
public final class Names {
	private Names() {}

	/** Display name of a stack, without formatting. */
	public static String display(ItemStack stack) {
		String s = stack.getHoverName().getString();
		String stripped = ChatFormatting.stripFormatting(s);
		return stripped == null ? s : stripped.trim();
	}

	/** Normalized key: no formatting, lower case, single spaces, no decoration around. */
	public static String normalize(String raw) {
		if (raw == null) return "";
		String s = ChatFormatting.stripFormatting(raw);
		if (s == null) s = raw;
		s = s.replace(' ', ' ')
				.replaceAll("[\\p{Cf}]", "")          // invisible format chars
				.replaceAll("^[\\s\\-•*›»\\[(]+", "")   // leading bullets
				.replaceAll("[\\s\\])]+$", "")          // trailing brackets/spaces
				.replaceAll("\\s+", " ")
				.trim()
				.toLowerCase(Locale.ROOT);
		return s;
	}

	public static String key(ItemStack stack) {
		return normalize(display(stack));
	}
}
