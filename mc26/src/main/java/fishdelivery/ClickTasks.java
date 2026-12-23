package fishdelivery;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Runs slot clicks one at a time with a delay (config: ticksBetweenClicks),
 * so the server sees normal-speed clicks. Stops when the screen is closed.
 */
public final class ClickTasks {
	private ClickTasks() {}

	/** A task performs at most one click per call. Returns false when finished. */
	interface Task {
		boolean step(Minecraft mc, AbstractContainerMenu menu);
		String name();
	}

	private static Task current;
	private static int currentContainerId = -1;
	private static int cooldown;

	public static boolean busy() {
		return current != null;
	}

	public static void start(Task task, AbstractContainerMenu menu) {
		current = task;
		currentContainerId = menu.containerId;
		cooldown = 0;
	}

	public static void cancel() {
		current = null;
	}

	public static void tick(Minecraft mc) {
		if (current == null) return;
		if (!FishDeliveryClient.config().enabled) {
			current = null;
			return;
		}
		if (mc.player == null || mc.gameMode == null
				|| !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
				|| screen.getMenu().containerId != currentContainerId) {
			current = null; // screen closed or changed
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		boolean more;
		try {
			more = current.step(mc, screen.getMenu());
		} catch (Exception e) {
			FishDeliveryClient.LOG.error("Task {} failed", current.name(), e);
			more = false;
		}
		cooldown = FishDeliveryClient.config().ticksBetweenClicks;
		if (!more) current = null;
	}

	static void click(Minecraft mc, AbstractContainerMenu menu, int slotIndex, ContainerInput type) {
		mc.gameMode.handleContainerInput(menu.containerId, slotIndex, 0, type, mc.player);
	}

	/** Indexes (in menu.slots) of the container part, excluding the player's inventory. */
	static List<Integer> containerSlots(AbstractContainerMenu menu) {
		List<Integer> out = new ArrayList<>();
		for (int i = 0; i < menu.slots.size(); i++) {
			if (!(menu.slots.get(i).container instanceof Inventory)) out.add(i);
		}
		return out;
	}

	// ======================================================================== collect

	/** Shift-clicks needed fish from the container into the inventory until the need is covered. */
	public static Task collect() {
		return new Task() {
			int moved;

			@Override
			public boolean step(Minecraft mc, AbstractContainerMenu menu) {
				if (!menu.getCarried().isEmpty()) return false;
				Map<String, Integer> have = Deliveries.countInInventory();
				for (int idx : containerSlots(menu)) {
					ItemStack s = menu.slots.get(idx).getItem();
					if (s.isEmpty()) continue;
					String k = Names.key(s);
					if (Deliveries.missing(k, have) > 0) {
						click(mc, menu, idx, ContainerInput.QUICK_MOVE);
						moved++;
						return moved < 200;
					}
				}
				Messages.chat(moved == 0
						? Component.translatable("fishdelivery.collect.nothing")
						: Component.translatable("fishdelivery.collect.done", moved));
				return false;
			}

			@Override
			public String name() {
				return "collect";
			}
		};
	}

	// ======================================================================== sort

	/** Sorts the container part by display name (needed fish first if enabled). */
	public static Task sortByName() {
		return new Task() {
			int phase;       // 0 = choose swap, 1 = put into target, 2 = return leftover
			int from, to;
			int swaps;

			@Override
			public boolean step(Minecraft mc, AbstractContainerMenu menu) {
				List<Integer> slots = containerSlots(menu);
				switch (phase) {
					case 1 -> {
						click(mc, menu, to, ContainerInput.PICKUP);
						phase = menu.getCarried().isEmpty() ? 0 : 2;
						return true;
					}
					case 2 -> {
						click(mc, menu, from, ContainerInput.PICKUP);
						phase = 0;
						return true;
					}
					default -> { /* choose next swap below */ }
				}

				if (!menu.getCarried().isEmpty()) {
					// Something on the cursor (not ours) - put it into the first empty slot and stop.
					for (int idx : slots) {
						if (menu.slots.get(idx).getItem().isEmpty()) {
							click(mc, menu, idx, ContainerInput.PICKUP);
							break;
						}
					}
					return false;
				}
				if (swaps > 500) return false;

				List<ItemStack> current = new ArrayList<>();
				for (int idx : slots) current.add(menu.slots.get(idx).getItem());
				List<ItemStack> target = new ArrayList<>(current);
				target.sort(ORDER);

				for (int t = 0; t < slots.size(); t++) {
					String want = sortKey(target.get(t));
					if (sortKey(current.get(t)).equals(want)) continue;
					// find a later slot that holds what should be at t
					for (int s = t + 1; s < slots.size(); s++) {
						if (sortKey(current.get(s)).equals(want)) {
							from = slots.get(s);
							to = slots.get(t);
							click(mc, menu, from, ContainerInput.PICKUP);
							phase = 1;
							swaps++;
							return true;
						}
					}
				}
				Messages.chat(Component.translatable("fishdelivery.sort.done"));
				return false;
			}

			@Override
			public String name() {
				return "sort";
			}
		};
	}

	/** Empty stacks last; then (optionally) needed fish; then by name; then by item type. */
	static final Comparator<ItemStack> ORDER = Comparator.comparing(ClickTasks::sortKey);

	static String sortKey(ItemStack s) {
		if (s.isEmpty()) return "￿";
		boolean neededFirst = FishDeliveryClient.config().sortNeededFirst;
		String group = neededFirst && Deliveries.isNeeded(s) ? "0" : "1";
		return group + "|" + Names.key(s) + "|" + s.getItem().getDescriptionId();
	}
}
