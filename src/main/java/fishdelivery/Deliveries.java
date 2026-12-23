package fishdelivery;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** The list of fish needed for deliveries: read from the deliveries GUI, saved between sessions. */
public final class Deliveries {
	private Deliveries() {}

	public static final class Need {
		public String name;   // as shown in the GUI
		public int count;     // total needed across all deliveries

		public Need(String name, int count) {
			this.name = name;
			this.count = count;
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	/** normalized name -> need */
	private static final Map<String, Need> NEEDS = new LinkedHashMap<>();
	private static List<Pattern> patterns = List.of();
	private static Pattern titlePattern;
	private static Pattern headerPattern;
	private static Pattern skipPattern;
	private static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

	private static Pattern compileOr(String regex, String fallback) {
		try {
			return Pattern.compile(regex, CI);
		} catch (PatternSyntaxException e) {
			FishDeliveryClient.LOG.warn("Bad regex '{}', using default", regex);
			return Pattern.compile(fallback, CI);
		}
	}

	// ------------------------------------------------------------------ setup

	public static void reloadPatterns(ModConfig cfg) {
		List<Pattern> list = new ArrayList<>();
		for (String p : cfg.requirementPatterns) {
			try {
				Pattern compiled = Pattern.compile(p, Pattern.UNICODE_CASE);
				if (!p.contains("?<name>") || !p.contains("?<count>")) {
					FishDeliveryClient.LOG.warn("Pattern without (?<name>) or (?<count>) is ignored: {}", p);
					continue;
				}
				list.add(compiled);
			} catch (PatternSyntaxException e) {
				FishDeliveryClient.LOG.warn("Bad pattern ignored: {}", p, e);
			}
		}
		patterns = list;
		titlePattern = compileOr(cfg.deliveriesTitleRegex, "deliver|достав|постав");
		headerPattern = compileOr(cfg.requirementsHeaderRegex, "требуется рыба|required fish");
		skipPattern = compileOr(cfg.skipDeliveryRegex, "в процессе|in progress");
	}

	public static boolean isDeliveriesTitle(String title) {
		return titlePattern != null && titlePattern.matcher(title).find();
	}

	// ------------------------------------------------------------------ queries

	public static Map<String, Need> needs() {
		return Collections.unmodifiableMap(NEEDS);
	}

	public static boolean isEmpty() {
		return NEEDS.isEmpty();
	}

	public static boolean isNeeded(ItemStack stack) {
		return !stack.isEmpty() && NEEDS.containsKey(Names.key(stack));
	}

	public static int needed(String key) {
		Need n = NEEDS.get(key);
		return n == null ? 0 : n.count;
	}

	/** How many of each needed fish the player carries in the main inventory (36 slots). */
	public static Map<String, Integer> countInInventory() {
		Map<String, Integer> have = new LinkedHashMap<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return have;
		Inventory inv = mc.player.getInventory();
		int size = Math.min(36, inv.getContainerSize());
		for (int i = 0; i < size; i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			String k = Names.key(s);
			if (NEEDS.containsKey(k)) have.merge(k, s.getCount(), Integer::sum);
		}
		return have;
	}

	/** Still missing in the inventory (need - have, at least 0). */
	public static int missing(String key, Map<String, Integer> have) {
		return Math.max(0, needed(key) - have.getOrDefault(key, 0));
	}

	// ------------------------------------------------------------------ parsing

	/** Lore lines of a stack as plain strings. */
	public static List<String> loreLines(ItemStack stack) {
		List<String> out = new ArrayList<>();
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) out.add(line.getString());
		}
		return out;
	}

	/**
	 * Reads requirements from all non-player slots of the deliveries menu.
	 * @return parsed map (may be empty if the format is not recognised)
	 */
	/**
	 * @param needs           fish still needed by deliveries that are not started yet
	 * @param deliveriesSeen  items that look like deliveries (have the "Требуется рыба" block), started or not
	 * @param emptySlotsSeen  empty delivery slots were seen (the menu has loaded)
	 */
	public record ParseResult(Map<String, Need> needs, int deliveriesSeen, boolean emptySlotsSeen) {
		/** The menu is loaded and readable, so an empty list really means "nothing needed". */
		public boolean menuUnderstood() {
			return deliveriesSeen > 0 || emptySlotsSeen;
		}
	}

