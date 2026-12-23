package fishdelivery;

import fishdelivery.mixin.ContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Everything that happens inside container screens: reading deliveries, highlight, buttons. */
public final class ScreenFeatures {
	private ScreenFeatures() {}

	private static final int BTN_W = 110;
	private static final int BTN_H = 20;

	public static void register() {
		ScreenEvents.AFTER_INIT.register(ScreenFeatures::onInit);
	}

	private static void onInit(Minecraft mc, Screen screen, int width, int height) {
		if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
		if (screen instanceof CreativeModeInventoryScreen) return;
		ModConfig cfg = FishDeliveryClient.config();

		// The on/off switch lives in the player inventory (E) and is always available.
		if (screen instanceof InventoryScreen) addToggleButton(cs);
		if (!cfg.enabled) return; // switched off: do nothing else

		String title = screen.getTitle().getString();
		boolean deliveries = Deliveries.isDeliveriesTitle(title);

		if (deliveries) {
			// Items arrive a moment after the screen opens and can change while it's open: re-read periodically.
			warnedEmpty = false;
			int[] ticks = {0};
			ScreenEvents.afterTick(screen).register(s -> {
				if (ticks[0]++ % 10 != 0) return;
				readDeliveries(title, cs.getMenu(), ticks[0] > 40);
			});
		} else {
			ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> drawHighlights(cs, g));
		}

