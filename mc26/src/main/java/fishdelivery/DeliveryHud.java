package fishdelivery;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * On-screen list of fish needed for deliveries.
 * Colors: green = enough in inventory, yellow = some, red = none.
 */
public final class DeliveryHud {
	private DeliveryHud() {}

	public static final int GREEN = 0xFF55FF55;
	public static final int YELLOW = 0xFFFFFF55;
	public static final int RED = 0xFFFF5555;
	private static final int TITLE = 0xFF55FFFF;
	private static final int BG = 0x90000000;

	// Inventory counting is cached and refreshed a few times per second, not every frame.
	private static Map<String, Integer> cachedHave = Map.of();
	private static long lastCount;

	public static Map<String, Integer> have() {
		long now = System.currentTimeMillis();
		if (now - lastCount > 250) {
			cachedHave = Deliveries.countInInventory();
			lastCount = now;
		}
		return cachedHave;
	}

	public static int colorFor(int have, int need) {
		if (have >= need) return GREEN;
		return have > 0 ? YELLOW : RED;
	}

	public static void render(GuiGraphicsExtractor g) {
		ModConfig cfg = FishDeliveryClient.config();
		Minecraft mc = Minecraft.getInstance();
		if (!cfg.enabled || !cfg.hudEnabled ||mc.player == null || mc.gui.hud.isHidden() || Deliveries.isEmpty()) return;

		Font font = mc.font;
		Map<String, Integer> have = have();

		record Line(String text, int color, boolean done) {}
		List<Line> lines = new ArrayList<>();
		int done = 0;
		for (Map.Entry<String, Deliveries.Need> e : Deliveries.needs().entrySet()) {
			int h = have.getOrDefault(e.getKey(), 0);
			int n = e.getValue().count;
			boolean ok = h >= n;
			if (ok) done++;
			lines.add(new Line(e.getValue().name + "  " + Math.min(h, n) + "/" + n, colorFor(h, n), ok));
		}
		// Missing fish on top, collected ones at the bottom.
		lines.sort((a, b) -> Boolean.compare(a.done(), b.done()));

		String title = Component.translatable("fishdelivery.hud.title", done, lines.size()).getString();
		int shown = Math.min(lines.size(), Math.max(1, cfg.hudMaxLines));
		int width = font.width(title);
		for (int i = 0; i < shown; i++) width = Math.max(width, font.width(lines.get(i).text()));
		String more = lines.size() > shown ? "+" + (lines.size() - shown) + "…" : null;

		int x = cfg.hudX, y = cfg.hudY, lh = font.lineHeight + 1;
		int height = (shown + 1 + (more != null ? 1 : 0)) * lh + 3;
		g.fill(x - 2, y - 2, x + width + 3, y + height - 2, BG);

		g.text(font, title, x, y, TITLE, true);
		y += lh + 1;
		for (int i = 0; i < shown; i++) {
			Line l = lines.get(i);
			g.text(font, l.text(), x, y, l.color(), true);
			y += lh;
		}
		if (more != null) g.text(font, more, x, y, 0xFFAAAAAA, true);
	}
}