	private static final Pattern EMPTY_SLOT = Pattern.compile("пустой слот|empty slot", CI);

	public static ParseResult parseMenu(AbstractContainerMenu menu) {
		Map<String, Need> parsed = new LinkedHashMap<>();
		int deliveriesSeen = 0;
		boolean emptySlots = false;
		for (Slot slot : menu.slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String itemName = Names.display(stack);
			if (EMPTY_SLOT.matcher(itemName).find()) emptySlots = true;

			List<String> lines = loreLines(stack);
			int header = -1;
			for (int i = 0; i < lines.size(); i++) {
				if (headerPattern != null && headerPattern.matcher(lines.get(i)).find()) {
					header = i;
					break;
				}
			}
			if (header < 0) continue; // not a delivery (info book, upgrades, empty slots...)
			deliveriesSeen++;
			// Already started or finished deliveries: their fish has been taken, don't count them.
			if (skipPattern != null && skipPattern.matcher(itemName).find()) continue;

			for (int i = header + 1; i < lines.size(); i++) {
				String line = lines.get(i);
				if (line.isBlank()) break; // end of the fish list
				Need n = parseLine(line);
				if (n == null) continue;
				String k = Names.normalize(n.name);
				if (k.isEmpty()) continue;
				Need prev = parsed.get(k);
				if (prev == null) parsed.put(k, new Need(n.name, n.count));
				else prev.count += n.count;
			}
		}
		return new ParseResult(parsed, deliveriesSeen, emptySlots);
	}

	static Need parseLine(String line) {
		for (Pattern p : patterns) {
			Matcher m = p.matcher(line);
			if (!m.find()) continue;
			try {
				String name = m.group("name").trim();
				int count = Integer.parseInt(m.group("count"));
				if (name.isEmpty() || count <= 0 || count > 100_000) continue;
				return new Need(name, count);
			} catch (IllegalArgumentException e) {
				// group missing / number too big
			}
		}
		return null;
	}

	/** Replaces the current list. Returns true if something changed. */
	public static boolean replace(Map<String, Need> parsed) {
		if (sameAs(parsed)) return false;
		NEEDS.clear();
		NEEDS.putAll(parsed);
		save();
		return true;
	}

	private static boolean sameAs(Map<String, Need> other) {
		if (other.size() != NEEDS.size()) return false;
		for (Map.Entry<String, Need> e : other.entrySet()) {
			Need mine = NEEDS.get(e.getKey());
			if (mine == null || mine.count != e.getValue().count) return false;
		}
		return true;
	}

	public static void add(String name, int count) {
		String k = Names.normalize(name);
		if (k.isEmpty()) return;
		Need prev = NEEDS.get(k);
		if (prev == null) NEEDS.put(k, new Need(name.trim(), count));
		else prev.count = count;
		save();
	}

	public static boolean remove(String name) {
		boolean removed = NEEDS.remove(Names.normalize(name)) != null;
		if (removed) save();
		return removed;
	}

	public static void clear() {
		NEEDS.clear();
		save();
	}

	// ------------------------------------------------------------------ persistence

	private static Path file() {
		return ModConfig.dir().resolve("deliveries.json");
	}

	public static void load() {
		NEEDS.clear();
		Path f = file();
		if (!Files.exists(f)) return;
		try {
			List<Need> list = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8),
					new TypeToken<List<Need>>() {}.getType());
			if (list != null) {
				for (Need n : list) {
					if (n != null && n.name != null && n.count > 0) NEEDS.put(Names.normalize(n.name), n);
				}
			}
		} catch (Exception e) {
			FishDeliveryClient.LOG.error("Could not read {}", f, e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(ModConfig.dir());
			Files.writeString(file(), GSON.toJson(new ArrayList<>(NEEDS.values())), StandardCharsets.UTF_8);
		} catch (Exception e) {
			FishDeliveryClient.LOG.error("Could not save deliveries", e);
		}
	}
}