		boolean playerInv = screen instanceof InventoryScreen;
		int row = 0;
		if (!deliveries && !playerInv && cfg.showButtons && !isExcluded(cfg, title)) {
			addButton(cs, row++, Component.translatable("fishdelivery.button.collect"), () -> {
				if (Deliveries.isEmpty()) {
					Messages.chat(Component.translatable("fishdelivery.collect.empty"));
					return;
				}
				startTask(ClickTasks.collect(), cs.getMenu());
			});
			addButton(cs, row++, Component.translatable("fishdelivery.button.sort"),
					() -> startTask(ClickTasks.sortByName(), cs.getMenu()));
		}
		if (cfg.debug) {
			addButton(cs, row, Component.translatable("fishdelivery.button.dump"), () -> dump(title, cs.getMenu()));
		}
	}

	private static Component toggleLabel() {
		return Component.translatable(FishDeliveryClient.config().enabled
				? "fishdelivery.button.toggle.on" : "fishdelivery.button.toggle.off");
	}

	/** Small "FDH: on/off" switch next to the player inventory. */
	private static void addToggleButton(AbstractContainerScreen<?> cs) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) cs;
		int w = 70, h = 16;
		int x = acc.fdh$getLeftPos() + acc.fdh$getImageWidth() - w;
		int y = acc.fdh$getTopPos() - h - 2;
		if (y < 0) y = 0;
		Button b = Button.builder(toggleLabel(), btn -> {
			FishDeliveryClient.setEnabled(!FishDeliveryClient.config().enabled);
			btn.setMessage(toggleLabel());
		}).bounds(x, y, w, h).build();
		Screens.getWidgets(cs).add(b);
	}

	private static boolean isExcluded(ModConfig cfg, String title) {
		try {
			return Pattern.compile(cfg.excludedTitlesRegex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(title).find();
		} catch (PatternSyntaxException e) {
			return false;
		}
	}

	private static void startTask(ClickTasks.Task task, AbstractContainerMenu menu) {
		if (ClickTasks.busy()) {
			ClickTasks.cancel();
			Messages.chat(Component.translatable("fishdelivery.task.cancelled"));
			return;
		}
		ClickTasks.start(task, menu);
	}

	private static void addButton(AbstractContainerScreen<?> cs, int row, Component label, Runnable action) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) cs;
		int x = acc.fdh$getLeftPos() + acc.fdh$getImageWidth() + 4;
		if (x + BTN_W > cs.width) x = Math.max(0, acc.fdh$getLeftPos() - BTN_W - 4);
		int y = acc.fdh$getTopPos() + row * (BTN_H + 2);
		Button b = Button.builder(label, btn -> action.run()).bounds(x, y, BTN_W, BTN_H).build();
		Screens.getWidgets(cs).add(b);
	}

	// --------------------------------------------------------------------------- deliveries

	private static void readDeliveries(String title, AbstractContainerMenu menu, boolean warnIfEmpty) {
		Deliveries.ParseResult result = Deliveries.parseMenu(menu);
		Map<String, Deliveries.Need> parsed = result.needs();
		if (parsed.isEmpty() && !result.menuUnderstood()) {
			// Nothing recognised (menu still loading, or unknown format).
			if (warnIfEmpty && !warnedEmpty) {
				warnedEmpty = true;
				Messages.chat(Component.translatable("fishdelivery.deliveries.unrecognized"));
				dump(title, menu); // save the menu text automatically so the format can be checked
			}
			return;
		}
		warnedEmpty = false;
		// An empty list here is real: every delivery is already started/finished, or the slots are empty.
		if (Deliveries.replace(parsed)) {
			Messages.chat(parsed.isEmpty()
					? Component.translatable("fishdelivery.deliveries.none")
					: Component.translatable("fishdelivery.deliveries.updated", parsed.size()));
		}
	}

	private static boolean warnedEmpty;

	// --------------------------------------------------------------------------- highlight

	private static void drawHighlights(AbstractContainerScreen<?> cs, GuiGraphicsExtractor g) {
		if (!FishDeliveryClient.config().highlight || Deliveries.isEmpty()) return;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) cs;
		int left = acc.fdh$getLeftPos(), top = acc.fdh$getTopPos();
		Map<String, Integer> have = DeliveryHud.have();

		for (Slot slot : cs.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String k = Names.key(stack);
			int need = Deliveries.needed(k);
			if (need <= 0) continue;
			int h = have.getOrDefault(k, 0);
			// In the player's inventory: color shows progress. In a container: gold = take it, green = already enough.
			int color = slot.container instanceof Inventory
					? DeliveryHud.colorFor(h, need)
					: (h >= need ? DeliveryHud.GREEN : 0xFFFFAA00);
			int x = left + slot.x, y = top + slot.y;
			g.fill(x, y, x + 16, y + 16, (color & 0x00FFFFFF) | 0x40000000); // tint
			outline(g, x - 1, y - 1, 18, 18, color);
		}
	}

	private static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + 1, color);
		g.fill(x, y + h - 1, x + w, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	// --------------------------------------------------------------------------- debug dump

	private static void dump(String title, AbstractContainerMenu menu) {
		StringBuilder sb = new StringBuilder();
		sb.append("Title: ").append(title).append('\n');
		sb.append("Deliveries title match: ").append(Deliveries.isDeliveriesTitle(title)).append("\n\n");
		for (int i = 0; i < menu.slots.size(); i++) {
			Slot slot = menu.slots.get(i);
			if (slot.container instanceof Inventory) continue;
			ItemStack s = slot.getItem();
			if (s.isEmpty()) continue;
			sb.append('#').append(i).append("  ").append(Names.display(s))
					.append("  x").append(s.getCount())
					.append("  [").append(s.getItem().getDescriptionId()).append("]\n");
			for (String line : Deliveries.loreLines(s)) {
				Deliveries.Need parsed = Deliveries.parseLine(line);
				sb.append("    | ").append(line);
				if (parsed != null) sb.append("    => ").append(parsed.name).append(" x").append(parsed.count);
				sb.append('\n');
			}
		}
		try {
			Files.createDirectories(ModConfig.dir());
			String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
			Path f = ModConfig.dir().resolve("dump-" + stamp + ".txt");
			Files.writeString(f, sb.toString(), StandardCharsets.UTF_8);
			Messages.chat(Component.translatable("fishdelivery.dump.saved", f.getFileName().toString()));
		} catch (Exception e) {
			FishDeliveryClient.LOG.error("Dump failed", e);
		}
	}
}
