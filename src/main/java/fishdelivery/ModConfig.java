package fishdelivery;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Settings stored in config/fishdeliveryhelper/config.json. */
public class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/**
	 * Master switch. Off by default: while off the mod does nothing at all
	 * (no HUD, no highlight, no buttons, no reading menus) except the toggle button and /fdh on.
	 */
	public boolean enabled = false;

	/** Bumped when defaults change in a way old config files must pick up. */
	public static final int CURRENT_VERSION = 2;
	public int configVersion;

	/** Title of the deliveries GUI (regex, case-insensitive). The mod reads requirements from item lore there. */
	public String deliveriesTitleRegex = "deliver|достав|постав";

	/**
	 * A lore line that starts the list of required fish ("Требуется рыба:").
	 * Only lines after it (until an empty line) are read, so upgrade descriptions are ignored.
	 */
	public String requirementsHeaderRegex = "требуется рыба|нужна рыба|required fish|fish required|requires";

	/** Deliveries whose name matches this are skipped (already started: their fish is already taken). */
	public String skipDeliveryRegex = "в процессе|доставляется|в пути|готов|выполн|завершен|in progress|delivering|ready|complete";

	/**
	 * Regexes applied to the required-fish lines. Each must contain named groups (?<name>...) and (?<count>...).
	 * The first matching pattern wins for a line.
	 */
	public List<String> requirementPatterns = defaultPatterns();

	public static List<String> defaultPatterns() {
		return new ArrayList<>(List.of(
				// "- Рыбка-булавка (x8)"  <- PyroFishingPro format
				"^\\s*[-•*›»]?\\s*(?<name>.+?)\\s*\\(\\s*[xXхХ×]\\s*(?<count>\\d+)\\s*\\)\\s*$",
				// "Golden Carp x3", "Золотой карп х3"
				"^\\s*[-•*›»]?\\s*(?<name>.+?)\\s*[xXхХ×]\\s*(?<count>\\d+)\\s*$",
				// "3x Golden Carp"
				"^\\s*[-•*›»]?\\s*(?<count>\\d+)\\s*[xXхХ×]\\s*(?<name>.+?)\\s*$",
				// "Golden Carp: 1/3"
				"^\\s*[-•*›»]?\\s*(?<name>.+?)\\s*[:\\-–—]?\\s*\\(?\\d+\\s*/\\s*(?<count>\\d+)\\)?\\s*$"
		));
	}

	/** Container titles where the buttons are NOT added (plugin menus where clicks are menu buttons). */
	public String excludedTitlesRegex = "(deliver|достав|постав|shop|магазин|gut|потрош|scale|весы|skill|навык|augment|аугмент|улучш|codex|кодекс|menu|меню|totem|тотем)";

	/** Show buttons in containers. */
	public boolean showButtons = true;
	/** Put fish needed for deliveries first when sorting. */
	public boolean sortNeededFirst = true;
	/** Highlight needed fish in container screens. */
	public boolean highlight = true;
	/** Ticks between automatic clicks (20 ticks = 1 second). Raise it if the server complains. */
	public int ticksBetweenClicks = 2;

	public boolean hudEnabled = true;
	public int hudX = 4;
	public int hudY = 40;
	public int hudMaxLines = 15;

	/** Debug mode: adds a "Dump" button that saves names and lore of all items in the open screen. */
	public boolean debug = false;

	/** Mute fishing sounds made by other players (works even when the rest of the mod is switched off). */
	public boolean muteOthersFishing = false;
	/** Sounds that count as "fishing" sounds. Add plugin sounds here (see /fdh soundlog). */
	public List<String> fishingSounds = new ArrayList<>(List.of(
			"minecraft:entity.fishing_bobber.throw",
			"minecraft:entity.fishing_bobber.retrieve",
			"minecraft:entity.fishing_bobber.splash"
	));
	/** Sounds closer than this (blocks) to you or to your own bobber are treated as yours and are not muted. */
	public double ownSoundRadius = 3.0;

	// ---------------------------------------------------------------------------------------------

	public static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("fishdeliveryhelper");
	}

	private static Path file() {
		return dir().resolve("config.json");
	}

	public static ModConfig load() {
		Path f = file();
		ModConfig cfg = null;
		if (Files.exists(f)) {
			try {
				cfg = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), ModConfig.class);
			} catch (Exception e) {
				FishDeliveryClient.LOG.error("Could not read {}, using defaults", f, e);
			}
		}
		if (cfg == null) cfg = new ModConfig();
		if (cfg.configVersion < CURRENT_VERSION) {
			// Old config: take the new recognition defaults (user switches like enabled/hud are kept).
			ModConfig d = new ModConfig();
			cfg.deliveriesTitleRegex = d.deliveriesTitleRegex;
			cfg.requirementsHeaderRegex = d.requirementsHeaderRegex;
			cfg.skipDeliveryRegex = d.skipDeliveryRegex;
			cfg.requirementPatterns = defaultPatterns();
			cfg.excludedTitlesRegex = d.excludedTitlesRegex;
			cfg.configVersion = CURRENT_VERSION;
		}
		if (cfg.ticksBetweenClicks < 1) cfg.ticksBetweenClicks = 1;
		cfg.save();
		return cfg;
	}

	public void save() {
		try {
			Files.createDirectories(dir());
			Files.writeString(file(), GSON.toJson(this), StandardCharsets.UTF_8);
		} catch (IOException e) {
			FishDeliveryClient.LOG.error("Could not save config", e);
		}
	}
}
